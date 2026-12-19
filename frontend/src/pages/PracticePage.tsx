import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { Chess } from 'chess.js'
import { Chessboard, type PieceDropHandlerArgs, type PieceHandlerArgs } from 'react-chessboard'
import { ApiError } from '../api/client.ts'
import {
  practiceLimit,
  useCheckPracticeMove,
  usePracticePositions,
  type PracticeCheck,
  type PracticePosition,
} from '../api/practice.ts'
import type { MotifId } from '../api/weaknesses.ts'
import MotifTags from '../components/MotifTags.tsx'
import { Button, EmptyState, ErrorBox, Loading, Notice, PageHeader } from '../components/ui.tsx'
import { formatLine, labelMarkers } from '../evaluation.ts'
import { formatDate, formatDay } from '../format.ts'
import { motifIds, motifs } from '../motifs.ts'

const bestMoveArrowColor = 'rgba(0, 130, 200, 0.8)'

export default function PracticePage() {
  const [motif, setMotif] = useState<MotifId | null>(null)
  const { data: positions, isPending, isError, error } = usePracticePositions(motif)
  // null until the player moves on: then the page starts at the position named in the link
  // (/practice?game=12&ply=23, from the Training page), or at the first one.
  const [chosenIndex, setIndex] = useState<number | null>(null)
  const [searchParams] = useSearchParams()
  // Positions finished this visit, and how many of those were found without showing the answer.
  const [done, setDone] = useState(0)
  const [solved, setSolved] = useState(0)

  function chooseMotif(next: MotifId | null) {
    setMotif(next)
    setIndex(0)
  }

  const subtitle = 'Positions from your games where you made a mistake or blunder. Find a better move.'
  const filter = <MotifFilter motif={motif} onChange={chooseMotif} />

  if (isPending) {
    return <Loading label="Loading your mistakes…" />
  }
  if (isError) {
    return <ErrorBox title="Could not load practice positions" message={error.message} />
  }

  if (positions.length === 0 && motif) {
    return (
      <section>
        <PageHeader title="Practice" subtitle={subtitle} actions={filter} />
        <div className="card">
          <EmptyState
            title={`No positions for “${motifs[motif].name}”`}
            action={<Button onClick={() => chooseMotif(null)}>Show all mistakes</Button>}
          >
            None of your recent mistakes and blunders has this pattern.
          </EmptyState>
        </div>
      </section>
    )
  }

  if (positions.length === 0) {
    return (
      <section>
        <PageHeader title="Practice" />
        <div className="card">
          <EmptyState
            title="No mistakes to practice yet"
            action={
              <Link to="/" className="button button-primary">
                Analyze your games
              </Link>
            }
          >
            Once Stockfish has analyzed some of your games, the positions where you went wrong show up here.
          </EmptyState>
        </div>
      </section>
    )
  }

  const index = chosenIndex ?? startIndex(positions, searchParams)
  const actions = (
    <>
      <span className="practice-progress">
        {done} done this session · {solved} found
      </span>
      {filter}
    </>
  )

  if (index >= positions.length) {
    return (
      <section>
        <PageHeader title="Practice" subtitle={subtitle} actions={actions} />
        <div className="card">
          <EmptyState
            title={`You went through all ${positions.length} positions`}
            action={
              <Button variant="primary" onClick={() => setIndex(0)}>
                Start over
              </Button>
            }
          >
            These are your {practiceLimit} most recent mistakes and blunders. Analyze more games to get new ones.
          </EmptyState>
        </div>
      </section>
    )
  }

  function finish(wasSolved: boolean) {
    setDone((count) => count + 1)
    if (wasSolved) setSolved((count) => count + 1)
    setIndex(index + 1)
  }

  const position = positions[index]
  return (
    <section>
      <PageHeader title="Practice" subtitle={subtitle} actions={actions} />
      {/* `key` gives every position a fresh board and result. */}
      <PracticeBoard
        key={`${position.gameId}-${position.ply}`}
        position={position}
        number={index + 1}
        total={positions.length}
        onNext={finish}
      />
    </section>
  )
}

type BoardProps = {
  position: PracticePosition
  number: number
  total: number
  // Called with whether the player found a good move without showing the answer.
  onNext: (solved: boolean) => void
}

function PracticeBoard({ position, number, total, onNext }: BoardProps) {
  const checkMove = useCheckPracticeMove()
  // The board as shown: the position to solve, or the position after the player's try.
  const [fen, setFen] = useState(position.fenBefore)
  const [tryUci, setTryUci] = useState<string | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const [answerShown, setAnswerShown] = useState(false)
  // Once a good move was found it counts as solved, even if the player tries again afterwards.
  const [solved, setSolved] = useState(false)

  const check = checkMove.data
  const canMove = tryUci === null && !answerShown

  function canDragPiece({ piece }: PieceHandlerArgs) {
    return canMove && piece.pieceType[0] === position.playerColor[0]
  }

  function onPieceDrop({ sourceSquare, targetSquare }: PieceDropHandlerArgs): boolean {
    if (!canMove || !targetSquare || targetSquare === sourceSquare) {
      return false
    }
    const game = new Chess(position.fenBefore)
    let uci: string
    try {
      // Promotions always become a queen.
      uci = game.move({ from: sourceSquare, to: targetSquare, promotion: 'q' }).lan
    } catch {
      setMessage('That move is not legal here.')
      return false
    }

    setMessage(null)
    setFen(game.fen())
    setTryUci(uci)
    checkMove.mutate(
      { gameId: position.gameId, ply: position.ply, uci },
      {
        onSuccess: (result) => {
          if (result.result !== 'miss') setSolved(true)
        },
        onError: (error) => {
          // Put the piece back so the player can try again.
          resetBoard()
          setMessage(error instanceof ApiError && error.code === 'illegal_move' ? 'That move is not legal here.' : error.message)
        },
      },
    )
    return true
  }

  function resetBoard() {
    setFen(position.fenBefore)
    setTryUci(null)
  }

  function tryAgain() {
    resetBoard()
    setMessage(null)
    checkMove.reset()
  }

  function showAnswer() {
    resetBoard()
    setAnswerShown(true)
  }

  // The engine's move is drawn once the player has found it, got close, or asked for the answer.
  const revealBest = check && (check.result !== 'miss' || answerShown)
  const arrows = revealBest ? [arrowFor(check.bestUci)] : []
  const squareStyles = tryUci ? highlight(tryUci) : {}
  const sideToMove = position.playerColor === 'white' ? 'White' : 'Black'

  return (
    <div className="review practice">
      <div className="board-column">
        <div className="board">
          <Chessboard
            options={{
              position: fen,
              boardOrientation: position.playerColor,
              allowDragging: canMove,
              allowDrawingArrows: false,
              canDragPiece,
              onPieceDrop,
              arrows,
              squareStyles,
            }}
          />
        </div>
      </div>
      <div className="side-column">
        <div className="card card-padded practice-prompt">
          <p className="practice-count">
            Position {number} of {total}
          </p>
          <p className="practice-question">
            You played{' '}
            <strong>
              {position.playedSan}
              <span className={`label-${position.label}`}>{labelMarkers[position.label]}</span>
            </strong>{' '}
            here. Find a better move.
          </p>
          <p className="muted">
            {sideToMove} to move · vs {position.opponentUsername} · {formatDate(position.playedAt)}
          </p>
          <MotifTags tags={position.motifs} />
          <ReviewStatusPill position={position} />
          {message && <Notice tone="error">{message}</Notice>}
          {checkMove.isPending && <Notice tone="busy">Checking your move…</Notice>}
        </div>

        {check && <CheckResult check={check} ply={position.ply} answerShown={answerShown} />}

        <div className="button-row practice-actions">
          {check?.result === 'miss' && !answerShown && (
            <>
              <Button onClick={tryAgain}>Try again</Button>
              <Button onClick={showAnswer}>Show answer</Button>
            </>
          )}
          {check && check.result !== 'miss' && <Button onClick={tryAgain}>Try another move</Button>}
          <Button variant={check ? 'primary' : 'ghost'} onClick={() => onNext(solved)} disabled={checkMove.isPending}>
            {check ? 'Next position' : 'Skip'}
          </Button>
        </div>

        <Link to={`/games/${position.gameId}?ply=${position.ply}`} className="practice-review-link">
          Open in game review →
        </Link>
      </div>
    </div>
  )
}

// The position named by ?game=&ply=, or the first one when there is none or it is not in the list.
function startIndex(positions: PracticePosition[], searchParams: URLSearchParams) {
  const gameId = Number(searchParams.get('game'))
  const ply = Number(searchParams.get('ply'))
  const found = positions.findIndex((position) => position.gameId === gameId && position.ply === ply)
  return Math.max(found, 0)
}

// Where the position stands in the review schedule (docs/contracts/training.md).
function ReviewStatusPill({ position }: { position: PracticePosition }) {
  if (position.reviewStatus === 'due') {
    return <span className="pill pill-due review-status">Due today</span>
  }
  if (position.reviewStatus === 'new' || !position.dueOn) {
    return <span className="pill review-status">New</span>
  }
  return <span className="pill pill-win review-status">Next review {formatDay(position.dueOn)}</span>
}

function MotifFilter({ motif, onChange }: { motif: MotifId | null; onChange: (motif: MotifId | null) => void }) {
  return (
    <select
      className="select"
      aria-label="Kind of mistake"
      value={motif ?? ''}
      onChange={(event) => onChange((event.target.value || null) as MotifId | null)}
    >
      <option value="">All mistakes</option>
      {motifIds.map((id) => (
        <option key={id} value={id}>
          {motifs[id].name}
        </option>
      ))}
    </select>
  )
}

const resultText = {
  best: { tone: 'best', title: 'Correct!', text: 'That is the engine’s move.' },
  good: { tone: 'good', title: 'Good enough', text: 'Not the engine’s first choice, but it keeps your position.' },
  miss: { tone: 'blunder', title: 'Not quite', text: 'That move still gives away too much.' },
}

function CheckResult({ check, ply, answerShown }: { check: PracticeCheck; ply: number; answerShown: boolean }) {
  const { tone, title, text } = resultText[check.result]
  const revealBest = check.result !== 'miss' || answerShown

  return (
    <div className={`card analysis-panel tone-${tone}`} aria-live="polite">
      <p className="analysis-headline">
        <span className={`label-${tone}`}>{title}</span>
        <span className="muted"> · </span>
        You tried <strong>{check.yourSan}</strong>
      </p>
      <p>
        {text}
        {check.result !== 'best' && <> It loses {check.winLoss.toFixed(1)} win% points compared with the best move.</>}
      </p>
      {revealBest && check.result !== 'best' && (
        <p>
          The best move was <strong>{check.bestSan}</strong>.
        </p>
      )}
      {revealBest && (
        <dl className="analysis-facts">
          <dt>Engine line</dt>
          <dd>{formatLine(check.bestLine, ply)}</dd>
        </dl>
      )}
    </div>
  )
}

function arrowFor(uci: string) {
  return { startSquare: uci.slice(0, 2), endSquare: uci.slice(2, 4), color: bestMoveArrowColor }
}

// "e2e4" (or "e7e8q") -> yellow tint on e2 and e4.
function highlight(uci: string) {
  const style = { backgroundColor: 'rgba(255, 214, 0, 0.45)' }
  return { [uci.slice(0, 2)]: style, [uci.slice(2, 4)]: style }
}
