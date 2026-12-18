import { useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { Chessboard } from 'react-chessboard'
import { useGame, type GameDetail, type Ply } from '../api/games.ts'
import { describeEnding, formatClock, formatDate, formatRating } from '../format.ts'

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
  // 0 is the starting position; N is the position after game.plies[N - 1].
  const [selectedPly, setSelectedPly] = useState(0)
  const lastPly = game.plies.length

  function goTo(ply: number) {
    setSelectedPly(Math.max(0, Math.min(lastPly, ply)))
  }

  useArrowKeys(selectedPly, lastPly, goTo)

  const move = selectedPly > 0 ? game.plies[selectedPly - 1] : null
  const position = move ? move.fenAfter : game.initialFen

  return (
    <section>
      <GameHeader game={game} />
      <div className="review">
        <div className="board-column">
          <div className="board">
            <Chessboard
              options={{
                position,
                boardOrientation: game.playerColor,
                allowDragging: false,
                allowDrawingArrows: false,
                squareStyles: move ? lastMoveHighlight(move.uci) : {},
              }}
            />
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
          {move?.clockMs != null && (
            <p className="clock">
              Clock after {move.san}: {formatClock(move.clockMs)}
            </p>
          )}
        </div>
        <MoveList plies={game.plies} selectedPly={selectedPly} onSelect={goTo} />
      </div>
    </section>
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
function MoveList({ plies, selectedPly, onSelect }: { plies: Ply[]; selectedPly: number; onSelect: (ply: number) => void }) {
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
              className={ply.ply === selectedPly ? 'move selected' : 'move'}
              onClick={() => onSelect(ply.ply)}
            >
              {ply.san}
            </button>
          ))}
        </li>
      ))}
    </ol>
  )
}

// ArrowLeft/ArrowRight step one ply, Home/End jump to the start or the end.
function useArrowKeys(selectedPly: number, lastPly: number, goTo: (ply: number) => void) {
  useEffect(() => {
    function handleKeyDown(event: KeyboardEvent) {
      const targets: Record<string, number> = {
        ArrowLeft: selectedPly - 1,
        ArrowRight: selectedPly + 1,
        Home: 0,
        End: lastPly,
      }
      if (event.key in targets) {
        event.preventDefault()
        goTo(targets[event.key])
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [selectedPly, lastPly, goTo])
}

// "e2e4" (or "e7e8q") -> yellow tint on e2 and e4.
function lastMoveHighlight(uci: string) {
  const highlight = { backgroundColor: 'rgba(255, 214, 0, 0.45)' }
  return { [uci.slice(0, 2)]: highlight, [uci.slice(2, 4)]: highlight }
}
