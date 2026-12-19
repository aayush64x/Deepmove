import { useInsights, type PhaseInsight } from '../api/insights.ts'
import { useSummary } from '../api/summary.ts'
import { useWeaknesses } from '../api/weaknesses.ts'
import { Loading, PageHeader } from '../components/ui.tsx'
import { plural } from '../format.ts'
import { motifs } from '../motifs.ts'

// Puzzles by theme: links to Lichess themed training (no local puzzle database for now, see
// docs/PRD.md section 13). The themes for the player's recurring weaknesses come first, then the game
// phase where they blunder most, then the core skills for their rating, then the other themes.

type Theme = {
  // Lichess's own theme key: https://lichess.org/training/{key}
  key: string
  title: string
  about: string
}

const themes: Theme[] = [
  { key: 'hangingPiece', title: 'Hanging piece', about: 'Take a piece that nobody defends.' },
  { key: 'fork', title: 'Fork', about: 'One piece attacks two at once.' },
  { key: 'mateIn1', title: 'Mate in 1', about: 'Find the checkmate in one move.' },
  { key: 'mateIn2', title: 'Mate in 2', about: 'Checkmate in two moves, with the opponent’s best defence.' },
  { key: 'pin', title: 'Pin', about: 'A piece cannot move without exposing a bigger one behind it.' },
  { key: 'skewer', title: 'Skewer', about: 'Attack a big piece so the one behind it falls.' },
  { key: 'discoveredAttack', title: 'Discovered attack', about: 'Move one piece out of the way to open an attack.' },
  { key: 'backRankMate', title: 'Back-rank mate', about: 'Mate a king trapped behind its own pawns.' },
  { key: 'defensiveMove', title: 'Defensive move', about: 'Find the only move that saves the position.' },
  { key: 'opening', title: 'Opening', about: 'Tactics in the first moves of the game.' },
  { key: 'middlegame', title: 'Middlegame', about: 'Tactics once the pieces are developed.' },
  { key: 'endgame', title: 'Endgame', about: 'Tactics with few pieces left.' },
]

// The core skills for each rating band, always suggested (the same as the Today plan's themes,
// see TrainingPlanner.java). A player without a rating yet gets the first band.
function coreReasons(rating: number | undefined): Record<string, string> {
  if (rating === undefined || rating < 1200) {
    return {
      hangingPiece: 'Below 1200 most games are won and lost by pieces left undefended.',
      fork: 'Forks are the most common way to win material.',
      mateIn1: 'Seeing mate in one stops you from missing quick wins, and from walking into them.',
    }
  }
  if (rating < 1800) {
    return {
      fork: 'Forks are the most common way to win material.',
      pin: 'Pins win material and tie down defenders.',
      mateIn2: 'Seeing a mate two moves ahead turns attacks into wins.',
    }
  }
  return {
    discoveredAttack: 'Discovered attacks hide one threat behind another, so they are easy to miss.',
    skewer: 'Skewers win the piece standing behind a bigger one.',
    defensiveMove: 'Strong opponents attack well: finding the only defence saves many games.',
  }
}

type Suggestion = { theme: Theme; reason: string }

export default function PuzzlesPage() {
  // Insights, weaknesses and the rating only decide the order; the page works without them.
  const { data: insights, isPending: insightsPending } = useInsights()
  const { data: weaknesses, isPending: weaknessesPending } = useWeaknesses()
  const { data: summary, isPending: summaryPending } = useSummary()

  if (insightsPending || weaknessesPending || summaryPending) {
    return <Loading label="Loading puzzles…" />
  }

  const suggestions: Suggestion[] = []
  // A theme already suggested keeps its first reason.
  function suggest(key: string, reason: string) {
    if (!suggestions.some((suggestion) => suggestion.theme.key === key)) {
      suggestions.push({ theme: findTheme(key), reason })
    }
  }

  // Recurring motifs come most occurrences first.
  const recurring = (weaknesses?.motifs ?? []).filter((motif) => motif.status === 'recurring')
  for (const motif of recurring) {
    const text = motifs[motif.motif]
    for (const key of text.themes) {
      suggest(key, `${text.habit} (${plural(motif.occurrences, 'time')} in ${plural(motif.games, 'game')}).`)
    }
  }
  const phases = insights?.byPhase ?? []
  const phase = worstPhase(phases)
  if (phase) {
    suggest(
      phase.phase,
      `Most of your blunders happen in the ${phase.phase} (${phase.blunders} of your ${totalBlunders(phases)}).`,
    )
  }
  for (const [key, reason] of Object.entries(coreReasons(summary?.ratingHistory.at(-1)?.rating))) {
    suggest(key, reason)
  }
  const suggestedKeys = new Set(suggestions.map((suggestion) => suggestion.theme.key))
  const others = themes.filter((theme) => !suggestedKeys.has(theme.key))

  return (
    <section>
      <PageHeader
        title="Puzzles"
        subtitle="Themed puzzles on Lichess. Each one opens in a new tab; no account needed."
      />

      <div className="section">
        <h2>Suggested for you</h2>
        {!phase && (
          <p className="muted puzzles-note">Analyze some games and the phase where you blunder most comes first here.</p>
        )}
        <ul className="drill-grid">
          {suggestions.map(({ theme, reason }) => (
            <li key={theme.key}>
              <ThemeLink theme={theme} reason={reason} />
            </li>
          ))}
        </ul>
      </div>

      <div className="section">
        <h2>More themes</h2>
        <ul className="drill-grid">
          {others.map((theme) => (
            <li key={theme.key}>
              <ThemeLink theme={theme} />
            </li>
          ))}
        </ul>
      </div>
    </section>
  )
}

function ThemeLink({ theme, reason }: { theme: Theme; reason?: string }) {
  return (
    <a
      href={`https://lichess.org/training/${theme.key}`}
      target="_blank"
      rel="noreferrer"
      className="card drill-card"
    >
      <span className="drill-card-title">
        {theme.title} <span aria-hidden="true">↗</span>
      </span>
      <span className="drill-card-goal">{theme.about}</span>
      {reason && <span className="puzzle-reason">{reason}</span>}
    </a>
  )
}

function findTheme(key: string): Theme {
  return themes.find((theme) => theme.key === key)!
}

// The phase with the most blunders (then the most mistakes). Null when there are no blunders yet.
function worstPhase(phases: PhaseInsight[]): PhaseInsight | null {
  let worst: PhaseInsight | null = null
  for (const phase of phases) {
    if (phase.blunders === 0) continue
    if (
      !worst ||
      phase.blunders > worst.blunders ||
      (phase.blunders === worst.blunders && phase.mistakes > worst.mistakes)
    ) {
      worst = phase
    }
  }
  return worst
}

function totalBlunders(phases: PhaseInsight[]) {
  return phases.reduce((sum, phase) => sum + phase.blunders, 0)
}
