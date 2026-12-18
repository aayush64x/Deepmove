import type { Color } from '../api/games.ts'
import { describeSwing, sideHelped, type KeyMoment } from '../keyMoments.ts'
import { Button } from './ui.tsx'

type Props = {
  moments: KeyMoment[]
  playerColor: Color
  selectedPly: number
  onSelect: (ply: number) => void
}

// The game's turning points, biggest first, with buttons to step through them in game order.
export default function KeyMoments({ moments, playerColor, selectedPly, onSelect }: Props) {
  const pliesInGameOrder = moments.map((moment) => moment.ply).sort((a, b) => a - b)
  const next = pliesInGameOrder.find((ply) => ply > selectedPly)
  const previous = pliesInGameOrder.findLast((ply) => ply < selectedPly)

  return (
    <div className="card key-moments">
      <div className="key-moments-header">
        <h2>Key moments</h2>
        {moments.length > 0 && (
          <div className="key-moments-steps">
            <Button
              size="small"
              variant="ghost"
              onClick={() => previous !== undefined && onSelect(previous)}
              disabled={previous === undefined}
              aria-label="Previous key moment"
              title="Previous key moment (J)"
            >
              ‹ Prev
            </Button>
            <Button
              size="small"
              variant="ghost"
              onClick={() => next !== undefined && onSelect(next)}
              disabled={next === undefined}
              aria-label="Next key moment"
              title="Next key moment (K)"
            >
              Next ›
            </Button>
          </div>
        )}
      </div>
      {moments.length === 0 ? (
        <p className="key-moments-empty">No big swings: nobody's chances moved by 20% in one move.</p>
      ) : (
        <ol className="key-moments-list">
          {moments.map((moment) => {
            const isPlayer = moment.color === playerColor
            const helpedPlayer = sideHelped(moment) === playerColor
            return (
              <li key={moment.ply}>
                <button
                  type="button"
                  className={moment.ply === selectedPly ? 'key-moment selected' : 'key-moment'}
                  onClick={() => onSelect(moment.ply)}
                >
                  <span className="key-moment-move">{formatMove(moment)}</span>
                  <span className="key-moment-who">{isPlayer ? 'You' : 'Opponent'}</span>
                  <span className={helpedPlayer ? 'key-moment-swing good-for-you' : 'key-moment-swing bad-for-you'}>
                    {describeSwing(moment)}
                  </span>
                </button>
              </li>
            )
          })}
        </ol>
      )}
    </div>
  )
}

// "12. Nf3" for White, "12... Nf6" for Black.
function formatMove(moment: KeyMoment): string {
  const moveNumber = Math.ceil(moment.ply / 2)
  return moment.color === 'white' ? `${moveNumber}. ${moment.san}` : `${moveNumber}... ${moment.san}`
}
