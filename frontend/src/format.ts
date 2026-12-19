// Small helpers that turn API values into text for the page.

// Chess.com's result codes, as words. See docs/contracts/slice-1-import.md.
const endingNames: Record<string, string> = {
  win: 'Win',
  checkmated: 'Checkmate',
  resigned: 'Resignation',
  timeout: 'Timeout',
  agreed: 'Agreement',
  repetition: 'Repetition',
  stalemate: 'Stalemate',
  insufficient: 'Insufficient material',
  '50move': '50-move rule',
  timevsinsufficient: 'Timeout vs insufficient material',
  abandoned: 'Abandoned',
  unknown: 'Unknown',
}

export function describeEnding(resultReason: string): string {
  return endingNames[resultReason] ?? resultReason
}

export function formatDate(isoDate: string): string {
  return new Date(isoDate).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' })
}

// Like formatDate, but without the year for dates in the current year: "Dec 17". For tight spaces.
export function formatShortDate(isoDate: string): string {
  const date = new Date(isoDate)
  if (date.getFullYear() !== new Date().getFullYear()) {
    return formatDate(isoDate)
  }
  return date.toLocaleDateString(undefined, { month: 'short', day: 'numeric' })
}

// A calendar day from the API ("2026-12-22", no time) as "Dec 22". Read as a local date: new Date()
// would take it as midnight UTC, which is the day before west of Greenwich.
export function formatDay(day: string): string {
  const [year, month, date] = day.split('-').map(Number)
  return new Date(year, month - 1, date).toLocaleDateString(undefined, { month: 'short', day: 'numeric' })
}

// 598200 -> "9:58"
export function formatClock(clockMs: number): string {
  const totalSeconds = Math.floor(clockMs / 1000)
  const minutes = Math.floor(totalSeconds / 60)
  const seconds = totalSeconds % 60
  return `${minutes}:${String(seconds).padStart(2, '0')}`
}

export function formatRating(rating: number | null): string {
  return rating === null ? '?' : String(rating)
}

// One move is a white ply plus a black ply.
export function moveCount(plyCount: number): number {
  return Math.ceil(plyCount / 2)
}

// plural(1, 'game') -> "1 game", plural(3, 'game') -> "3 games".
// Words that do not just add an "s" pass their plural: plural(2, 'inaccuracy', 'inaccuracies').
export function plural(count: number, word: string, pluralWord = `${word}s`): string {
  return `${count} ${count === 1 ? word : pluralWord}`
}

// A move with its number: moveLabel(0, 'e4') -> "1. e4", moveLabel(1, 'e5') -> "1... e5".
export function moveLabel(index: number, san: string): string {
  const number = Math.floor(index / 2) + 1
  return index % 2 === 0 ? `${number}. ${san}` : `${number}... ${san}`
}

// A line of moves with numbers before White's: ['e4', 'e5', 'Nf3'] -> "1. e4 e5 2. Nf3".
export function formatLine(moves: string[]): string {
  return moves.map((san, index) => (index % 2 === 0 ? `${index / 2 + 1}. ${san}` : san)).join(' ')
}
