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

// Ratings of the time class the player has the most games in (Chess.com rates each one apart).
export type RatingPoint = {
  playedAt: string
  rating: number
  timeClass: string | null
}

// One block of 10 games, oldest block first (docs/contracts/progress.md).
// The averages are null when there is nothing to average.
export type ProgressBlock = {
  fromGame: number
  toGame: number
  firstPlayedAt: string
  lastPlayedAt: string
  games: number
  winRate: number
  analyzedGames: number
  blundersPerGame: number | null
  averageWinLossPerMove: number | null
  practiceTries: number
  practiceAccuracy: number | null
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
  progress: ProgressBlock[]
}

export function useSummary() {
  return useQuery({
    queryKey: ['summary'],
    queryFn: () => getJson<Summary>('/api/summary'),
    retry: false,
  })
}
