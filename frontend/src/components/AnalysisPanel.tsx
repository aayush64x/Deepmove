import type { Color, Ply } from '../api/games.ts'
import { formatLine, formatPercent, isBadMove, labelMarkers } from '../evaluation.ts'
import MotifTags from './MotifTags.tsx'

type Props = {
  // The selected ply, or null for the starting position.
  ply: Ply | null
  playerColor: Color
}

const labelNames = {
  best: 'Best move',
  good: 'Good move',
  inaccuracy: 'Inaccuracy',
  mistake: 'Mistake',
  blunder: 'Blunder',
}

// What the engine thinks of the selected move, in words.
export default function AnalysisPanel({ ply, playerColor }: Props) {
  if (!ply?.analysis) {
    return <div className="card analysis-panel analysis-panel-empty">{emptyMessage(ply)}</div>
  }

  const analysis = ply.analysis
  const isPlayer = ply.color === playerColor
  const who = isPlayer ? 'You' : 'Your opponent'
  const whose = isPlayer ? 'your' : 'their'
  const marker = labelMarkers[analysis.label] ?? ''

  return (
    <div className={`card analysis-panel tone-${analysis.label}`} aria-live="polite">
      <p className="analysis-headline">
        <span className={`label-${analysis.label}`}>
          {labelNames[analysis.label]} {marker}
        </span>
        <span className="muted"> · </span>
        {who} played <strong>{ply.san}</strong>
      </p>
      {!isBadMove(ply) ? (
        analysis.label === 'good' && <p className="muted">The engine slightly preferred {analysis.bestSan}.</p>
      ) : (
        <>
          <p>
            <strong>{analysis.bestSan}</strong> was best. After {ply.san} {whose} winning chances fell from{' '}
            {formatPercent(analysis.winBefore)} to {formatPercent(analysis.winAfter)}.
          </p>
          {analysis.flags.includes('missed_mate') && <p>{who} had a forced mate here.</p>}
          {analysis.flags.includes('missed_win') && (
            <p>{isPlayer ? 'Your opponent' : 'You'} had just made a mistake, and this move gave most of it back.</p>
          )}
          <MotifTags tags={analysis.motifs} showDetail />
          <dl className="analysis-facts">
            <dt>Win chance</dt>
            <dd>
              {formatPercent(analysis.winBefore)} → {formatPercent(analysis.winAfter)} ({analysis.winLoss.toFixed(1)}{' '}
              points lost)
            </dd>
            <dt>Engine line</dt>
            <dd>{formatLine(analysis.bestLine, ply.ply)}</dd>
          </dl>
        </>
      )}
    </div>
  )
}

function emptyMessage(ply: Ply | null): string {
  if (!ply) {
    return 'Starting position. Step through the moves, or jump to your next mistake.'
  }
  return 'No engine verdict for this move.'
}
