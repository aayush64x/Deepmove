import { useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { gamesPageSize, useGames, type GameSummary } from '../api/games.ts'
import { useProfile } from '../api/profile.ts'
import { useStartSync, useSyncStatus, type SyncStatus } from '../api/sync.ts'
import { describeEnding, formatDate, formatRating, moveCount } from '../format.ts'

export default function GamesPage() {
  const { data: profile, isPending, isError } = useProfile()

  if (isPending) {
    return <p>Loading…</p>
  }
  if (isError) {
    return <p className="error">Could not load your profile. Is the backend running?</p>
  }
  if (!profile.chesscomUsername) {
    return <Navigate to="/setup" replace />
  }

  return (
    <section>
      <h1>Games</h1>
      <p>
        Connected as <strong>{profile.chesscomUsername}</strong> · <Link to="/setup">Change</Link>
      </p>
      <ImportControls />
      <GamesList />
    </section>
  )
}

function ImportControls() {
  const { data: status } = useSyncStatus()
  const startSync = useStartSync()
  const running = status?.running ?? false

  return (
    <div className="import">
      <button type="button" onClick={() => startSync.mutate()} disabled={running || startSync.isPending}>
        Import latest 20 games
      </button>
      {startSync.isError && !running ? (
        <span className="error">{startSync.error.message}</span>
      ) : (
        status && <SyncStatusLine status={status} />
      )}
    </div>
  )
}

function SyncStatusLine({ status }: { status: SyncStatus }) {
  if (status.running) {
    return <span>Importing…</span>
  }
  if (status.error) {
    return <span className="error">{status.error}</span>
  }
  if (status.finishedAt) {
    return (
      <span>
        Added {status.gamesAdded} games, skipped {status.gamesSkipped}
      </span>
    )
  }
  return null
}

function GamesList() {
  const [page, setPage] = useState(0)
  const { data, isPending, isError, error } = useGames(page)

  if (isPending) {
    return <p>Loading games…</p>
  }
  if (isError) {
    return <p className="error">Could not load games: {error.message}</p>
  }
  if (data.totalGames === 0) {
    return <p>No games yet. Import your latest 20.</p>
  }

  const pageCount = Math.ceil(data.totalGames / gamesPageSize)
  return (
    <>
      <GamesTable games={data.games} />
      {pageCount > 1 && (
        <div className="paging">
          <button type="button" onClick={() => setPage(page - 1)} disabled={page === 0}>
            Previous
          </button>
          <span>
            Page {page + 1} of {pageCount}
          </span>
          <button type="button" onClick={() => setPage(page + 1)} disabled={page + 1 >= pageCount}>
            Next
          </button>
        </div>
      )}
    </>
  )
}

function GamesTable({ games }: { games: GameSummary[] }) {
  const navigate = useNavigate()

  return (
    <table className="games-table">
      <thead>
        <tr>
          <th>Date</th>
          <th>Opponent</th>
          <th>Color</th>
          <th>Result</th>
          <th>Ended by</th>
          <th>Opening</th>
          <th>Moves</th>
        </tr>
      </thead>
      <tbody>
        {games.map((game) => (
          <tr key={game.id} onClick={() => navigate(`/games/${game.id}`)}>
            <td>
              {/* A real link too, so the row works with the keyboard and middle-click. */}
              <Link to={`/games/${game.id}`}>{formatDate(game.playedAt)}</Link>
            </td>
            <td>
              {game.opponentUsername} ({formatRating(game.opponentRating)})
            </td>
            <td>{game.playerColor}</td>
            <td className={`result-${game.result}`}>{game.result}</td>
            <td>{describeEnding(game.resultReason)}</td>
            <td>{game.openingName ?? game.eco ?? '—'}</td>
            <td>{moveCount(game.plyCount)}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}
