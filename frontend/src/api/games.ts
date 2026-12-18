import { useQuery } from '@tanstack/react-query'
import { getJson } from './client.ts'

export type Color = 'white' | 'black'

export type GameSummary = {
  id: number
  playedAt: string
  url: string
  playerColor: Color
  playerUsername: string
  playerRating: number | null
  opponentUsername: string
  opponentRating: number | null
  result: 'win' | 'loss' | 'draw'
  resultReason: string
  timeControl: string
  eco: string | null
  openingName: string | null
  plyCount: number
  analysisStatus: string
}

export type GamesPage = {
  games: GameSummary[]
  page: number
  size: number
  totalGames: number
}

export type Ply = {
  ply: number
  color: Color
  san: string
  uci: string
  fenAfter: string
  clockMs: number | null
}

export type GameDetail = GameSummary & {
  initialFen: string
  plies: Ply[]
}

export const gamesPageSize = 50

export function useGames(page: number) {
  return useQuery({
    queryKey: ['games', 'list', page],
    queryFn: () => getJson<GamesPage>(`/api/games?page=${page}&size=${gamesPageSize}`),
    retry: false,
  })
}

export function useGame(id: string) {
  return useQuery({
    queryKey: ['games', 'detail', id],
    queryFn: () => getJson<GameDetail>(`/api/games/${id}`),
    retry: false,
  })
}
