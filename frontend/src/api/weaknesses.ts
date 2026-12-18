import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { getJson, sendJson } from './client.ts'
import type { Color } from './games.ts'

// Which tactical patterns the player's mistakes keep showing. See docs/contracts/weaknesses.md.

export type MotifId =
  | 'hanging_piece'
  | 'allowed_fork'
  | 'missed_fork'
  | 'missed_capture'
  | 'allowed_mate'
  | 'missed_mate'
  | 'allowed_pin'

export type MotifConfidence = 'confirmed' | 'possible'

// One motif found in one move, as shown in Review and Practice.
export type MoveMotif = {
  motif: MotifId
  confidence: MotifConfidence
  detail: string
}

export type MotifStatus = 'recurring' | 'too_early' | 'not_seen'

export type MotifTrend = 'new' | 'improving' | 'worsening' | 'steady'

export type MotifExample = {
  gameId: number
  ply: number
  moveNumber: number
  color: Color
  san: string
  label: 'mistake' | 'blunder'
  confidence: MotifConfidence
  detail: string
  playedAt: string
  opponentUsername: string
}

export type MotifSummary = {
  motif: MotifId
  status: MotifStatus
  occurrences: number
  confirmed: number
  possible: number
  // null when not_seen.
  confidence: MotifConfidence | null
  games: number
  ratePerGame: number
  recentRatePerGame: number
  // null when every scanned game is in the recent window.
  olderRatePerGame: number | null
  // Only for recurring motifs with at least 5 older games, else null.
  trend: MotifTrend | null
  averageWinLoss: number | null
  firstSeen: string | null
  lastSeen: string | null
  examples: MotifExample[]
}

export type Weaknesses = {
  detectorVersion: number
  gamesAnalyzed: number
  gamesScanned: number
  recentGames: number
  // Always all seven: recurring, then too_early, then not_seen; most occurrences first.
  motifs: MotifSummary[]
}

export type ScanResult = { gamesScanned: number; findings: number }

const weaknessesKey = ['weaknesses']

export function useWeaknesses() {
  return useQuery({
    queryKey: weaknessesKey,
    queryFn: () => getJson<Weaknesses>('/api/weaknesses'),
    retry: false,
  })
}

export function useScanWeaknesses() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => sendJson<ScanResult>('POST', '/api/weaknesses/scan', {}),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: weaknessesKey }),
  })
}
