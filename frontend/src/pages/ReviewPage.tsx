import { useEffect, useRef, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { Chessboard } from 'react-chessboard'
import { engineUnavailableMessage, useAnalysisStatus, useAnalyzeGame } from '../api/analysis.ts'
import { isAnalysisPending, useGame, type Color, type GameDetail, type Ply } from '../api/games.ts'
import AnalysisPanel from '../components/AnalysisPanel.tsx'
import EvalBar from '../components/EvalBar.tsx'
import EvalGraph from '../components/EvalGraph.tsx'
import { isBadMove, isMistakeOrBlunder, labelMarkers } from '../evaluation.ts'
import { describeEnding, formatClock, formatDate, formatRating } from '../format.ts'

const bestMoveArrowColor = 'rgba(0, 130, 200, 0.8)'

export default function ReviewPage() {
  const { id = '' } = useParams()
  const { data: game, isPending, isError, error } = useGame(id)

  if (isPending) {
    return <p>Loading game…</p>
  }
  if (isError) {
    return (
      <section>
        <p className="error">{error.message}</p>
        <Link to="/">Back to games</Link>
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

  useKeyboardShortcuts({
    ArrowLeft: () => goTo(selectedPly - 1),
    ArrowRight: () => goTo(selectedPly + 1),
    Home: () => goTo(0),
    End: () => goTo(lastPly),
    n: () => nextMistake !== undefined && goTo(nextMistake),
    p: () => previousMistake !== undefined && goTo(previousMistake),
  })

  const move = selectedPly > 0 ? game.plies[selectedPly - 1] : null
  const position = move ? move.fenAfter : game.initialFen
  const evaluation = move ? move.analysis?.evalAfter : game.initialEval

  return (
    <section>
      <GameHeader game={game} />
      {isAnalyzed ? <EvalGraph game={game} selectedPly={selectedPly} onSelect={goTo} /> : <AnalyzeGame game={game} />}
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
          <div className="board-buttons">
            <button type="button" onClick={() => goTo(0)} title="Start (Home)">
              |&lt;
            </button>
            <button type="button" onClick={() => goTo(selectedPly - 1)} title="Previous (←)">
              &lt;
            </button>
            <button type="button" onClick={() => goTo(selectedPly + 1)} title="Next (→)">
              &gt;
            </button>
            <button type="button" onClick={() => goTo(lastPly)} title="End (End)">
              &gt;|
            </button>
          </div>
          {isAnalyzed && (
            <div className="board-buttons">
              <button
                type="button"
                onClick={() => previousMistake !== undefined && goTo(previousMistake)}
                disabled={previousMistake === undefined}
              >
                Previous mistake
              </button>
              <button
                type="button"
                onClick={() => nextMistake !== undefined && goTo(nextMistake)}
                disabled={nextMistake === undefined}
              >
                Next mistake
              </button>
            </div>
          )}
          <p className="key-hint">
            Keys: ← → step through moves{isAnalyzed && ', N / P next / previous mistake'}
          </p>
          {move?.clockMs != null && (
            <p className="clock">
              Clock after {move.san}: {formatClock(move.clockMs)}
            </p>
          )}
          <AnalysisPanel ply={move} playerColor={game.playerColor} />
        </div>
        <MoveList plies={game.plies} playerColor={game.playerColor} selectedPly={selectedPly} onSelect={goTo} />
      </div>
    </section>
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
  const pending = isAnalysisPending(game.analysisStatus)
  const engineAvailable = status?.engineAvailable ?? true
  const running = status?.running.find((runningGame) => runningGame.gameId === game.id)
  const failed = game.analysisStatus === 'failed'

  function describeProgress() {
    if (!engineAvailable) {
      return <span className="error">{engineUnavailableMessage}</span>
    }
    if (analyzeGame.isError) {
      return <span className="error">Could not start the analysis: {analyzeGame.error.message}</span>
    }
    if (running) {
      return (
        <span className="busy-text">
          Analyzing · {running.pliesDone}/{running.pliesTotal} moves
        </span>
      )
    }
    if (pending) {
      return <span className="busy-text">Waiting for the engine…</span>
    }
    if (failed) {
      return <span className="error">Analysis failed</span>
    }
    return <span className="muted">Not analyzed yet</span>
  }

  function buttonLabel() {
    if (analyzeGame.isPending) {
      return 'Queuing…'
    }
    if (pending) {
      return 'Analyzing…'
    }
    return failed ? 'Retry' : 'Analyze this game'
  }

  return (
    <div className="import">
      <button
        type="button"
        onClick={() => analyzeGame.mutate()}
        disabled={pending || !engineAvailable || analyzeGame.isPending}
      >
        {buttonLabel()}
      </button>
      {describeProgress()}
    </div>
  )
}

function GameHeader({ game }: { game: GameDetail }) {
  const player = `${game.playerUsername} (${formatRating(game.playerRating)})`
  const opponent = `${game.opponentUsername} (${formatRating(game.opponentRating)})`
  const white = game.playerColor === 'white' ? player : opponent
  const black = game.playerColor === 'white' ? opponent : player

  return (
    <div className="game-header">
      <h1>
        {white} vs {black}
      </h1>
      <p>
        <span className={`result-${game.result}`}>{game.result}</span> by {describeEnding(game.resultReason)} ·{' '}
        {formatDate(game.playedAt)} · {game.openingName ?? game.eco ?? 'Unknown opening'} ·{' '}
        <a href={game.url} target="_blank" rel="noreferrer">
          View on Chess.com
        </a>
      </p>
    </div>
  )
}

// Numbered rows with white's and black's move side by side: "1. e4 e5".
type MoveListProps = {
  plies: Ply[]
  playerColor: Color
  selectedPly: number
  onSelect: (ply: number) => void
}

function MoveList({ plies, playerColor, selectedPly, onSelect }: MoveListProps) {
  const selectedRef = useRef<HTMLButtonElement>(null)

  // Keep the selected move visible inside the scrolling list.
  useEffect(() => {
    selectedRef.current?.scrollIntoView({ block: 'nearest' })
  }, [selectedPly])

  const rows: Ply[][] = []
  for (let i = 0; i < plies.length; i += 2) {
    rows.push(plies.slice(i, i + 2))
  }

  return (
    <ol className="move-list">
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
