import { Chess } from 'chess.js'
import { Fragment } from 'react'
import { Chessboard } from 'react-chessboard'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import type { Color } from '../api/games.ts'
import {
  lineQuery,
  maxTreePlies,
  readColor,
  readMoves,
  useOpeningTree,
  type NextMove,
  type OpeningTree,
} from '../api/openings.ts'
import { Record } from '../components/stats.tsx'
import { Button, EmptyState, ErrorBox, Loading, PageHeader } from '../components/ui.tsx'
import { moveLabel, plural } from '../format.ts'
import { percent } from '../insights.ts'

// The line and the color live in the URL (/openings?color=white&moves=e4,e5), so the back button
// steps back through the tree and a position can be linked to.
export default function OpeningsPage() {
  const [searchParams] = useSearchParams()
  const color = readColor(searchParams.get('color'))
  const moves = readMoves(searchParams.get('moves'))
  const { data: tree, isPending, isError, error } = useOpeningTree(color, moves)

  return (
    <section>
      <PageHeader
        title="Openings"
        subtitle="What you play in the first 10 moves of your games, and how those games go."
        actions={<ColorToggle color={color} />}
      />
      <div className="review">
        <div className="board-column">
          <div className="board">
            <Chessboard
              options={{
                // The backend's position once it is known; until then (or when no game got here) the
                // same position worked out from the moves.
                position: tree?.fen ?? positionAfter(moves),
                boardOrientation: color,
                allowDragging: false,
                allowDrawingArrows: false,
              }}
            />
          </div>
        </div>
        <div className="side-column">
          <Breadcrumb color={color} moves={moves} />
          {isPending && <Loading label="Loading your openings…" />}
          {isError && <ErrorBox title="Could not load your openings" message={error.message} />}
          {tree && <TreeDetails tree={tree} color={color} moves={moves} />}
        </div>
      </div>
    </section>
  )
}

function openingsPath(color: Color, moves: string[]): string {
  return `/openings?${lineQuery(color, moves)}`
}

// Moves that chess.js does not accept leave the board at the last legal position.
function positionAfter(moves: string[]): string {
  const game = new Chess()
  try {
    moves.forEach((san) => game.move(san))
  } catch {
    // Keep the position reached so far.
  }
  return game.fen()
}

function colorName(color: Color): string {
  return color === 'white' ? 'White' : 'Black'
}

// Switching color starts again from the first move: the two trees have nothing in common.
function ColorToggle({ color }: { color: Color }) {
  const navigate = useNavigate()
  const colors: Color[] = ['white', 'black']
  return (
    <div className="button-row" role="group" aria-label="Your color">
      {colors.map((option) => (
        <Button
          key={option}
          variant={option === color ? 'primary' : 'secondary'}
          aria-pressed={option === color}
          onClick={() => navigate(openingsPath(option, []))}
        >
          As {colorName(option)}
        </Button>
      ))}
    </div>
  )
}

// "Start 1. e4 e5 2. Nf3": every step but the current one goes back to that point.
function Breadcrumb({ color, moves }: { color: Color; moves: string[] }) {
  return (
    <nav className="card card-padded opening-line" aria-label="Moves so far">
      {moves.length === 0 ? <span aria-current="step">Start</span> : <Link to={openingsPath(color, [])}>Start</Link>}
      {moves.map((san, index) => {
        const isCurrent = index === moves.length - 1
        return (
          <Fragment key={index}>
            {index % 2 === 0 && <span className="muted">{index / 2 + 1}.</span>}
            {isCurrent ? (
              <span aria-current="step">{san}</span>
            ) : (
              <Link to={openingsPath(color, moves.slice(0, index + 1))}>{san}</Link>
            )}
          </Fragment>
        )
      })}
    </nav>
  )
}

function TreeDetails({ tree, color, moves }: { tree: OpeningTree; color: Color; moves: string[] }) {
  if (tree.games === 0 && moves.length === 0) {
    return (
      <div className="card">
        <EmptyState
          title={`No games as ${colorName(color)} yet`}
          action={
            <Link to="/" className="button button-secondary">
              Go to your games
            </Link>
          }
        >
          Import more games, or look at your games with the other color.
        </EmptyState>
      </div>
    )
  }
  if (tree.games === 0) {
    return (
      <div className="card">
        <EmptyState
          title="None of your games reached this position"
          action={
            <Link to={openingsPath(color, [])} className="button button-secondary">
              Back to the start
            </Link>
          }
        />
      </div>
    )
  }

  const opponentColor = color === 'white' ? 'Black' : 'White'
  return (
    <>
      <p className="muted">
        {tree.playerToMove
          ? `Your move as ${colorName(color)}. What you played here:`
          : `${opponentColor} to move. What your opponents played here:`}
      </p>
      {tree.nextMoves.length > 0 ? (
        <NextMovesTable tree={tree} color={color} moves={moves} />
      ) : (
        <div className="card">
          <EmptyState title={moves.length >= maxTreePlies ? 'End of the opening' : 'No game went on from here'}>
            {moves.length >= maxTreePlies
              ? 'This page covers the first 10 moves.'
              : 'Every game that reached this position ended here.'}
          </EmptyState>
        </div>
      )}
      <Link to={`/?${lineQuery(color, moves)}`} className="opening-games-link">
        See the {plural(tree.games, 'game')}
      </Link>
    </>
  )
}

function NextMovesTable({ tree, color, moves }: { tree: OpeningTree; color: Color; moves: string[] }) {
  const navigate = useNavigate()
  const pathAfter = (move: NextMove) => openingsPath(color, [...moves, move.san])

  return (
    <div className="card table-card">
      <div className="table-scroll">
        <table className="insights-table next-moves-table">
          <thead>
            <tr>
              <th>Move</th>
              <th>Games</th>
              <th>W – L – D</th>
              <th>Win rate</th>
              <th title="Average win % you lost per move in moves 1–10 of the analyzed games">Avg win% lost</th>
              {tree.playerToMove && <th title="How often this was Stockfish's best move here">Engine best</th>}
            </tr>
          </thead>
          <tbody>
            {tree.nextMoves.map((move) => (
              <tr key={move.san} onClick={() => navigate(pathAfter(move))}>
                <td>
                  {/* A real link too, so the row works with the keyboard and middle-click. */}
                  <Link to={pathAfter(move)} className="next-move-link">
                    {moveLabel(moves.length, move.san)}
                  </Link>
                </td>
                <td>{move.games}</td>
                <td>
                  <Record wins={move.wins} losses={move.losses} draws={move.draws} />
                </td>
                <td>{percent(move.winRate)}</td>
                <td>{move.averageWinLossPerMove === null ? '—' : move.averageWinLossPerMove.toFixed(1)}</td>
                {tree.playerToMove && <td>{percent(move.bestMoveRate)}</td>}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}
