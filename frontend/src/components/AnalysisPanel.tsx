import type { Color, Ply } from '../api/games.ts'
import { formatLine, formatPercent, isBadMove } from '../evaluation.ts'

type Props = {
  // The selected ply, or null for the starting position.
  ply: Ply | null
  playerColor: Color
}

// What the engine thinks of the selected move, in words.
export default function AnalysisPanel({ ply, playerColor }: Props) {
  if (!ply?.analysis) {
    return null
  }
  const analysis = ply.analysis
  const isPlayer = ply.color === playerColor
  const who = isPlayer ? 'You' : 'Your opponent'
  const whose = isPlayer ? 'your' : 'their'

  if (!isBadMove(ply)) {
    return (
      <div className="analysis-panel">
        <p>
          {who} played <strong>{ply.san}</strong> <span className={`label-${analysis.label}`}>({analysis.label})</span>.{' '}
          {analysis.label === 'good' && <>The engine preferred {analysis.bestSan}.</>}
        </p>
      </div>
    )
  }

  return (
    <div className="analysis-panel">
      <p>
        {who} played <strong>{ply.san}</strong> <span className={`label-${analysis.label}`}>({analysis.label})</span>
      </p>
      <p>
        {analysis.bestSan} was best. After {ply.san} {whose} winning chances fell from {formatPercent(analysis.winBefore)} to{' '}
        {formatPercent(analysis.winAfter)}.
      </p>
      {analysis.flags.includes('missed_mate') && <p>{who} had a forced mate here.</p>}
      {analysis.flags.includes('missed_win') && (
        <p>{isPlayer ? 'Your opponent' : 'You'} had just made a mistake, and this move gave most of it back.</p>
      )}
      <p className="analysis-facts">
        Win chance {formatPercent(analysis.winBefore)} → {formatPercent(analysis.winAfter)} ·{' '}
        {analysis.winLoss.toFixed(1)} points lost
      </p>
      <p className="analysis-facts">
        Best was <strong>{analysis.bestSan}</strong> · Engine line: {formatLine(analysis.bestLine, ply.ply)}
      </p>
    </div>
  )
}
