import { useMutation, useQuery } from '@tanstack/react-query'
import { getJson, sendJson } from './client.ts'
import type { Color } from './games.ts'
import type { MotifId, MoveMotif } from './weaknesses.ts'

// One of the player's own mistakes or blunders, to try again. See docs/contracts/practice.md.
// The best move's UCI is left out on purpose: the check reveals it.
export type PracticePosition = {
  gameId: number
  ply: number
  fenBefore: string
  playerColor: Color
  playedSan: string
  label: 'mistake' | 'blunder'
  winLoss: number
  bestSan: string
  playedAt: string
  opponentUsername: string
  motifs: MoveMotif[]
  // The review schedule (docs/contracts/training.md). dueOn is a local date, null for 'new'.
  reviewStatus: ReviewStatus
  dueOn: string | null
}

export type ReviewStatus = 'due' | 'new' | 'later'

export type PracticeResult = 'best' | 'good' | 'miss'

export type PracticeCheck = {
  result: PracticeResult
  yourSan: string
  bestSan: string
  bestUci: string
  bestLine: string[]
  // Win% points the try lost compared with the best move.
  winLoss: number
}

export const practiceLimit = 20

// `motif` keeps only positions with that motif; null means all mistakes.
export function usePracticePositions(motif: MotifId | null) {
  const motifParam = motif ? `&motif=${motif}` : ''
  return useQuery({
    queryKey: ['practice', 'positions', motif],
    queryFn: () => getJson<PracticePosition[]>(`/api/practice/positions?limit=${practiceLimit}${motifParam}`),
    retry: false,
    // A new list in the middle of a session would shuffle the position on screen.
    refetchOnWindowFocus: false,
  })
}

export function useCheckPracticeMove() {
  return useMutation({
    mutationFn: (attempt: { gameId: number; ply: number; uci: string }) =>
      sendJson<PracticeCheck>('POST', '/api/practice/check', attempt),
  })
}
