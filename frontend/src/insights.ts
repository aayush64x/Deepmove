// The one-line takeaways above each Insights section, worked out from the numbers.
import {
  otherOpening,
  type ColorInsight,
  type OpeningInsight,
  type PhaseInsight,
  type ReasonCount,
  type TimeOfDayInsight,
} from './api/insights.ts'
import { describeEnding } from './format.ts'

// Fewer games than this say too little to call one group better than another.
const minGamesToCompare = 2

export function colorTakeaway([white, black]: ColorInsight[]): string {
  if (white.games === 0 || black.games === 0) {
    return `You have only played as ${white.games === 0 ? 'Black' : 'White'} so far.`
  }
  if (white.winRate === black.winRate) {
    return `You score the same with both colors (${percent(white.winRate)} wins).`
  }
  const [better, worse] = (white.winRate ?? 0) > (black.winRate ?? 0) ? [white, black] : [black, white]
  return `You score better with ${colorName(better.color)}: ${percent(better.winRate)} wins against ${percent(worse.winRate)} with ${colorName(worse.color)}.`
}

export function phaseTakeaway(phases: PhaseInsight[]): string {
  const errors = (phase: PhaseInsight) => phase.blunders + phase.mistakes
  const total = phases.reduce((sum, phase) => sum + errors(phase), 0)
  if (total === 0) {
    return 'No blunders or mistakes in your analyzed games.'
  }
  const worst = phases.reduce((most, phase) => (errors(phase) > errors(most) ? phase : most))
  return `Most of your blunders and mistakes happen in the ${worst.phase}: ${errors(worst)} of ${total}.`
}

export function openingTakeaway(openings: OpeningInsight[]): string {
  const named = openings.filter((row) => row.opening !== otherOpening && row.games >= minGamesToCompare)
  if (named.length === 0) {
    return 'No opening has come up twice yet, so they are all grouped under Other.'
  }
  const best = named.reduce((top, row) => ((row.winRate ?? 0) > (top.winRate ?? 0) ? row : top))
  const worst = named.reduce((low, row) => ((row.winRate ?? 0) < (low.winRate ?? 0) ? row : low))
  if (best === worst || best.winRate === worst.winRate) {
    return `You play ${best.opening} most: ${percent(best.winRate)} wins over ${best.games} games.`
  }
  return `Best results in ${best.opening} (${percent(best.winRate)} wins), weakest in ${worst.opening} (${percent(worst.winRate)}).`
}

export function timeOfDayTakeaway(periods: TimeOfDayInsight[]): string {
  const played = periods.filter((row) => row.games > 0)
  if (played.length === 1) {
    return `All your games so far were played in the ${played[0].period}.`
  }
  const comparable = played.filter((row) => row.games >= minGamesToCompare)
  if (comparable.length < 2) {
    return 'Too few games per time of day to compare yet.'
  }
  const best = comparable.reduce((top, row) => ((row.winRate ?? 0) > (top.winRate ?? 0) ? row : top))
  return `You win most often in the ${best.period}: ${percent(best.winRate)} of ${best.games} games.`
}

export function resultReasonTakeaway(losses: ReasonCount[], wins: ReasonCount[]): string {
  const lossCount = losses.reduce((sum, row) => sum + row.games, 0)
  if (lossCount > 0) {
    return `The most common way you lose: ${endingWord(losses[0].reason)} (${losses[0].games} of ${lossCount}).`
  }
  return wins.length > 0 ? `No losses yet. Most wins come by ${endingWord(wins[0].reason)}.` : ''
}

function endingWord(reason: string): string {
  return describeEnding(reason).toLowerCase()
}

function colorName(color: 'white' | 'black'): string {
  return color === 'white' ? 'White' : 'Black'
}

export function percent(value: number | null): string {
  return value === null ? '—' : `${Math.round(value)}%`
}
