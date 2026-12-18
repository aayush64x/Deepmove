// Numbers with small bars, shared by the Insights and Openings tables.
import { percent } from '../insights.ts'

export function Record({ wins, losses, draws }: { wins: number; losses: number; draws: number }) {
  return (
    <span className="record">
      <span className="result-win">{wins}</span>
      <span className="muted"> – </span>
      <span className="result-loss">{losses}</span>
      <span className="muted"> – </span>
      <span className="result-draw">{draws}</span>
    </span>
  )
}

export function WinRateCell({ winRate }: { winRate: number | null }) {
  return (
    <span className="bar-cell">
      <span className="bar-value">{percent(winRate)}</span>
      {winRate !== null && <Bar fraction={winRate / 100} tone="win" />}
    </span>
  )
}

type Tone = 'win' | 'loss' | 'draw' | 'mistake' | 'blunder'

// A number with a small bar next to it, scaled to the largest number in the column.
export function BarCell({ value, max, tone, decimals = 1 }: { value: number | null; max: number; tone: Tone; decimals?: number }) {
  return (
    <span className="bar-cell">
      <span className="bar-value">{value === null ? '—' : value.toFixed(decimals)}</span>
      {value !== null && <Bar fraction={max > 0 ? value / max : 0} tone={tone} />}
    </span>
  )
}

const barWidth = 80
const barHeight = 8

function Bar({ fraction, tone }: { fraction: number; tone: Tone }) {
  const filled = Math.max(0, Math.min(1, fraction)) * barWidth
  return (
    <svg className="bar" width={barWidth} height={barHeight} viewBox={`0 0 ${barWidth} ${barHeight}`} aria-hidden="true">
      <rect className="bar-track" width={barWidth} height={barHeight} rx={barHeight / 2} />
      {filled > 0 && <rect className={`bar-fill bar-${tone}`} width={Math.max(filled, barHeight)} height={barHeight} rx={barHeight / 2} />}
    </svg>
  )
}
