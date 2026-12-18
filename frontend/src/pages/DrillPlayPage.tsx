import { useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { Chess } from 'chess.js'
import { Chessboard, type PieceDropHandlerArgs, type PieceHandlerArgs } from 'react-chessboard'
import { ApiError } from '../api/client.ts'
import {
  categoryTitles,
  goalText,
  useDrills,
  usePlayDrillMove,
  useStartDrill,
  type Drill,
  type DrillOutcome,
} from '../api/drills.ts'
import { Button, ErrorBox, Loading, Notice, PageHeader } from '../components/ui.tsx'

export default function DrillPlayPage() {
  const { drillId } = useParams()
  const { data: drills, isPending, isError, error } = useDrills()

  if (isPending) {
    return <Loading label="Loading drill…" />
  }
  if (isError) {
    return <ErrorBox title="Could not load drills" message={error.message} />
  }

  const index = drills.findIndex((drill) => drill.id === drillId)
  if (index === -1) {
    return (
      <ErrorBox title="Drill not found" message={`There is no drill called “${drillId}”.`}>
        <Link to="/drills">Back to all drills</Link>
      </ErrorBox>
    )
  }

  const drill = drills[index]
  const next = drills[index + 1]
  return (
    <section>
      <Link to="/drills" className="back-link">
        ← All drills
      </Link>
      <PageHeader title={drill.title} subtitle={`${categoryTitles[drill.category]} · ${goalText(drill)}`} />
      {/* `key` gives every drill a fresh board. */}
      <DrillBoard key={drill.id} drill={drill} nextDrillId={next?.id} />
    </section>
  )
}

// One play-through of a drill: the board, the moves so far and the result.
// A session on the backend starts with the player's first move, so opening a drill stores nothing.
function DrillBoard({ drill, nextDrillId }: { drill: Drill; nextDrillId?: string }) {
  const startDrill = useStartDrill()
  const playMove = usePlayDrillMove()

  const [sessionId, setSessionId] = useState<number | null>(null)
  const [fen, setFen] = useState(drill.fen)
  const [moves, setMoves] = useState<string[]>([])
  const [lastMove, setLastMove] = useState<string | null>(null)
  const [outcome, setOutcome] = useState<DrillOutcome | null>(null)
  const [slipped, setSlipped] = useState(false)
  const [hintShown, setHintShown] = useState(false)
  const [message, setMessage] = useState<string | null>(null)

  const waiting = startDrill.isPending || playMove.isPending
  const canMove = !outcome && !waiting

  function restart() {
    setSessionId(null)
    setFen(drill.fen)
    setMoves([])
    setLastMove(null)
    setOutcome(null)
    setSlipped(false)
    setMessage(null)
  }

  function canDragPiece({ piece }: PieceHandlerArgs) {
    return canMove && piece.pieceType[0] === drill.playerColor[0]
  }

  function onPieceDrop({ sourceSquare, targetSquare }: PieceDropHandlerArgs): boolean {
    if (!canMove || !targetSquare || targetSquare === sourceSquare) {
      return false
    }
    const before = fen
    const game = new Chess(before)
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
    setLastMove(uci)
    sendMove(uci, before)
    return true
  }

  async function sendMove(uci: string, before: string) {
    try {
      let id = sessionId
      if (id === null) {
        id = (await startDrill.mutateAsync(drill.id)).sessionId
        setSessionId(id)
      }
      const answer = await playMove.mutateAsync({ sessionId: id, uci })
      setFen(answer.fen)
      setMoves((played) => [...played, answer.yourMove.san, ...(answer.reply ? [answer.reply.san] : [])])
      setLastMove(answer.reply?.uci ?? answer.yourMove.uci)
      setOutcome(answer.outcome)
      if (answer.goalSlipped) setSlipped(true)
    } catch (error) {
      // Put the piece back: nothing was stored, so the player can move again.
      setFen(before)
      setLastMove(null)
      setMessage(
        error instanceof ApiError && error.code === 'illegal_move'
          ? 'That move is not legal here.'
          : error instanceof Error
            ? error.message
            : 'Something went wrong.',
      )
    }
  }

  const squareStyles = lastMove ? highlight(lastMove) : {}
  const goalWord = drill.goal === 'win' ? 'win' : 'draw'

  return (
    <div className="review drill-play">
      <div className="board-column">
        <div className="board">
          <Chessboard
            options={{
              position: fen,
              boardOrientation: drill.playerColor,
              allowDragging: canMove,
              allowDrawingArrows: false,
              canDragPiece,
              onPieceDrop,
              squareStyles,
            }}
          />
        </div>
      </div>

      <div className="side-column">
        {outcome ? (
          <ResultBanner outcome={outcome} drill={drill} />
        ) : (
          <div className="card card-padded practice-prompt">
            <p className="practice-question">{goalText(drill)}.</p>
            <p className="muted">You move first. Stockfish plays the other side.</p>
            {hintShown ? (
              <p className="drill-hint">{drill.hint}</p>
            ) : (
              <Button size="small" className="drill-hint-button" onClick={() => setHintShown(true)}>
                Show hint
              </Button>
            )}
          </div>
        )}

        {waiting && <Notice tone="busy">Stockfish is thinking…</Notice>}
        {message && <Notice tone="error">{message}</Notice>}
        {slipped && !outcome && (
          <Notice tone="error">
            You let the {goalWord} slip: with best play this position is no longer a {goalWord}. Restart to try again.
          </Notice>
        )}

        <MoveList startFen={drill.fen} moves={moves} />

        <div className="button-row practice-actions">
          <Button onClick={restart} disabled={waiting || moves.length === 0}>
            Restart
          </Button>
          {nextDrillId && (
            <Link to={`/drills/${nextDrillId}`} className={`button ${outcome ? 'button-primary' : 'button-ghost'}`}>
              Next drill
            </Link>
          )}
        </div>
      </div>
    </div>
  )
}

const reasonText: Record<DrillOutcome['reason'], string> = {
  checkmate: 'Checkmate',
  stalemate: 'Stalemate',
  threefold_repetition: 'Draw by threefold repetition',
  fifty_moves: 'Draw by the 50-move rule',
  insufficient_material: 'Draw: not enough material to mate',
}

function ResultBanner({ outcome, drill }: { outcome: DrillOutcome; drill: Drill }) {
  const success = outcome.result === 'success'
  const title = success ? 'Goal reached' : drill.goal === 'win' ? 'No win this time' : 'The draw got away'
  return (
    <div className={`card analysis-panel ${success ? 'tone-best' : 'tone-blunder'}`} aria-live="polite">
      <p className="analysis-headline">
        <span className={success ? 'label-best' : 'label-blunder'}>{title}</span>
        <span className="muted"> · </span>
        {reasonText[outcome.reason]}
      </p>
      <p>
        {success
          ? 'Well played. On to the next drill, or restart to play it again.'
          : 'Restart to try again. The hint can help with the plan.'}
      </p>
      {!success && <p className="drill-hint">{drill.hint}</p>}
    </div>
  )
}

// The moves so far in rows of "12. Qd7 Ke4". A drill can start with Black to move ("1… Kd2").
function MoveList({ startFen, moves }: { startFen: string; moves: string[] }) {
  const [, sideToMove, , , , fullMove] = startFen.split(' ')
  // With Black to move first, an empty White slot comes before the first move.
  const slots = sideToMove === 'b' ? [null, ...moves] : moves
  const rows: { number: number; white: string | null; black: string | null }[] = []
  // Keeps the newest move in view.
  const listEnd = useRef<HTMLLIElement>(null)
  useEffect(() => {
    listEnd.current?.scrollIntoView({ block: 'nearest' })
  }, [moves.length])

  for (let i = 0; i < slots.length; i += 2) {
    rows.push({ number: Number(fullMove) + i / 2, white: slots[i], black: slots[i + 1] ?? null })
  }

  return (
    <div className="card move-list-card drill-moves">
      <p className="move-list-title">Moves</p>
      {rows.length === 0 ? (
        <p className="drill-moves-empty muted">Make your first move on the board.</p>
      ) : (
        <ol className="move-list">
          {rows.map((row, i) => (
            <li key={row.number} ref={i === rows.length - 1 ? listEnd : undefined}>
              <span className="move-number">{row.number}.</span>
              <span className="move drill-move">{row.white ?? '…'}</span>
              <span className="move drill-move">{row.black ?? ''}</span>
            </li>
          ))}
        </ol>
      )}
    </div>
  )
}

// "e2e4" (or "e7e8q") -> yellow tint on e2 and e4.
function highlight(uci: string) {
  const style = { backgroundColor: 'rgba(255, 214, 0, 0.45)' }
  return { [uci.slice(0, 2)]: style, [uci.slice(2, 4)]: style }
}
