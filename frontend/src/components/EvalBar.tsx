import type { Color, Evaluation } from '../api/games.ts'
import { formatEvaluation, whiteWinPercent } from '../evaluation.ts'

type Props = {
  evaluation: Evaluation
  fen: string
  // The player's side is drawn at the bottom, like the board.
  playerColor: Color
}

// A vertical bar beside the board: the white part is White's winning chances.
export default function EvalBar({ evaluation, fen, playerColor }: Props) {
  const whitePercent = whiteWinPercent(evaluation, fen)
  const whiteAtBottom = playerColor === 'white'
  const whiteIsAhead = whitePercent >= 50

  // The label sits at the end of the side that is ahead.
  const labelAtBottom = whiteIsAhead === whiteAtBottom

  return (
    <div className={whiteAtBottom ? 'eval-bar white-at-bottom' : 'eval-bar'} title="Engine evaluation">
      <div className="eval-bar-white" style={{ height: `${whitePercent}%` }} />
      <span
        className={whiteIsAhead ? 'eval-bar-label on-white' : 'eval-bar-label on-black'}
        style={labelAtBottom ? { bottom: 2 } : { top: 2 }}
      >
        {formatEvaluation(evaluation, fen)}
      </span>
    </div>
  )
}
