import type { MouseEvent } from 'react'
import type { GameDetail } from '../api/games.ts'
import { whitePercentsByPly } from '../evaluation.ts'
import { describeSwing, type KeyMoment } from '../keyMoments.ts'

type Props = {
  game: GameDetail
  selectedPly: number
  keyMoments: KeyMoment[]
  onSelect: (ply: number) => void
}

// Size of the drawing in SVG units; the SVG itself stretches to the page width.
const width = 600
const height = 80
// Room above and below the line so the dots at 0% and 100% are not cut off.
const padding = 7

// White's winning chances after every ply as a line, with the area under it filled white.
// Click anywhere to jump to that ply.
export default function EvalGraph({ game, selectedPly, keyMoments, onSelect }: Props) {
  const percents = whitePercentsByPly(game)
  const lastPly = percents.length - 1

  function x(ply: number) {
    return lastPly === 0 ? 0 : (ply / lastPly) * width
  }
  function y(percent: number) {
    return height - padding - (percent / 100) * (height - 2 * padding)
  }

  const linePoints = percents.map((percent, ply) => `${x(ply)},${y(percent)}`).join(' ')
  const areaPoints = `0,${y(0)} ${linePoints} ${width},${y(0)}`

  const playerBlunders = game.plies.filter(
    (ply) => ply.color === game.playerColor && ply.analysis?.label === 'blunder',
  )

  function handleClick(event: MouseEvent<SVGSVGElement>) {
    const box = event.currentTarget.getBoundingClientRect()
    const fraction = (event.clientX - box.left) / box.width
    onSelect(Math.round(fraction * lastPly))
  }

  return (
    <svg
      className="eval-graph"
      viewBox={`0 0 ${width} ${height}`}
      preserveAspectRatio="none"
      onClick={handleClick}
      role="img"
      aria-label="White's winning chances over the game. Click to jump to a move."
    >
      <polygon className="eval-graph-area" points={areaPoints} />
      <polyline className="eval-graph-line" points={linePoints} vectorEffect="non-scaling-stroke" />
      <line className="eval-graph-middle" x1={0} y1={height / 2} x2={width} y2={height / 2} vectorEffect="non-scaling-stroke" />
      <line className="eval-graph-selected" x1={x(selectedPly)} y1={0} x2={x(selectedPly)} y2={height} vectorEffect="non-scaling-stroke" />
      {/* Key moments are drawn before the blunder dots, a little bigger, so a blunder that was also
          a turning point shows as a red dot with a blue ring. */}
      {keyMoments.map((moment) => (
        <line
          key={moment.ply}
          className="eval-graph-key-moment"
          x1={x(moment.ply)}
          y1={y(percents[moment.ply])}
          x2={x(moment.ply)}
          y2={y(percents[moment.ply])}
          vectorEffect="non-scaling-stroke"
        >
          <title>
            Key moment: {Math.ceil(moment.ply / 2)}. {moment.san} ({describeSwing(moment)})
          </title>
        </line>
      ))}
      {playerBlunders.map((ply) => (
        // A zero-length line with round caps stays a circle even though the SVG is stretched.
        <line
          key={ply.ply}
          className="eval-graph-blunder"
          x1={x(ply.ply)}
          y1={y(percents[ply.ply])}
          x2={x(ply.ply)}
          y2={y(percents[ply.ply])}
          vectorEffect="non-scaling-stroke"
        >
          <title>
            Blunder: {Math.ceil(ply.ply / 2)}. {ply.san}
          </title>
        </line>
      ))}
    </svg>
  )
}
