import { useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { engineUnavailableMessage, hasWork, useAnalysisStatus, useQueueUnanalyzed, type EngineStatus } from '../api/analysis.ts'
import { gamesPageSize, needsAnalysis, useGames, type GameSummary, type PlayerMistakes } from '../api/games.ts'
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
  // Only this page's games are known here. With more pages, assume there may be something to analyze.
  const nothingToAnalyze = pageCount === 1 && !data.games.some((game) => needsAnalysis(game.analysisStatus))
  return (
    <>
      <AnalysisControls nothingToAnalyze={nothingToAnalyze} />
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

function AnalysisControls({ nothingToAnalyze }: { nothingToAnalyze: boolean }) {
  const { data: status } = useAnalysisStatus()
  const queueUnanalyzed = useQueueUnanalyzed()
  const engineAvailable = status?.engineAvailable ?? false
  const disabled = !engineAvailable || nothingToAnalyze || hasWork(status) || queueUnanalyzed.isPending

  return (
    <div className="import">
      <button type="button" onClick={() => queueUnanalyzed.mutate()} disabled={disabled}>
        Analyze all
      </button>
      {queueUnanalyzed.isError ? (
        <span className="error">{queueUnanalyzed.error.message}</span>
      ) : (
        status && <EngineStatusLine status={status} />
      )}
    </div>
  )
}

function EngineStatusLine({ status }: { status: EngineStatus }) {
  if (!status.engineAvailable) {
    return <span className="error">{engineUnavailableMessage}</span>
  }
  if (status.running.length > 0) {
    const gamesDone = status.batchSize - status.queued - status.running.length
    const progress = status.running.map((game) => `${game.pliesDone}/${game.pliesTotal}`).join(', ')
    return (
      <span>
        Analyzing game {gamesDone + 1} of {status.batchSize} · {progress} moves
      </span>
    )
  }
  if (status.queued > 0) {
    return <span>Waiting for the engine · {status.queued} games queued</span>
  }
  if (status.failed > 0) {
    return <span className="error">Analysis failed for {status.failed} games. Analyze all tries them again.</span>
  }
  return null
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
          <th>Analysis</th>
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
            <td className="analysis-cell">
              <AnalysisCell game={game} />
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}

const statusNames: Record<GameSummary['analysisStatus'], string> = {
  not_analyzed: 'not analyzed',
  queued: 'queued',
  analyzing: 'analyzing',
  analyzed: 'analyzed',
  failed: 'failed',
}

// A status chip, and for analyzed games the player's mistakes: "2 ?? · 1 ? · 3 ?!".
function AnalysisCell({ game }: { game: GameSummary }) {
  return (
    <>
      <span className={`chip chip-${game.analysisStatus}`}>{statusNames[game.analysisStatus]}</span>
      {game.playerMistakes && <span className="mistake-counts">{describeMistakes(game.playerMistakes)}</span>}
    </>
  )
}

function describeMistakes(counts: PlayerMistakes): string {
  const parts: string[] = []
  if (counts.blunders > 0) parts.push(`${counts.blunders} ??`)
  if (counts.mistakes > 0) parts.push(`${counts.mistakes} ?`)
  if (counts.inaccuracies > 0) parts.push(`${counts.inaccuracies} ?!`)
  return parts.length > 0 ? parts.join(' · ') : 'no mistakes'
}
