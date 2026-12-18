import { useState, type MouseEvent } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import {
  engineUnavailableMessage,
  hasWork,
  useAnalysisStatus,
  useAnalyzeGame,
  useQueueUnanalyzed,
  type EngineStatus,
} from '../api/analysis.ts'
import { gamesPageSize, needsAnalysis, useGames, type GameSummary, type PlayerMistakes } from '../api/games.ts'
import { useProfile } from '../api/profile.ts'
import { useStartSync, useSyncStatus, type SyncStatus } from '../api/sync.ts'
import { describeEnding, formatDate, formatRating, moveCount, plural } from '../format.ts'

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

// Before the first import: "Import latest 20 games". Once there are games: "Sync new games".
function ImportControls() {
  const { data: status } = useSyncStatus()
  const { data: firstPage } = useGames(0)
  const startSync = useStartSync()
  const running = status?.running ?? false
  const busy = running || startSync.isPending
  const hasGames = (firstPage?.totalGames ?? 0) > 0

  function buttonLabel() {
    if (busy) {
      return hasGames ? 'Syncing…' : 'Importing…'
    }
    return hasGames ? 'Sync new games' : 'Import latest 20 games'
  }

  return (
    <div className="import">
      <button type="button" onClick={() => startSync.mutate(hasGames ? 'incremental' : 'latest20')} disabled={busy}>
        {buttonLabel()}
      </button>
      {startSync.isError && !running ? (
        <span className="error">Sync failed: {startSync.error.message}</span>
      ) : (
        status && <SyncStatusLine status={status} />
      )}
    </div>
  )
}

function SyncStatusLine({ status }: { status: SyncStatus }) {
  if (status.running) {
    return <span className="busy-text">Checking Chess.com for new games…</span>
  }
  if (status.error) {
    return <span className="error">Sync failed: {status.error}</span>
  }
  if (status.finishedAt) {
    return <span className="result-text">{describeGamesAdded(status.gamesAdded ?? 0)}</span>
  }
  return null
}

function describeGamesAdded(gamesAdded: number): string {
  if (gamesAdded === 0) {
    return 'No new games'
  }
  return `${plural(gamesAdded, 'new game')} added`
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
    return <p>No games yet. Use "Import latest 20 games" above to get started.</p>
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
        {queueUnanalyzed.isPending ? 'Queuing…' : 'Analyze all'}
      </button>
      {queueUnanalyzed.isError ? (
        <span className="error">Could not queue games: {queueUnanalyzed.error.message}</span>
      ) : (
        status && <EngineStatusLine status={status} nothingToAnalyze={nothingToAnalyze} />
      )}
    </div>
  )
}

function EngineStatusLine({ status, nothingToAnalyze }: { status: EngineStatus; nothingToAnalyze: boolean }) {
  if (!status.engineAvailable) {
    return <span className="error">{engineUnavailableMessage}</span>
  }
  if (status.running.length > 0) {
    const gamesDone = status.batchSize - status.queued - status.running.length
    const progress = status.running.map((game) => `${game.pliesDone}/${game.pliesTotal}`).join(', ')
    return (
      <span className="busy-text">
        Analyzing game {gamesDone + 1} of {status.batchSize} · {progress} moves
      </span>
    )
  }
  if (status.queued > 0) {
    return <span className="busy-text">Waiting for the engine · {plural(status.queued, 'game')} queued</span>
  }
  if (status.failed > 0) {
    return <span className="error">Analysis failed for {plural(status.failed, 'game')}. Use Retry or Analyze all to try again.</span>
  }
  if (nothingToAnalyze) {
    return <span className="result-text">All games analyzed</span>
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
      {game.analysisStatus === 'failed' && <RetryButton gameId={game.id} />}
      {game.playerMistakes && <span className="mistake-counts">{describeMistakes(game.playerMistakes)}</span>}
    </>
  )
}

// Queues a failed game again. Inside a clickable row, so the click must not open the game.
function RetryButton({ gameId }: { gameId: number }) {
  const analyzeGame = useAnalyzeGame(gameId)

  function handleClick(event: MouseEvent<HTMLButtonElement>) {
    event.stopPropagation()
    analyzeGame.mutate()
  }

  return (
    <>
      <button type="button" className="small-button" onClick={handleClick} disabled={analyzeGame.isPending}>
        {analyzeGame.isPending ? 'Retrying…' : 'Retry'}
      </button>
      {analyzeGame.isError && <span className="error small-error">{analyzeGame.error.message}</span>}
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
