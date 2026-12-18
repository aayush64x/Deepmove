import { useQuery } from '@tanstack/react-query'
import { getJson } from './client.ts'

// Shared by the color, opening and time-of-day rows. Results count every imported game; the mistake
// numbers come from `analyzedGames` of them and are `null` when there are none.
type ResultCounts = {
  games: number
  wins: number
  losses: number
  draws: number
  winRate: number | null
  analyzedGames: number
}

export type ColorInsight = ResultCounts & { color: 'white' | 'black'; blundersPerGame: number | null }
export type OpeningInsight = ResultCounts & { opening: string; averageWinLossPerMove: number | null }
export type TimeOfDayInsight = ResultCounts & {
  period: 'morning' | 'afternoon' | 'evening' | 'night'
  blundersPerGame: number | null
}

export type PhaseInsight = {
  phase: 'opening' | 'middlegame' | 'endgame'
  moves: number
  averageWinLossPerMove: number | null
  blunders: number
  mistakes: number
}

export type ReasonCount = { reason: string; games: number }

// See docs/contracts/insights.md.
export type Insights = {
  gamesTotal: number
  gamesAnalyzed: number
  timeZone: string
  byColor: ColorInsight[]
  // Most played first; "Other" last.
  byOpening: OpeningInsight[]
  byPhase: PhaseInsight[]
  byTimeOfDay: TimeOfDayInsight[]
  byResultReason: { wins: ReasonCount[]; losses: ReasonCount[]; draws: ReasonCount[] }
}

export const otherOpening = 'Other'

export function useInsights() {
  return useQuery({
    queryKey: ['insights'],
    queryFn: () => getJson<Insights>('/api/insights'),
    retry: false,
  })
}
