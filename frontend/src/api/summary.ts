import { useQuery } from '@tanstack/react-query'
import { getJson } from './client.ts'

// Averages over analyzed games, player's moves only. All `null` when `games` is 0.
export type MistakeAverages = {
  games: number
  averageWinLossPerMove: number | null
  blundersPerGame: number | null
  mistakesPerGame: number | null
  inaccuraciesPerGame: number | null
}

export type BiggestBlunder = {
  gameId: number
  ply: number
  san: string
  bestSan: string
  winLoss: number
  playedAt: string
  opponentUsername: string
}

export type RatingPoint = {
  playedAt: string
  rating: number
}

// See docs/contracts/slice-3.md.
export type Summary = {
  record: { wins: number; losses: number; draws: number }
  gamesAnalyzed: number
  allGames: MistakeAverages
  last10: MistakeAverages
  biggestBlunders: BiggestBlunder[]
  // Oldest first.
  ratingHistory: RatingPoint[]
}

export function useSummary() {
  return useQuery({
    queryKey: ['summary'],
    queryFn: () => getJson<Summary>('/api/summary'),
    retry: false,
  })
}
