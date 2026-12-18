import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import {
  useInsights,
  type ColorInsight,
  type Insights,
  type OpeningInsight,
  type PhaseInsight,
  type ReasonCount,
  type TimeOfDayInsight,
} from '../api/insights.ts'
import { EmptyState, ErrorBox, Loading, PageHeader } from '../components/ui.tsx'
import { describeEnding } from '../format.ts'
import {
  colorTakeaway,
  openingTakeaway,
  percent,
  phaseTakeaway,
  resultReasonTakeaway,
  timeOfDayTakeaway,
} from '../insights.ts'

export default function InsightsPage() {
  const { data: insights, isPending, isError, error } = useInsights()

  if (isPending) {
    return <Loading label="Loading insights…" />
  }
  if (isError) {
    return <ErrorBox title="Could not load insights" message={error.message} />
  }

  if (insights.gamesTotal === 0) {
    return (
      <section>
        <PageHeader title="Insights" />
        <div className="card">
          <EmptyState
            title="No games yet"
            action={
              <Link to="/" className="button button-primary">
                Import your games
              </Link>
            }
          >
            See where you win and where you make mistakes once you have imported some games.
          </EmptyState>
        </div>
      </section>
    )
  }

  return (
    <section>
      <PageHeader
        title="Insights"
        subtitle={`Across your ${insights.gamesTotal} imported games. Mistake numbers come from the ${insights.gamesAnalyzed} analyzed ones.`}
      />
      <InsightSection title="By game phase" takeaway={insights.gamesAnalyzed > 0 && phaseTakeaway(insights.byPhase)}>
        {insights.gamesAnalyzed > 0 ? <PhaseTable phases={insights.byPhase} /> : <NotAnalyzed />}
      </InsightSection>
      <InsightSection title="By color" takeaway={colorTakeaway(insights.byColor)}>
        <ColorTable colors={insights.byColor} />
      </InsightSection>
      <InsightSection title="By opening" takeaway={openingTakeaway(insights.byOpening)}>
        <OpeningTable openings={insights.byOpening} />
      </InsightSection>
      <InsightSection title="By time of day" takeaway={timeOfDayTakeaway(insights.byTimeOfDay)}>
        <TimeOfDayTable periods={insights.byTimeOfDay} timeZone={insights.timeZone} />
      </InsightSection>
      <InsightSection
        title="How games end"
        takeaway={resultReasonTakeaway(insights.byResultReason.losses, insights.byResultReason.wins)}
      >
        <ResultReasons reasons={insights.byResultReason} />
      </InsightSection>
    </section>
  )
}

function InsightSection({ title, takeaway, children }: { title: string; takeaway: string | false; children: ReactNode }) {
  return (
    <div className="section">
      <h2>{title}</h2>
      {takeaway && <p className="takeaway">{takeaway}</p>}
      {children}
    </div>
  )
}

function NotAnalyzed() {
  return (
    <div className="card">
      <EmptyState
        title="No analyzed games yet"
        action={
          <Link to="/" className="button button-primary">
            Analyze your games
          </Link>
        }
      >
        Where your mistakes happen shows up once Stockfish has checked some games.
      </EmptyState>
    </div>
  )
}

function PhaseTable({ phases }: { phases: PhaseInsight[] }) {
  const maxLoss = Math.max(...phases.map((phase) => phase.averageWinLossPerMove ?? 0))
  return (
    <InsightTable headings={['Phase', 'Your moves', 'Avg win% lost per move', 'Blunders', 'Mistakes']}>
      {phases.map((phase) => (
        <tr key={phase.phase}>
          <td className="capitalize">{phase.phase}</td>
          <td>{phase.moves}</td>
          <td>
            <BarCell value={phase.averageWinLossPerMove} max={maxLoss} tone="mistake" />
          </td>
          <td className={phase.blunders > 0 ? 'label-blunder' : undefined}>{phase.blunders}</td>
          <td className={phase.mistakes > 0 ? 'label-mistake' : undefined}>{phase.mistakes}</td>
        </tr>
      ))}
    </InsightTable>
  )
}

function ColorTable({ colors }: { colors: ColorInsight[] }) {
  const maxBlunders = Math.max(...colors.map((row) => row.blundersPerGame ?? 0))
  return (
    <InsightTable headings={['Color', 'Games', 'W – L – D', 'Win rate', 'Blunders per game']}>
      {colors.map((row) => (
        <tr key={row.color}>
          <td className="capitalize">{row.color}</td>
          <td>{row.games}</td>
          <td>
            <Record wins={row.wins} losses={row.losses} draws={row.draws} />
          </td>
          <td>
            <WinRateCell winRate={row.winRate} />
          </td>
          <td>
            <BarCell value={row.blundersPerGame} max={maxBlunders} tone="blunder" />
          </td>
        </tr>
      ))}
    </InsightTable>
  )
}

function OpeningTable({ openings }: { openings: OpeningInsight[] }) {
  const maxLoss = Math.max(...openings.map((row) => row.averageWinLossPerMove ?? 0))
  return (
    <InsightTable headings={['Opening', 'Games', 'W – L – D', 'Win rate', 'Avg win% lost per move']}>
      {openings.map((row) => (
        <tr key={row.opening}>
          <td className="opening-name">{row.opening}</td>
          <td>{row.games}</td>
          <td>
            <Record wins={row.wins} losses={row.losses} draws={row.draws} />
          </td>
          <td>
            <WinRateCell winRate={row.winRate} />
          </td>
          <td>
            <BarCell value={row.averageWinLossPerMove} max={maxLoss} tone="mistake" />
          </td>
        </tr>
      ))}
    </InsightTable>
  )
}

const periodHours: Record<TimeOfDayInsight['period'], string> = {
  morning: '6:00–12:00',
  afternoon: '12:00–18:00',
  evening: '18:00–24:00',
  night: '0:00–6:00',
}

function TimeOfDayTable({ periods, timeZone }: { periods: TimeOfDayInsight[]; timeZone: string }) {
  const maxBlunders = Math.max(...periods.map((row) => row.blundersPerGame ?? 0))
  return (
    <>
      <InsightTable headings={['Time of day', 'Games', 'W – L – D', 'Win rate', 'Blunders per game']}>
        {periods.map((row) => (
          <tr key={row.period}>
            <td>
              <span className="capitalize">{row.period}</span> <span className="muted">{periodHours[row.period]}</span>
            </td>
            <td>{row.games}</td>
            <td>
              <Record wins={row.wins} losses={row.losses} draws={row.draws} />
            </td>
            <td>
              <WinRateCell winRate={row.winRate} />
            </td>
            <td>
              <BarCell value={row.blundersPerGame} max={maxBlunders} tone="blunder" />
            </td>
          </tr>
        ))}
      </InsightTable>
      <p className="table-note">By when each game ended, in {timeZone.replace('_', ' ')} time.</p>
    </>
  )
}

function ResultReasons({ reasons }: { reasons: Insights['byResultReason'] }) {
  const groups = [
    { title: 'Wins', rows: reasons.wins, tone: 'win' as const },
    { title: 'Losses', rows: reasons.losses, tone: 'loss' as const },
    { title: 'Draws', rows: reasons.draws, tone: 'draw' as const },
  ].filter((group) => group.rows.length > 0)

  return (
    <div className="reason-grid">
      {groups.map((group) => {
        const max = Math.max(...group.rows.map((row) => row.games))
        return (
          <InsightTable key={group.title} headings={[group.title, 'Games']}>
            {group.rows.map((row: ReasonCount) => (
              <tr key={row.reason}>
                <td>{describeEnding(row.reason)}</td>
                <td>
                  <BarCell value={row.games} max={max} tone={group.tone} decimals={0} />
                </td>
              </tr>
            ))}
          </InsightTable>
        )
      })}
    </div>
  )
}

function InsightTable({ headings, children }: { headings: string[]; children: ReactNode }) {
  return (
    <div className="card table-card">
      <div className="table-scroll">
        <table className="insights-table">
          <thead>
            <tr>
              {headings.map((heading) => (
                <th key={heading}>{heading}</th>
              ))}
            </tr>
          </thead>
          <tbody>{children}</tbody>
        </table>
      </div>
    </div>
  )
}

function Record({ wins, losses, draws }: { wins: number; losses: number; draws: number }) {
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

function WinRateCell({ winRate }: { winRate: number | null }) {
  return (
    <span className="bar-cell">
      <span className="bar-value">{percent(winRate)}</span>
      {winRate !== null && <Bar fraction={winRate / 100} tone="win" />}
    </span>
  )
}

type Tone = 'win' | 'loss' | 'draw' | 'mistake' | 'blunder'

// A number with a small bar next to it, scaled to the largest number in the column.
function BarCell({ value, max, tone, decimals = 1 }: { value: number | null; max: number; tone: Tone; decimals?: number }) {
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
