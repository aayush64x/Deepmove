import { useState, type MouseEvent } from 'react'
import { Link, Navigate, useNavigate, useSearchParams } from 'react-router-dom'
import {
  engineUnavailableMessage,
  hasWork,
  useAnalysisStatus,
  useAnalyzeGame,
  useCancelAnalysis,
  useQueueUnanalyzed,
  type EngineStatus,
} from '../api/analysis.ts'
import { CancelAnalysisButton, CancelResult } from '../components/CancelAnalysis.tsx'
import {
  gamesPageSize,
  hasGameFilters,
  needsAnalysis,
  useGames,
  type GameFilters,
  type GameSummary,
  type PlayerMistakes,
} from '../api/games.ts'
import { readMoves } from '../api/openings.ts'
import { useProfile } from '../api/profile.ts'
import { useStartSync, useSyncStatus, type SyncStatus } from '../api/sync.ts'
import { Button, EmptyState, ErrorBox, Loading, Notice, PageHeader, Spinner } from '../components/ui.tsx'
import { describeEnding, formatDate, formatLine, formatRating, formatShortDate, moveCount, plural } from '../format.ts'

export default function GamesPage() {
  const { data: profile, isPending, isError, error } = useProfile()
  const [searchParams] = useSearchParams()
  const filters = readFilters(searchParams)

  if (isPending) {
    return <Loading label="Loading your profile…" />
  }
  if (isError) {
    return <ErrorBox title="Could not load your profile" message={error.message} />
  }
  if (!profile.chesscomUsername) {
    return <Navigate to="/setup" replace />
  }

  return (
    <section>
      <PageHeader
        title="Games"
        subtitle={
          <>
            Your {describeTimeClasses(profile.timeClasses)}games as <strong>{profile.chesscomUsername}</strong> ·{' '}
            <Link to="/setup">Account and settings</Link>
          </>
        }
      />
      {hasGameFilters(filters) && (
        <p className="filter-line">
          {describeFilters(filters)} · <Link to="/">Clear filter</Link>
        </p>
      )}
      {/* A new filter starts again on the first page. */}
      <GamesList key={searchParams.toString()} filters={filters} />
    </section>
  )
}

// Filters come from links on the Openings and Insights pages: /?color=white&moves=e4,e5 or /?openingFamily=…
function readFilters(searchParams: URLSearchParams): GameFilters {
  const color = searchParams.get('color')
  return {
    color: color === 'white' || color === 'black' ? color : null,
    moves: readMoves(searchParams.get('moves')),
    openingFamily: searchParams.get('openingFamily') || null,
  }
}

// "Showing games after 1. e4 e5 as White", "Showing Caro Kann Defense games".
function describeFilters({ color, moves, openingFamily }: GameFilters): string {
  let text = openingFamily ? `Showing ${openingFamily} games` : 'Showing games'
  if (moves.length > 0) {
    text += ` after ${formatLine(moves)}`
  }
  if (color) {
    text += ` as ${color === 'white' ? 'White' : 'Black'}`
  }
  return text
}

function GamesList({ filters }: { filters: GameFilters }) {
  const [page, setPage] = useState(0)
  const { data, isPending, isError, error } = useGames(page, filters)
  const filtered = hasGameFilters(filters)

  if (isPending) {
    return <Loading label="Loading games…" />
  }
  if (isError) {
    return <ErrorBox title="Could not load your games" message={error.message} />
  }
  if (data.totalGames === 0 && filtered) {
    return (
      <div className="card">
        <EmptyState
          title="No games match this filter"
          action={
            <Link to="/" className="button button-secondary">
              Show all games
            </Link>
          }
        />
      </div>
    )
  }
  if (data.totalGames === 0) {
    return (
      <div className="card">
        <EmptyState title="No games yet" action={<ImportControls hasGames={false} />}>
          Import your latest 20 games from Chess.com. Each one is analyzed by Stockfish right after it arrives.
        </EmptyState>
      </div>
    )
  }

  const pageCount = Math.ceil(data.totalGames / gamesPageSize)
  // Only this page's games are known here. With more pages, or a filter that hides games, assume there
  // may be something to analyze.
  const nothingToAnalyze = !filtered && pageCount === 1 && !data.games.some((game) => needsAnalysis(game.analysisStatus))
  return (
    <>
      <div className="card action-panel">
        <div className="action-row">
          <span className="action-row-title">Chess.com</span>
          <ImportControls hasGames />
        </div>
        <div className="action-row">
          <span className="action-row-title">Analysis</span>
          <AnalysisControls nothingToAnalyze={nothingToAnalyze} />
        </div>
      </div>
      <div className="card table-card">
        <GamesTable games={data.games} />
        {pageCount > 1 && (
          <div className="paging">
            <span>
              Page {page + 1} of {pageCount} · {plural(data.totalGames, 'game')}
            </span>
            <span className="page-actions">
              <Button size="small" onClick={() => setPage(page - 1)} disabled={page === 0}>
                Previous
              </Button>
              <Button size="small" onClick={() => setPage(page + 1)} disabled={page + 1 >= pageCount}>
                Next
              </Button>
            </span>
          </div>
        )}
      </div>
    </>
  )
}

// Before the first import: "Import latest 20 games". Once there are games: "Sync new games".
function ImportControls({ hasGames }: { hasGames: boolean }) {
  const { data: status } = useSyncStatus()
  const startSync = useStartSync()
  const running = status?.running ?? false
  const busy = running || startSync.isPending

  function buttonLabel() {
    if (busy) {
      return hasGames ? 'Syncing…' : 'Importing…'
    }
    return hasGames ? 'Sync new games' : 'Import latest 20 games'
  }

  return (
    <>
      <Button variant="primary" busy={busy} onClick={() => startSync.mutate(hasGames ? 'incremental' : 'latest20')}>
        {buttonLabel()}
      </Button>
      {startSync.isError && !running ? (
        <Notice tone="error">Sync failed: {startSync.error.message}</Notice>
      ) : (
        <SyncStatusLine status={status} hasGames={hasGames} />
      )}
    </>
  )
}

function SyncStatusLine({ status, hasGames }: { status: SyncStatus | undefined; hasGames: boolean }) {
  if (status?.running) {
    return <Notice tone="busy">Checking Chess.com for new games…</Notice>
  }
  if (status?.error) {
    return <Notice tone="error">Sync failed: {status.error}</Notice>
  }
  if (status?.finishedAt) {
    const added = status.gamesAdded ?? 0
    return (
      <Notice tone={added > 0 ? 'success' : 'neutral'}>
        {added > 0 ? `${plural(added, 'new game')} added` : 'You are up to date. No new games.'}
      </Notice>
    )
  }
  if (hasGames) {
    return <Notice tone="neutral">Fetch games played since the last sync.</Notice>
  }
  return null
}

function AnalysisControls({ nothingToAnalyze }: { nothingToAnalyze: boolean }) {
  const { data: status } = useAnalysisStatus()
  const queueUnanalyzed = useQueueUnanalyzed()
  const cancelAnalysis = useCancelAnalysis()
  const engineAvailable = status?.engineAvailable ?? false
  const working = hasWork(status)

  return (
    <>
      <div className="button-row">
        <Button
          busy={queueUnanalyzed.isPending || working}
          onClick={() => {
            cancelAnalysis.reset()
            queueUnanalyzed.mutate()
          }}
          disabled={!engineAvailable || nothingToAnalyze}
        >
          {working ? 'Analyzing…' : 'Analyze all games'}
        </Button>
        {working && <CancelAnalysisButton mutation={cancelAnalysis} />}
      </div>
      {queueUnanalyzed.isError ? (
        <Notice tone="error">Could not queue games: {queueUnanalyzed.error.message}</Notice>
      ) : (
        status && <EngineStatusLine status={status} nothingToAnalyze={nothingToAnalyze} />
      )}
      <CancelResult mutation={cancelAnalysis} />
    </>
  )
}

function EngineStatusLine({ status, nothingToAnalyze }: { status: EngineStatus; nothingToAnalyze: boolean }) {
  if (!status.engineAvailable) {
    return <Notice tone="error">{engineUnavailableMessage}</Notice>
  }
  if (status.running.length > 0) {
    const gamesDone = status.batchSize - status.queued - status.running.length
    const progress = status.running.map((game) => `${game.pliesDone}/${game.pliesTotal}`).join(', ')
    return (
      <Notice tone="busy">
        Game {gamesDone + 1} of {status.batchSize} · {progress} moves
      </Notice>
    )
  }
  if (status.queued > 0) {
    return <Notice tone="busy">Waiting for the engine · {plural(status.queued, 'game')} queued</Notice>
  }
  if (status.failed > 0) {
    return (
      <Notice tone="error">
        Analysis failed for {plural(status.failed, 'game')}. Retry them below, or analyze all again.
      </Notice>
    )
  }
  if (nothingToAnalyze) {
    return <Notice tone="success">Every game is analyzed.</Notice>
  }
  return <Notice tone="neutral">Run Stockfish on every game that has no analysis yet.</Notice>
}

function GamesTable({ games }: { games: GameSummary[] }) {
  const navigate = useNavigate()

  return (
    <div className="table-scroll">
      <table className="games-table">
        <thead>
          <tr>
            <th>Date</th>
            <th>Opponent</th>
            <th>Result</th>
            <th className="hide-narrow">Opening</th>
            <th className="hide-narrow">Moves</th>
            <th>Your mistakes</th>
          </tr>
        </thead>
        <tbody>
          {games.map((game) => (
            <tr key={game.id} onClick={() => navigate(`/games/${game.id}`)}>
              <td>
                {/* A real link too, so the row works with the keyboard and middle-click. */}
                <Link to={`/games/${game.id}`} className="date-link" title={formatDate(game.playedAt)}>
                  {formatShortDate(game.playedAt)}
                </Link>
              </td>
              <td>
                <span className="opponent">
                  <span
                    className={`piece-color piece-color-${game.playerColor}`}
                    title={`You played ${game.playerColor}`}
                    aria-label={`You played ${game.playerColor}`}
                  />
                  <span className="opponent-name">{game.opponentUsername}</span>
                  <span className="opponent-rating">{formatRating(game.opponentRating)}</span>
                </span>
              </td>
              <td>
                <span className="result">
                  <span className={`pill pill-${game.result}`}>{resultNames[game.result]}</span>
                  <span className="result-ending">{describeEnding(game.resultReason)}</span>
                </span>
              </td>
              <td className="hide-narrow">
                <div className="opening" title={game.openingName ?? undefined}>
                  {game.openingName ?? game.eco ?? '—'}
                </div>
              </td>
              <td className="hide-narrow number">{moveCount(game.plyCount)}</td>
              <td>
                <AnalysisCell game={game} />
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

const resultNames: Record<GameSummary['result'], string> = {
  win: 'Win',
  loss: 'Loss',
  draw: 'Draw',
}

const statusNames: Record<GameSummary['analysisStatus'], string> = {
  not_analyzed: 'Not analyzed',
  queued: 'Queued',
  analyzing: 'Analyzing',
  analyzed: 'Analyzed',
  failed: 'Failed',
}

// For analyzed games the player's mistakes ("2 ?? 1 ? 3 ?!"); otherwise the analysis status.
function AnalysisCell({ game }: { game: GameSummary }) {
  if (game.playerMistakes) {
    return (
      <span className="analysis-cell">
        <MistakeCounts counts={game.playerMistakes} />
      </span>
    )
  }
  const busy = game.analysisStatus === 'queued' || game.analysisStatus === 'analyzing'
  return (
    <span className="analysis-cell">
      <span className={`pill pill-${game.analysisStatus}`}>
        {busy && <Spinner />}
        {statusNames[game.analysisStatus]}
      </span>
      {game.analysisStatus === 'failed' && <RetryButton gameId={game.id} />}
    </span>
  )
}

function MistakeCounts({ counts }: { counts: PlayerMistakes }) {
  if (counts.blunders + counts.mistakes + counts.inaccuracies === 0) {
    return <span className="pill pill-analyzed">Clean game</span>
  }
  return (
    <span className="mistake-counts" title={describeMistakes(counts)}>
      {counts.blunders > 0 && <span className="label-blunder">{counts.blunders} ??</span>}
      {counts.mistakes > 0 && <span className="label-mistake">{counts.mistakes} ?</span>}
      {counts.inaccuracies > 0 && <span className="label-inaccuracy">{counts.inaccuracies} ?!</span>}
    </span>
  )
}

// "1 blunder, 0 mistakes, 3 inaccuracies", for the tooltip.
function describeMistakes(counts: PlayerMistakes): string {
  return [
    plural(counts.blunders, 'blunder'),
    plural(counts.mistakes, 'mistake'),
    plural(counts.inaccuracies, 'inaccuracy', 'inaccuracies'),
  ].join(', ')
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
      <Button size="small" busy={analyzeGame.isPending} onClick={handleClick}>
        Retry
      </Button>
      {analyzeGame.isError && <span className="row-error">{analyzeGame.error.message}</span>}
    </>
  )
}

// ["blitz", "rapid"] gives "blitz and rapid " (with a space before "games"); all four give "".
function describeTimeClasses(timeClasses: string[]): string {
  if (timeClasses.length === 4) {
    return ''
  }
  if (timeClasses.length === 1) {
    return `${timeClasses[0]} `
  }
  return `${timeClasses.slice(0, -1).join(', ')} and ${timeClasses.at(-1)} `
}
