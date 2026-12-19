import type { RatingPoint } from '../api/summary.ts'
import { formatDate } from '../format.ts'

type Props = {
  // Oldest first.
  points: RatingPoint[]
  // Null: the player set no goal, so there is no goal line.
  goal: number | null
}

// Size of the drawing in SVG units. The SVG scales with the page width and keeps its shape, so text stays readable.
const width = 600
const height = 220
const margin = { top: 14, right: 64, bottom: 28, left: 44 }
const plotWidth = width - margin.left - margin.right
const plotHeight = height - margin.top - margin.bottom

// The player's rating over time as a line, with a dashed line at the goal rating when there is one.
export default function RatingChart({ points, goal }: Props) {
  if (points.length === 0) {
    return <p className="muted">No ratings yet.</p>
  }

  const ratings = points.map((point) => point.rating)
  const shown = goal === null ? ratings : [...ratings, goal]
  const ticks = yTicks(Math.min(...shown), Math.max(...shown))
  const lowest = ticks[0]
  const highest = ticks[ticks.length - 1]
  const times = points.map((point) => new Date(point.playedAt).getTime())
  const firstTime = times[0]
  const lastTime = times[times.length - 1]

  function x(time: number) {
    // One game (or all on the same moment): put it in the middle.
    if (lastTime === firstTime) {
      return margin.left + plotWidth / 2
    }
    return margin.left + ((time - firstTime) / (lastTime - firstTime)) * plotWidth
  }
  function y(rating: number) {
    return margin.top + plotHeight - ((rating - lowest) / (highest - lowest)) * plotHeight
  }

  const linePoints = points.map((point, index) => `${x(times[index])},${y(point.rating)}`).join(' ')
  const latest = points[points.length - 1]
  const latestX = x(lastTime)
  const latestY = y(latest.rating)

  return (
    <svg className="rating-chart" viewBox={`0 0 ${width} ${height}`} role="img" aria-label={`Rating over time, latest ${latest.rating}`}>
      {ticks.map((tick) => (
        <g key={tick}>
          <line className="rating-grid" x1={margin.left} x2={margin.left + plotWidth} y1={y(tick)} y2={y(tick)} />
          <text className="rating-axis-text" x={margin.left - 6} y={y(tick)} textAnchor="end" dominantBaseline="middle">
            {tick}
          </text>
        </g>
      ))}
      {goal !== null && (
        <>
          <line className="rating-goal" x1={margin.left} x2={margin.left + plotWidth} y1={y(goal)} y2={y(goal)} />
          <text className="rating-goal-text" x={margin.left + plotWidth + 6} y={y(goal)} dominantBaseline="middle">
            Goal {goal}
          </text>
        </>
      )}
      <polyline className="rating-line" points={linePoints} />
      <circle className="rating-latest-dot" cx={latestX} cy={latestY} r={4} />
      <text className="rating-latest-text" x={latestX + 8} y={latestY} dominantBaseline="middle">
        {latest.rating}
      </text>
      <text className="rating-axis-text" x={margin.left} y={height - 8} textAnchor="start">
        {formatDate(points[0].playedAt)}
      </text>
      {points.length > 1 && (
        <text className="rating-axis-text" x={margin.left + plotWidth} y={height - 8} textAnchor="end">
          {formatDate(latest.playedAt)}
        </text>
      )}
    </svg>
  )
}

// Round tick values from just below `min` to just above `max`, about 5 of them: 400, 600, 800, ...
function yTicks(min: number, max: number): number[] {
  const steps = [10, 25, 50, 100, 200, 250, 500, 1000]
  const step = steps.find((candidate) => (max - min) / candidate <= 5) ?? 1000
  const first = Math.floor(min / step) * step
  const last = Math.max(Math.ceil(max / step) * step, first + step)
  const ticks: number[] = []
  for (let tick = first; tick <= last; tick += step) {
    ticks.push(tick)
  }
  return ticks
}
