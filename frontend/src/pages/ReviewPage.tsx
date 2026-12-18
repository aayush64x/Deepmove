import { useEffect, useRef, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { Chessboard } from 'react-chessboard'
import { engineUnavailableMessage, useAnalysisStatus, useAnalyzeGame, useCancelAnalysis } from '../api/analysis.ts'
import { isAnalysisPending, useGame, type Color, type GameDetail, type Ply } from '../api/games.ts'
import AnalysisPanel from '../components/AnalysisPanel.tsx'
import { CancelAnalysisButton, CancelResult } from '../components/CancelAnalysis.tsx'
import EvalBar from '../components/EvalBar.tsx'
import EvalGraph from '../components/EvalGraph.tsx'
import KeyMoments from '../components/KeyMoments.tsx'
import { isBadMove, isMistakeOrBlunder, labelMarkers } from '../evaluation.ts'
import { findKeyMoments } from '../keyMoments.ts'
import { Button, ErrorBox, Loading, Notice } from '../components/ui.tsx'
import { describeEnding, formatClock, formatDate, formatRating } from '../format.ts'

const bestMoveArrowColor = 'rgba(0, 130, 200, 0.8)'

export default function ReviewPage() {
  const { id = '' } = useParams()
  const { data: game, isPending, isError, error } = useGame(id)

  if (isPending) {
    return <Loading label="Loading game…" />
  }
  if (isError) {
    return (
      <section>
        <BackLink />
        <ErrorBox title="Could not open this game" message={error.message} />
      </section>
    )
  }
  // `key` starts a fresh replay (back at ply 0) when another game is opened.
  return <GameReplay key={game.id} game={game} />
}

function GameReplay({ game }: { game: GameDetail }) {
  const lastPly = game.plies.length
  const [searchParams] = useSearchParams()
  // 0 is the starting position; N is the position after game.plies[N - 1].
  // `?ply=N` (for example from the summary page) opens the game at that ply.
  const [selectedPly, setSelectedPly] = useState(() => clampPly(Number(searchParams.get('ply') ?? 0), lastPly))
  const isAnalyzed = game.analysisStatus === 'analyzed'

  function goTo(ply: number) {
    setSelectedPly(clampPly(ply, lastPly))
  }

  // The player's mistakes and blunders, for the "Next mistake" / "Previous mistake" buttons.
  const mistakePlies = game.plies
    .filter((ply) => ply.color === game.playerColor && isMistakeOrBlunder(ply))
    .map((ply) => ply.ply)
  const nextMistake = mistakePlies.find((ply) => ply > selectedPly)
  const previousMistake = mistakePlies.findLast((ply) => ply < selectedPly)

  const keyMoments = findKeyMoments(game)
  const keyMomentPlies = keyMoments.map((moment) => moment.ply).sort((a, b) => a - b)
  const nextKeyMoment = keyMomentPlies.find((ply) => ply > selectedPly)
  const previousKeyMoment = keyMomentPlies.findLast((ply) => ply < selectedPly)

  useKeyboardShortcuts({
    ArrowLeft: () => goTo(selectedPly - 1),
    ArrowRight: () => goTo(selectedPly + 1),
    Home: () => goTo(0),
    End: () => goTo(lastPly),
    n: () => nextMistake !== undefined && goTo(nextMistake),
    p: () => previousMistake !== undefined && goTo(previousMistake),
    k: () => nextKeyMoment !== undefined && goTo(nextKeyMoment),
    j: () => previousKeyMoment !== undefined && goTo(previousKeyMoment),
  })

  const move = selectedPly > 0 ? game.plies[selectedPly - 1] : null
  const position = move ? move.fenAfter : game.initialFen
  const evaluation = move ? move.analysis?.evalAfter : game.initialEval

  return (
    <section>
      <BackLink />
      <GameHeader game={game} />
      <div className="review">
        <div className="board-column">
          <div className="board-row">
            {evaluation && <EvalBar evaluation={evaluation} fen={position} playerColor={game.playerColor} />}
            <div className="board">
              <Chessboard
                options={{
                  position,
                  boardOrientation: game.playerColor,
                  allowDragging: false,
                  allowDrawingArrows: false,
                  arrows: move ? bestMoveArrow(move) : [],
                  squareStyles: move ? lastMoveHighlight(move.uci) : {},
                }}
              />
            </div>
          </div>
          <div className="board-controls">
            <Button
              className="icon-button"
              onClick={() => goTo(0)}
              disabled={selectedPly === 0}
              aria-label="First move"
              title="First move (Home)"
            >
              <Icon path="M11 17l-5-5 5-5M18 17l-5-5 5-5" />
            </Button>
            <Button
              className="icon-button"
              onClick={() => goTo(selectedPly - 1)}
              disabled={selectedPly === 0}
              aria-label="Previous move"
              title="Previous move (←)"
            >
              <Icon path="M15 18l-6-6 6-6" />
            </Button>
            <Button
              className="icon-button"
              onClick={() => goTo(selectedPly + 1)}
              disabled={selectedPly === lastPly}
              aria-label="Next move"
              title="Next move (→)"
            >
              <Icon path="M9 18l6-6-6-6" />
            </Button>
            <Button
              className="icon-button"
              onClick={() => goTo(lastPly)}
              disabled={selectedPly === lastPly}
              aria-label="Last move"
              title="Last move (End)"
            >
              <Icon path="M13 17l5-5-5-5M6 17l5-5-5-5" />
            </Button>
            {isAnalyzed && (
              <>
                <span className="board-controls-divider" aria-hidden="true" />
                <Button
                  size="small"
                  variant="ghost"
                  onClick={() => previousMistake !== undefined && goTo(previousMistake)}
                  disabled={previousMistake === undefined}
                  title="Previous mistake (P)"
                >
                  Previous mistake
                </Button>
                <Button
                  size="small"
                  variant="ghost"
                  onClick={() => nextMistake !== undefined && goTo(nextMistake)}
                  disabled={nextMistake === undefined}
                  title="Next mistake (N)"
                >
                  Next mistake
                </Button>
              </>
            )}
          </div>
          <div className="board-footer">
            <span>
              <kbd>←</kbd> <kbd>→</kbd> step
              {isAnalyzed && (
                <>
                  {' '}
                  · <kbd>N</kbd> <kbd>P</kbd> mistakes · <kbd>J</kbd> <kbd>K</kbd> key moments
                </>
              )}
            </span>
            {move?.clockMs != null && (
              <span className="number">
                Clock after {move.san}: {formatClock(move.clockMs)}
              </span>
            )}
          </div>
        </div>
        <div className="side-column">
          {isAnalyzed ? (
            <div className="card eval-graph-card">
              <EvalGraph game={game} selectedPly={selectedPly} keyMoments={keyMoments} onSelect={goTo} />
              <p className="eval-graph-legend">
                <span>White's chances. Click to jump.</span>
                <span className="eval-graph-legend-keys">
                  <span>
                    <span className="legend-dot legend-dot-key-moment" aria-hidden="true" />
                    Key moments
                  </span>
                  <span>
                    <span className="legend-dot" aria-hidden="true" />
                    Your blunders
                  </span>
                </span>
              </p>
            </div>
          ) : (
            <AnalyzeGame game={game} />
          )}
          {isAnalyzed && <AnalysisPanel ply={move} playerColor={game.playerColor} />}
          {isAnalyzed && (
            <KeyMoments
              moments={keyMoments}
              playerColor={game.playerColor}
              selectedPly={selectedPly}
              onSelect={goTo}
            />
          )}
          <MoveList plies={game.plies} playerColor={game.playerColor} selectedPly={selectedPly} onSelect={goTo} />
        </div>
      </div>
    </section>
  )
}

function BackLink() {
  return (
    <Link to="/" className="back-link">
      ← All games
    </Link>
  )
}

// A 24x24 stroked icon from one SVG path.
function Icon({ path }: { path: string }) {
  return (
    <svg
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth={2}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d={path} />
    </svg>
  )
}

// Keeps a ply between 0 (the start) and the last ply. Anything that is not a number means the start.
function clampPly(ply: number, lastPly: number): number {
  if (!Number.isFinite(ply)) {
    return 0
  }
  return Math.max(0, Math.min(lastPly, Math.round(ply)))
}

// Shown while a game has no analysis: a button to queue it, then its progress.
function AnalyzeGame({ game }: { game: GameDetail }) {
  const { data: status } = useAnalysisStatus()
  const analyzeGame = useAnalyzeGame(game.id)
  const cancelAnalysis = useCancelAnalysis()
  const pending = isAnalysisPending(game.analysisStatus)
  const engineAvailable = status?.engineAvailable ?? true
  const running = status?.running.find((runningGame) => runningGame.gameId === game.id)
  const failed = game.analysisStatus === 'failed'

  function describeProgress() {
    if (!engineAvailable) {
      return <Notice tone="error">{engineUnavailableMessage}</Notice>
    }
    if (cancelAnalysis.isSuccess || cancelAnalysis.isError) {
      return <CancelResult mutation={cancelAnalysis} />
    }
    if (analyzeGame.isError) {
      return <Notice tone="error">Could not start the analysis: {analyzeGame.error.message}</Notice>
    }
    if (running) {
      return (
        <Notice tone="busy">
          Analyzing · {running.pliesDone} of {running.pliesTotal} moves
        </Notice>
      )
    }
    if (pending) {
      return <Notice tone="busy">Waiting for the engine…</Notice>
    }
    if (failed) {
      return <Notice tone="error">The last analysis failed. Try again.</Notice>
    }
    return <Notice tone="neutral">Stockfish checks every move and marks your mistakes. It takes about a minute.</Notice>
  }

  function buttonLabel() {
    if (running) {
      return 'Analyzing…'
    }
    if (pending || analyzeGame.isPending) {
      return 'Queued…'
    }
    return failed ? 'Retry analysis' : 'Analyze this game'
  }

  return (
    <div className="card analyze-bar">
      <div className="analyze-bar-text">
        <strong>This game is not analyzed yet</strong>
        {describeProgress()}
      </div>
      <div className="button-row">
        {pending && <CancelAnalysisButton mutation={cancelAnalysis} label="Cancel all analysis" />}
        <Button
          variant="primary"
          onClick={() => {
            cancelAnalysis.reset()
            analyzeGame.mutate()
          }}
          busy={pending || analyzeGame.isPending}
          disabled={!engineAvailable}
        >
          {buttonLabel()}
        </Button>
      </div>
    </div>
  )
}

function GameHeader({ game }: { game: GameDetail }) {
  const player = `${game.playerUsername} (${formatRating(game.playerRating)})`
  const opponent = `${game.opponentUsername} (${formatRating(game.opponentRating)})`
  const white = game.playerColor === 'white' ? player : opponent
  const black = game.playerColor === 'white' ? opponent : player

  return (
    <div className="page-header">
      <div>
        <h1>
          {white} <span className="muted">vs</span> {black}
        </h1>
        <p className="game-meta">
          <span className={`pill pill-${game.result}`}>{resultNames[game.result]}</span>
          <span>{describeEnding(game.resultReason)}</span>
          <span className="game-meta-separator">·</span>
          <span>{formatDate(game.playedAt)}</span>
          <span className="game-meta-separator">·</span>
          <span>{game.openingName ?? game.eco ?? 'Unknown opening'}</span>
        </p>
      </div>
      <div className="page-actions">
        <a href={game.url} target="_blank" rel="noreferrer" className="button button-secondary">
          View on Chess.com ↗
        </a>
      </div>
    </div>
  )
}

const resultNames: Record<GameDetail['result'], string> = {
  win: 'Win',
  loss: 'Loss',
  draw: 'Draw',
}

// Numbered rows with white's and black's move side by side: "1. e4 e5".
type MoveListProps = {
  plies: Ply[]
  playerColor: Color
  selectedPly: number
  onSelect: (ply: number) => void
}

function MoveList({ plies, playerColor, selectedPly, onSelect }: MoveListProps) {
  const listRef = useRef<HTMLOListElement>(null)
  const selectedRef = useRef<HTMLButtonElement>(null)

  // Keep the selected move visible inside the list. Only the list scrolls, never the page
  // (scrollIntoView would scroll the page too).
  useEffect(() => {
    const list = listRef.current
    const move = selectedRef.current
    if (!list || !move) {
      return
    }
    const margin = 8
    if (move.offsetTop < list.scrollTop) {
      list.scrollTop = move.offsetTop - margin
    } else if (move.offsetTop + move.offsetHeight > list.scrollTop + list.clientHeight) {
      list.scrollTop = move.offsetTop + move.offsetHeight - list.clientHeight + margin
    }
  }, [selectedPly])

  const rows: Ply[][] = []
  for (let i = 0; i < plies.length; i += 2) {
    rows.push(plies.slice(i, i + 2))
  }

  return (
    <div className="card move-list-card">
      <h2 className="move-list-title">Moves</h2>
      <ol className="move-list" ref={listRef}>
        {rows.map((row, index) => (
          <li key={index}>
            <span className="move-number">{index + 1}.</span>
            {row.map((ply) => (
              <button
                key={ply.ply}
                type="button"
                ref={ply.ply === selectedPly ? selectedRef : null}
                className={moveClassName(ply, playerColor, selectedPly)}
                onClick={() => onSelect(ply.ply)}
              >
                {ply.san}
                {ply.analysis && labelMarkers[ply.analysis.label] && (
                  <span className={`label-${ply.analysis.label}`}>{labelMarkers[ply.analysis.label]}</span>
                )}
              </button>
            ))}
          </li>
        ))}
      </ol>
    </div>
  )
}

function moveClassName(ply: Ply, playerColor: Color, selectedPly: number): string {
  const classes = ['move']
  if (ply.color === playerColor) classes.push('player-move')
  if (ply.ply === selectedPly) classes.push('selected')
  return classes.join(' ')
}

// Runs the action for a pressed key, for example { ArrowLeft: stepBack }.
function useKeyboardShortcuts(actions: Record<string, () => void>) {
  useEffect(() => {
    function handleKeyDown(event: KeyboardEvent) {
      if (event.ctrlKey || event.metaKey || event.altKey) {
        return
      }
      const key = event.key.length === 1 ? event.key.toLowerCase() : event.key
      const action = actions[key]
      if (action) {
        event.preventDefault()
        action()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [actions])
}

// When the selected move was an inaccuracy, mistake or blunder: an arrow for the move the engine preferred.
function bestMoveArrow(move: Ply) {
  if (!move.analysis || !isBadMove(move)) {
    return []
  }
  const best = move.analysis.bestUci
  return [{ startSquare: best.slice(0, 2), endSquare: best.slice(2, 4), color: bestMoveArrowColor }]
}

// "e2e4" (or "e7e8q") -> yellow tint on e2 and e4.
function lastMoveHighlight(uci: string) {
  const highlight = { backgroundColor: 'rgba(255, 214, 0, 0.45)' }
  return { [uci.slice(0, 2)]: highlight, [uci.slice(2, 4)]: highlight }
}
