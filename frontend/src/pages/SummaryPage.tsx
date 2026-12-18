import { Link } from 'react-router-dom'
import { useSummary, type BiggestBlunder, type MistakeAverages, type Summary } from '../api/summary.ts'
import RatingChart from '../components/RatingChart.tsx'
import { formatDate } from '../format.ts'

export default function SummaryPage() {
  const { data: summary, isPending, isError, error } = useSummary()

  if (isPending) {
    return <p>Loading summary…</p>
  }
  if (isError) {
    return <p className="error">Could not load the summary: {error.message}</p>
  }

  const { wins, losses, draws } = summary.record
  const totalGames = wins + losses + draws
  if (totalGames === 0) {
    return (
      <section>
        <h1>Summary</h1>
        <p>
          No games yet. <Link to="/">Go to Games</Link> to import your latest games.
        </p>
      </section>
    )
  }

  return (
    <section>
      <h1>Summary</h1>
      <Record summary={summary} />
      {summary.gamesAnalyzed === 0 ? (
        <p>
          Analyze your games to see the summary. <Link to="/">Go to Games</Link>
        </p>
      ) : (
        <>
          <h2>Mistakes per game</h2>
          <ComparisonTable last10={summary.last10} allGames={summary.allGames} />
        </>
      )}
      <h2>Rating</h2>
      <RatingChart points={summary.ratingHistory} goal={1500} />
      {summary.gamesAnalyzed > 0 && (
        <>
          <h2>Your biggest blunders</h2>
          <BlunderList blunders={summary.biggestBlunders} />
        </>
      )}
    </section>
  )
}

function Record({ summary }: { summary: Summary }) {
  const { wins, losses, draws } = summary.record
  return (
    <div className="summary-record">
      <div className="stat">
        <span className="stat-value">
          <span className="result-win">{wins}</span> / <span className="result-loss">{losses}</span> /{' '}
          <span className="result-draw">{draws}</span>
        </span>
        <span className="stat-label">Wins / losses / draws</span>
      </div>
      <div className="stat">
        <span className="stat-value">{summary.gamesAnalyzed}</span>
        <span className="stat-label">Games analyzed</span>
      </div>
    </div>
  )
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
    return <span className="trend-better">better</span>
  }
  if (recent > overall) {
    return <span className="trend-worse">worse</span>
  }
  return <span className="muted">same</span>
}

function BlunderList({ blunders }: { blunders: BiggestBlunder[] }) {
  if (blunders.length === 0) {
    return <p>No blunders in your analyzed games. Nice.</p>
  }
  return (
    <ol className="blunder-list">
      {blunders.map((blunder, index) => (
        <li key={index}>
          <Link to={`/games/${blunder.gameId}?ply=${blunder.ply}`}>
            <span className="blunder-date">{formatDate(blunder.playedAt)}</span>
            <span className="blunder-opponent">vs {blunder.opponentUsername}</span>
            <span className="blunder-move">
              <strong>{blunder.san}</strong>
              <span className="label-blunder">??</span> (best {blunder.bestSan}), −{Math.round(blunder.winLoss)} pts
            </span>
          </Link>
        </li>
      ))}
    </ol>
  )
}
