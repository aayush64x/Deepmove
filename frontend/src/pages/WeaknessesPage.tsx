import { Link } from 'react-router-dom'
import {
  useScanWeaknesses,
  useWeaknesses,
  type MotifExample,
  type MotifSummary,
  type MotifTrend,
  type Weaknesses,
} from '../api/weaknesses.ts'
import { Button, EmptyState, ErrorBox, Loading, Notice, PageHeader } from '../components/ui.tsx'
import { labelMarkers } from '../evaluation.ts'
import { formatShortDate, plural } from '../format.ts'
import { motifs } from '../motifs.ts'

// Which tactical patterns keep showing up in the player's mistakes. See docs/contracts/weaknesses.md.
export default function WeaknessesPage() {
  const { data: weaknesses, isPending, isError, error } = useWeaknesses()

  if (isPending) {
    return <Loading label="Loading your weaknesses…" />
  }
  if (isError) {
    return <ErrorBox title="Could not load weaknesses" message={error.message} />
  }

  if (weaknesses.gamesAnalyzed === 0) {
    return (
      <section>
        <PageHeader title="Weaknesses" />
        <div className="card">
          <EmptyState
            title="No analyzed games yet"
            action={
              <Link to="/" className="button button-primary">
                Analyze your games
              </Link>
            }
          >
            Once Stockfish has checked some of your games, the kinds of mistakes you keep making show up here.
          </EmptyState>
        </div>
      </section>
    )
  }

  if (weaknesses.gamesScanned === 0) {
    return (
      <section>
        <PageHeader title="Weaknesses" />
        <div className="card">
          <EmptyState title="Your games have not been checked for patterns yet" action={<ScanButton />}>
            {plural(weaknesses.gamesAnalyzed, 'analyzed game')} can be checked. It only takes a moment.
          </EmptyState>
        </div>
      </section>
    )
  }

  const recurring = weaknesses.motifs.filter((motif) => motif.status === 'recurring')
  const tooEarly = weaknesses.motifs.filter((motif) => motif.status === 'too_early')
  const notSeen = weaknesses.motifs.filter((motif) => motif.status === 'not_seen')

  return (
    <section>
      <PageHeader
        title="Weaknesses"
        subtitle={`Tactical patterns in your mistakes and blunders, from ${plural(weaknesses.gamesScanned, 'analyzed game')}.`}
      />
      {weaknesses.gamesScanned < weaknesses.gamesAnalyzed && <ScanNote weaknesses={weaknesses} />}
      <p className="takeaway">{takeaway(recurring, tooEarly, weaknesses.gamesScanned)}</p>

      <div className="section">
        <h2>Recurring</h2>
        {recurring.length === 0 ? (
          <div className="card">
            <EmptyState title="Nothing recurring yet">
              A pattern counts once it has come up at least 3 times in 2 different games.
            </EmptyState>
          </div>
        ) : (
          <ul className="weakness-grid">
            {recurring.map((motif) => (
              <li key={motif.motif}>
                <WeaknessCard motif={motif} recentGames={weaknesses.recentGames} gamesScanned={weaknesses.gamesScanned} />
              </li>
            ))}
          </ul>
        )}
      </div>

      {tooEarly.length > 0 && (
        <div className="section">
          <h2>Too early to tell</h2>
          <p className="takeaway">Seen, but not yet at least 3 times in 2 different games.</p>
          <ul className="card too-early-list">
            {tooEarly.map((motif) => (
              <li key={motif.motif}>
                <span className="too-early-name">{motifs[motif.motif].name}</span>
                <span className="muted">{motifs[motif.motif].about}</span>
                <span className="too-early-count">
                  {timesInGames(motif)}
                  {motif.lastSeen && <> · last {formatShortDate(motif.lastSeen)}</>}
                </span>
              </li>
            ))}
          </ul>
        </div>
      )}

      {notSeen.length > 0 && (
        <p className="table-note">Not seen in your games: {notSeen.map((motif) => motifs[motif.motif].name).join(', ')}.</p>
      )}
    </section>
  )
}

function WeaknessCard({ motif, recentGames, gamesScanned }: { motif: MotifSummary; recentGames: number; gamesScanned: number }) {
  const text = motifs[motif.motif]
  return (
    <div className="card weakness-card">
      <div className="weakness-card-head">
        <h3>{text.name}</h3>
        {motif.confidence && <ConfidenceBadge confidence={motif.confidence} />}
      </div>
      <p className="muted">{text.about}</p>
      <dl className="analysis-facts">
        <dt>Seen</dt>
        <dd>{timesInGames(motif)}</dd>
        <dt>Rate</dt>
        <dd>
          {rateText(motif, recentGames, gamesScanned)} <TrendHint trend={motif.trend} />
        </dd>
        {motif.averageWinLoss !== null && (
          <>
            <dt>Cost</dt>
            <dd>{motif.averageWinLoss.toFixed(1)} win% points lost on average</dd>
          </>
        )}
        {motif.firstSeen && motif.lastSeen && (
          <>
            <dt>When</dt>
            <dd>
              First {formatShortDate(motif.firstSeen)} · last {formatShortDate(motif.lastSeen)}
            </dd>
          </>
        )}
      </dl>
      {motif.examples.length > 0 && (
        <ul className="motif-examples">
          {motif.examples.map((example) => (
            <li key={`${example.gameId}-${example.ply}`}>
              <ExampleLink example={example} />
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

function ExampleLink({ example }: { example: MotifExample }) {
  const dots = example.color === 'white' ? '.' : '...'
  return (
    <Link to={`/games/${example.gameId}?ply=${example.ply}`}>
      <span className="motif-example-move">
        {example.moveNumber}
        {dots} {example.san}
        <span className={`label-${example.label}`}>{labelMarkers[example.label]}</span>
      </span>
      <span className="motif-example-detail">
        {example.detail}
        {example.confidence === 'possible' && <span className="motif-possible">possible</span>}
      </span>
      <span className="muted motif-example-game">
        vs {example.opponentUsername} · {formatShortDate(example.playedAt)}
      </span>
    </Link>
  )
}

function ConfidenceBadge({ confidence }: { confidence: 'confirmed' | 'possible' }) {
  return <span className={`pill pill-${confidence}`}>{confidence === 'confirmed' ? 'Confirmed' : 'Possible'}</span>
}

const trendText: Record<MotifTrend, { className: string; text: string }> = {
  improving: { className: 'trend-better', text: '↓ Improving' },
  worsening: { className: 'trend-worse', text: '↑ Worsening' },
  steady: { className: 'trend-same', text: '→ Steady' },
  new: { className: 'trend-new', text: 'New' },
}

function TrendHint({ trend }: { trend: MotifTrend | null }) {
  if (!trend) {
    return <span className="trend trend-same">Not enough history</span>
  }
  const { className, text } = trendText[trend]
  return <span className={`trend ${className}`}>{text}</span>
}

function ScanNote({ weaknesses }: { weaknesses: Weaknesses }) {
  const unscanned = weaknesses.gamesAnalyzed - weaknesses.gamesScanned
  return (
    <div className="card card-padded scan-note">
      <p>
        {plural(unscanned, 'analyzed game')} {unscanned === 1 ? 'has' : 'have'} not been checked for patterns
        yet, so {unscanned === 1 ? 'it is' : 'they are'} not counted below.
      </p>
      <ScanButton />
    </div>
  )
}

function ScanButton() {
  const scan = useScanWeaknesses()
  return (
    <>
      <Button variant="primary" busy={scan.isPending} onClick={() => scan.mutate()}>
        Scan games
      </Button>
      {scan.isError && <Notice tone="error">{scan.error.message}</Notice>}
    </>
  )
}

function timesInGames(motif: MotifSummary): string {
  return `${plural(motif.occurrences, 'time')} in ${plural(motif.games, 'game')}`
}

// "0.2 per game in your last 10 games, 0.35 overall". Just one rate when all games are recent.
function rateText(motif: MotifSummary, recentGames: number, gamesScanned: number): string {
  if (recentGames >= gamesScanned) {
    return `${motif.ratePerGame} per game`
  }
  return `${motif.recentRatePerGame} per game in your last ${recentGames} games, ${motif.ratePerGame} overall`
}

function takeaway(recurring: MotifSummary[], tooEarly: MotifSummary[], gamesScanned: number): string {
  const top = recurring[0]
  if (top) {
    const name = motifs[top.motif].name
    return `Your most common recurring weakness: ${name.charAt(0).toLowerCase()}${name.slice(1)} (${timesInGames(top)}).`
  }
  if (tooEarly.length > 0) {
    return 'No pattern repeats often enough yet to call it a weakness.'
  }
  return `None of your mistakes in ${plural(gamesScanned, 'game')} matched these patterns.`
}
