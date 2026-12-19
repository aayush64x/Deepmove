import type { ProgressBlock } from '../api/summary.ts'
import { formatShortDate } from '../format.ts'

// Improvement over time (docs/contracts/progress.md): a small line per metric, then the numbers.

type Metric = {
  name: string
  field: 'winRate' | 'blundersPerGame' | 'averageWinLossPerMove' | 'practiceAccuracy'
  unit: string
  // Whether a higher number means the player got better.
  higherIsBetter: boolean
}

const metrics: Metric[] = [
  { name: 'Win rate', field: 'winRate', unit: '%', higherIsBetter: true },
  { name: 'Blunders per game', field: 'blundersPerGame', unit: '', higherIsBetter: false },
  { name: 'Win% lost per move', field: 'averageWinLossPerMove', unit: '', higherIsBetter: false },
  { name: 'Practice accuracy', field: 'practiceAccuracy', unit: '%', higherIsBetter: true },
]

export default function Progress({ blocks }: { blocks: ProgressBlock[] }) {
  return (
    <>
      <ul className="progress-grid">
        {metrics.map((metric) => (
          <li key={metric.field} className="card progress-metric">
            <MetricLine metric={metric} blocks={blocks} />
          </li>
        ))}
      </ul>
      <div className="card table-card progress-table-card">
        <div className="table-scroll">
          <table className="summary-table progress-table">
            <thead>
              <tr>
                <th>Games</th>
                {metrics.map((metric) => (
                  <th key={metric.field}>{metric.name}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {blocks.map((block) => (
                <tr key={block.fromGame}>
                  <td>
                    {blockName(block)}
                    <span className="muted"> · {dateRange(block)}</span>
                  </td>
                  {metrics.map((metric) => (
                    <td key={metric.field}>{formatValue(block[metric.field], metric)}</td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
      <p className="table-note">
        Blunders and win% lost count analyzed games only. Practice accuracy counts your first try of a day on each
        position, made while you played those games.
      </p>
    </>
  )
}

// Size of one small line in SVG units; it scales with its card.
const width = 240
const height = 56
const pad = 6

function MetricLine({ metric, blocks }: { metric: Metric; blocks: ProgressBlock[] }) {
  const points = blocks
    .map((block, index) => ({ block, index, value: block[metric.field] }))
    .filter((point): point is { block: ProgressBlock; index: number; value: number } => point.value !== null)
  const latest = points.at(-1)

  return (
    <>
      <span className="stat-label">{metric.name}</span>
      <span className="progress-value">
        {latest ? formatValue(latest.value, metric) : '—'}
        {points.length >= 2 && <Change first={points[0].value} last={latest!.value} metric={metric} />}
      </span>
      {points.length === 0 ? (
        <p className="muted progress-empty">No data yet.</p>
      ) : (
        <Sparkline metric={metric} points={points} count={blocks.length} />
      )}
    </>
  )
}

function Sparkline({
  metric,
  points,
  count,
}: {
  metric: Metric
  points: { block: ProgressBlock; index: number; value: number }[]
  count: number
}) {
  const values = points.map((point) => point.value)
  // Percentages keep their whole 0-100 scale, so a small wobble does not look like a big swing.
  const low = metric.unit === '%' ? 0 : Math.min(0, ...values)
  const high = metric.unit === '%' ? 100 : Math.max(...values, 1)

  function x(index: number) {
    return count === 1 ? width / 2 : pad + (index / (count - 1)) * (width - 2 * pad)
  }
  function y(value: number) {
    return pad + (1 - (value - low) / (high - low)) * (height - 2 * pad)
  }

  return (
    <svg className="sparkline" viewBox={`0 0 ${width} ${height}`} role="img" aria-label={`${metric.name} per 10 games`}>
      <line className="sparkline-base" x1={0} x2={width} y1={y(low)} y2={y(low)} />
      <polyline className="sparkline-line" points={points.map((point) => `${x(point.index)},${y(point.value)}`).join(' ')} />
      {points.map((point) => (
        <g key={point.index}>
          <circle className="sparkline-dot" cx={x(point.index)} cy={y(point.value)} r={4} />
          {/* A bigger, invisible target, so the hover text is easy to reach. */}
          <circle className="sparkline-hit" cx={x(point.index)} cy={y(point.value)} r={12}>
            <title>
              {blockName(point.block)}: {formatValue(point.value, metric)}
            </title>
          </circle>
        </g>
      ))}
    </svg>
  )
}

function Change({ first, last, metric }: { first: number; last: number; metric: Metric }) {
  if (first === last) {
    return <span className="trend trend-same">Same</span>
  }
  const better = last > first === metric.higherIsBetter
  const arrow = last > first ? '↑' : '↓'
  return (
    <span className={better ? 'trend trend-better' : 'trend trend-worse'}>
      {arrow} {better ? 'Better' : 'Worse'}
    </span>
  )
}

function blockName(block: ProgressBlock) {
  return `Games ${block.fromGame}–${block.toGame}`
}

function dateRange(block: ProgressBlock) {
  const from = formatShortDate(block.firstPlayedAt)
  const to = formatShortDate(block.lastPlayedAt)
  return from === to ? from : `${from} – ${to}`
}

function formatValue(value: number | null, metric: Metric) {
  if (value === null) return '—'
  return metric.unit === '%' ? `${Math.round(value)}%` : value.toFixed(1)
}
