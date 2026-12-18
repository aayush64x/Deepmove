import { useQuery } from '@tanstack/react-query'
import { getJson } from './client.ts'
import type { MoveMotif } from './weaknesses.ts'

export type Color = 'white' | 'black'

export type AnalysisStatus = 'not_analyzed' | 'queued' | 'analyzing' | 'analyzed' | 'failed'

// How many inaccuracies, mistakes and blunders the player made. `null` until the game is analyzed.
export type PlayerMistakes = {
  inaccuracies: number
  mistakes: number
  blunders: number
}

// White's point of view. Exactly one of `cp` and `mate` is set; `mate: 0` means checkmate on the board.
export type Evaluation = {
  cp: number | null
  mate: number | null
}

export type MoveLabel = 'best' | 'good' | 'inaccuracy' | 'mistake' | 'blunder'

export type MoveFlag = 'missed_mate' | 'missed_win'

// The engine's verdict on one ply. See docs/contracts/slice-2.md.
export type MoveAnalysis = {
  evalAfter: Evaluation
  // The engine's choice in the position before this ply.
  bestUci: string
  bestSan: string
  bestLine: string[]
  // Win chances from the mover's point of view, 0 to 100.
  winBefore: number
  winAfter: number
  winLoss: number
  label: MoveLabel
  flags: MoveFlag[]
  // Tactical patterns in the player's mistakes and blunders; empty otherwise. See docs/contracts/weaknesses.md.
  motifs: MoveMotif[]
}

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
  // The opening name cut down to its family, e.g. "Caro Kann Defense". See docs/contracts/openings.md.
  openingFamily: string | null
  plyCount: number
  analysisStatus: AnalysisStatus
  playerMistakes: PlayerMistakes | null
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
  analysis: MoveAnalysis | null
}

export type GameDetail = GameSummary & {
  initialFen: string
  initialEval: Evaluation | null
  plies: Ply[]
}

export const gamesPageSize = 50

// Optional filters for the games list, combined with AND. Empty means no filter.
export type GameFilters = {
  color: Color | null
  // The game's first moves, in SAN.
  moves: string[]
  openingFamily: string | null
}

export const noGameFilters: GameFilters = { color: null, moves: [], openingFamily: null }

export function hasGameFilters(filters: GameFilters): boolean {
  return filters.color !== null || filters.moves.length > 0 || filters.openingFamily !== null
}

export function useGames(page: number, filters: GameFilters = noGameFilters) {
  return useQuery({
    queryKey: ['games', 'list', page, filters],
    queryFn: () => getJson<GamesPage>(`/api/games?${gamesQuery(page, filters)}`),
    retry: false,
  })
}

function gamesQuery(page: number, filters: GameFilters): string {
  const parts = [`page=${page}`, `size=${gamesPageSize}`]
  if (filters.color) {
    parts.push(`color=${filters.color}`)
  }
  if (filters.moves.length > 0) {
    // Each move on its own, so the commas between them stay separators.
    parts.push(`moves=${filters.moves.map(encodeURIComponent).join(',')}`)
  }
  if (filters.openingFamily) {
    parts.push(`openingFamily=${encodeURIComponent(filters.openingFamily)}`)
  }
  return parts.join('&')
}

export function useGame(id: string) {
  return useQuery({
    queryKey: ['games', 'detail', id],
    queryFn: () => getJson<GameDetail>(`/api/games/${id}`),
    // While the game waits for the engine, check now and then whether its analysis has arrived.
    refetchInterval: (query) => (isAnalysisPending(query.state.data?.analysisStatus) ? 2_000 : false),
    retry: false,
  })
}

export function isAnalysisPending(status: AnalysisStatus | undefined): boolean {
  return status === 'queued' || status === 'analyzing'
}

export function needsAnalysis(status: AnalysisStatus): boolean {
  return status === 'not_analyzed' || status === 'failed'
}
