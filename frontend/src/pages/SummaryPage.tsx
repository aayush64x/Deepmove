import { Link } from 'react-router-dom'
import { useProfile } from '../api/profile.ts'
import { useSummary, type BiggestBlunder, type MistakeAverages, type Summary } from '../api/summary.ts'
import Progress from '../components/Progress.tsx'
import RatingChart from '../components/RatingChart.tsx'
import { EmptyState, ErrorBox, Loading, PageHeader } from '../components/ui.tsx'
import { formatDate } from '../format.ts'

export default function SummaryPage() {
  const { data: summary, isPending, isError, error } = useSummary()
  const ratingGoal = useProfile().data?.ratingGoal ?? null

  if (isPending) {
    return <Loading label="Loading summary…" />
  }
  if (isError) {
    return <ErrorBox title="Could not load the summary" message={error.message} />
  }

  const { wins, losses, draws } = summary.record
  const totalGames = wins + losses + draws
  if (totalGames === 0) {
    return (
      <section>
        <PageHeader title="Summary" />
        <div className="card">
          <EmptyState
            title="Nothing to summarize yet"
            action={
              <Link to="/" className="button button-primary">
                Import your games
              </Link>
            }
          >
            Your record, rating and most common mistakes show up here once you have imported some games.
          </EmptyState>
        </div>
      </section>
    )
  }

  return (
    <section>
      <PageHeader title="Summary" subtitle={`Across your ${totalGames} imported games.`} />
      <StatCards summary={summary} totalGames={totalGames} ratingGoal={ratingGoal} />
      {summary.gamesAnalyzed === 0 ? (
        <div className="card section">
          <EmptyState
            title="No analyzed games yet"
            action={
              <Link to="/" className="button button-primary">
                Analyze your games
              </Link>
            }
          >
            Mistake trends and your biggest blunders appear once Stockfish has checked some games.
          </EmptyState>
        </div>
      ) : (
        <div className="section">
          <h2>Mistakes per game</h2>
          <ComparisonTable last10={summary.last10} allGames={summary.allGames} />
        </div>
      )}
      <div className="section">
        <h2>Progress per 10 games</h2>
        <Progress blocks={summary.progress} />
      </div>
      <div className="section">
        <h2>{ratingTitle(summary.ratingHistory.at(-1)?.timeClass)}</h2>
        <div className="card rating-card">
          <RatingChart points={summary.ratingHistory} goal={ratingGoal} />
        </div>
      </div>
      {summary.gamesAnalyzed > 0 && (
        <div className="section">
          <h2>Your biggest blunders</h2>
          <BlunderList blunders={summary.biggestBlunders} />
        </div>
      )}
    </section>
  )
}

// "Rapid rating": the chart shows one time class (see RatingPoint).
function ratingTitle(timeClass: string | null | undefined): string {
  if (!timeClass) {
    return 'Rating'
  }
  return `${timeClass.charAt(0).toUpperCase()}${timeClass.slice(1)} rating`
}

type StatCardsProps = { summary: Summary; totalGames: number; ratingGoal: number | null }

function StatCards({ summary, totalGames, ratingGoal }: StatCardsProps) {
  const { wins, losses, draws } = summary.record
  const winRate = Math.round((wins / totalGames) * 100)
  const latestRating = summary.ratingHistory.at(-1)?.rating

  return (
    <div className="stat-grid">
      <div className="card stat">
        <span className="stat-label">Record</span>
        <span className="stat-value">
          <span className="result-win">{wins}</span>
          <span className="muted"> – </span>
          <span className="result-loss">{losses}</span>
          <span className="muted"> – </span>
          <span className="result-draw">{draws}</span>
        </span>
        <span className="stat-detail">Wins – losses – draws</span>
      </div>
      <div className="card stat">
        <span className="stat-label">Win rate</span>
        <span className="stat-value">{winRate}%</span>
        <span className="stat-detail">of {totalGames} games</span>
      </div>
      <div className="card stat">
        <span className="stat-label">Rating</span>
        <span className="stat-value">{latestRating ?? '—'}</span>
        <span className="stat-detail">{describeGoal(latestRating, ratingGoal)}</span>
      </div>
      <div className="card stat">
        <span className="stat-label">Analyzed</span>
        <span className="stat-value">{summary.gamesAnalyzed}</span>
        <span className="stat-detail">of {totalGames} games</span>
      </div>
    </div>
  )
}

function describeGoal(rating: number | undefined, ratingGoal: number | null): string {
  if (rating === undefined) {
    return 'No rating yet'
  }
  if (ratingGoal === null) {
    return 'Set a goal on the account page'
  }
  if (rating >= ratingGoal) {
    return `Goal of ${ratingGoal} reached`
  }
  return `${ratingGoal - rating} points to ${ratingGoal}`
}

// Each row compares the last 10 games with all games. For every metric, lower is better.
const metrics: { name: string; field: keyof Omit<MistakeAverages, 'games'> }[] = [
  { name: 'Average win% lost per move', field: 'averageWinLossPerMove' },
  { name: 'Blunders per game', field: 'blundersPerGame' },
  { name: 'Mistakes per game', field: 'mistakesPerGame' },
  { name: 'Inaccuracies per game', field: 'inaccuraciesPerGame' },
]

function ComparisonTable({ last10, allGames }: { last10: MistakeAverages; allGames: MistakeAverages }) {
  return (
    <div className="card table-card">
      <div className="table-scroll">
        <table className="summary-table">
          <thead>
            <tr>
              <th>Metric</th>
              <th>Last {last10.games}</th>
              <th>All {allGames.games} games</th>
              <th>Trend</th>
            </tr>
          </thead>
          <tbody>
            {metrics.map((metric) => (
              <tr key={metric.field}>
                <td>{metric.name}</td>
                <td>{formatAverage(last10[metric.field])}</td>
                <td>{formatAverage(allGames[metric.field])}</td>
                <td>
                  <TrendHint recent={last10[metric.field]} overall={allGames[metric.field]} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}

function formatAverage(value: number | null): string {
  return value === null ? '—' : value.toFixed(1)
}

function TrendHint({ recent, overall }: { recent: number | null; overall: number | null }) {
  if (recent === null || overall === null) {
    return null
  }
  if (recent < overall) {
    return <span className="trend trend-better">↓ Better</span>
  }
  if (recent > overall) {
    return <span className="trend trend-worse">↑ Worse</span>
  }
  return <span className="trend trend-same">Same</span>
}

function BlunderList({ blunders }: { blunders: BiggestBlunder[] }) {
  if (blunders.length === 0) {
    return (
      <div className="card">
        <EmptyState title="No blunders">None of your analyzed games has a blunder. Keep it up.</EmptyState>
      </div>
    )
  }
  return (
    <ol className="card blunder-list">
      {blunders.map((blunder) => (
        <li key={`${blunder.gameId}-${blunder.ply}`}>
          <Link to={`/games/${blunder.gameId}?ply=${blunder.ply}`}>
            <span className="blunder-date">{formatDate(blunder.playedAt)}</span>
            <span className="blunder-opponent">vs {blunder.opponentUsername}</span>
            <span className="blunder-move">
              <strong>{blunder.san}</strong>
              <span className="label-blunder">??</span> <span className="muted">best was {blunder.bestSan}</span>
            </span>
            <span className="blunder-loss">−{Math.round(blunder.winLoss)}% win chance</span>
          </Link>
        </li>
      ))}
    </ol>
  )
}
