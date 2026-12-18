import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { getJson, sendJson } from './client.ts'
import type { Color } from './games.ts'

// Endgame and drill practice. See docs/contracts/drills.md.

export type DrillCategory = 'basic-mates' | 'king-and-pawn' | 'rook-endings' | 'convert'

export type DrillGoal = 'win' | 'draw'

export type DrillResult = 'success' | 'failed'

export type Drill = {
  id: string
  title: string
  category: DrillCategory
  fen: string
  playerColor: Color
  goal: DrillGoal
  hint: string
  // null until a session of this drill has finished.
  bestResult: DrillResult | null
  finishedSessions: number
}

export type DrillSession = {
  sessionId: number
  drillId: string
  fen: string
  playerColor: Color
  goal: DrillGoal
}

export type PlayedMove = { uci: string; san: string }

export type DrillOutcome = {
  reason: 'checkmate' | 'stalemate' | 'threefold_repetition' | 'fifty_moves' | 'insufficient_material'
  winner: Color | null
  result: DrillResult
}

export type DrillMove = {
  yourMove: PlayedMove
  // null when the player's move ended the game.
  reply: PlayedMove | null
  fen: string
  outcome: DrillOutcome | null
  // True on the move where the goal went out of reach.
  goalSlipped: boolean
}

export function useDrills() {
  return useQuery({
    queryKey: ['drills'],
    queryFn: () => getJson<Drill[]>('/api/drills'),
    retry: false,
  })
}

export function useStartDrill() {
  return useMutation({
    mutationFn: (drillId: string) =>
      sendJson<DrillSession>('POST', `/api/drills/${encodeURIComponent(drillId)}/sessions`, {}),
  })
}

export function usePlayDrillMove() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ sessionId, uci }: { sessionId: number; uci: string }) =>
      sendJson<DrillMove>('POST', `/api/drills/sessions/${sessionId}/moves`, { uci }),
    onSuccess: (move) => {
      // A finished drill changes its best result on the drills page.
      if (move.outcome) queryClient.invalidateQueries({ queryKey: ['drills'] })
    },
  })
}

export const categoryTitles: Record<DrillCategory, string> = {
  'basic-mates': 'Basic mates',
  'king-and-pawn': 'King and pawn endings',
  'rook-endings': 'Rook endings',
  convert: 'Convert a winning position',
}

export const categoryOrder: DrillCategory[] = ['basic-mates', 'king-and-pawn', 'rook-endings', 'convert']

// "White to play and win", "Black to play and draw".
export function goalText(drill: Pick<Drill, 'playerColor' | 'goal'>) {
  const side = drill.playerColor === 'white' ? 'White' : 'Black'
  return `${side} to play and ${drill.goal}`
}
