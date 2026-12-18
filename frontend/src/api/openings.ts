import { useQuery } from '@tanstack/react-query'
import { getJson } from './client.ts'
import type { Color } from './games.ts'

// One move played next from the current position. Results are from the player's side.
export type NextMove = {
  san: string
  games: number
  wins: number
  losses: number
  draws: number
  winRate: number
  analyzedGames: number
  // Average win % the player lost per own move in moves 1–10 of the analyzed games.
  averageWinLossPerMove: number | null
  // Only when it is the player's move: how often this move was the engine's best, in %.
  bestMoveRate: number | null
}

// See docs/contracts/openings.md.
export type OpeningTree = {
  color: Color
  moves: string[]
  // `null` when none of the player's games reached this position.
  fen: string | null
  games: number
  playerToMove: boolean
  // Most played first.
  nextMoves: NextMove[]
}

// The tree covers moves 1–10, which is 20 plies.
export const maxTreePlies = 20

// "color=white&moves=e4,e5", for the API, the Openings page URL and the games list filter.
// Each move is encoded on its own (SAN has "+", "#" and "="), so the commas stay readable.
export function lineQuery(color: Color, moves: string[]): string {
  const query = `color=${color}`
  return moves.length === 0 ? query : `${query}&moves=${moves.map(encodeURIComponent).join(',')}`
}

export function useOpeningTree(color: Color, moves: string[]) {
  return useQuery({
    queryKey: ['openings', color, moves.join(',')],
    queryFn: () => getJson<OpeningTree>(`/api/openings/tree?${lineQuery(color, moves)}`),
    retry: false,
  })
}

// The reverse of lineQuery, for reading a URL's search params. Anything else than "black" is White.
export function readColor(value: string | null): Color {
  return value === 'black' ? 'black' : 'white'
}

export function readMoves(value: string | null): string[] {
  return value ? value.split(',').filter((san) => san !== '') : []
}
