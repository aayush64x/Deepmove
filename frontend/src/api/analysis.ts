import { useMutation, useQuery, useQueryClient, type QueryClient } from '@tanstack/react-query'
import { getJson, sendJson } from './client.ts'
import type { AnalysisStatus } from './games.ts'

export type RunningGame = {
  gameId: number
  pliesDone: number
  pliesTotal: number
}

export type EngineStatus = {
  engineAvailable: boolean
  engineName: string | null
  queued: number
  failed: number
  running: RunningGame[]
  // Not from the backend: the most games seen waiting or running since the engine was last idle,
  // so the page can say "game 3 of 20". Worked out in the query below.
  batchSize: number
}

// The status endpoint does not send a message, so the page uses the same text as the 503 answers.
export const engineUnavailableMessage = 'Stockfish was not found. Install it with: brew install stockfish'

const statusKey = ['analysis-status']

export function hasWork(status: EngineStatus | undefined): boolean {
  return status !== undefined && (status.queued > 0 || status.running.length > 0)
}

export function useAnalysisStatus() {
  const queryClient = useQueryClient()
  return useQuery({
    queryKey: statusKey,
    queryFn: async () => {
      const previous = queryClient.getQueryData<EngineStatus>(statusKey)
      const fetched = await getJson<Omit<EngineStatus, 'batchSize'>>('/api/analysis/status')
      const waitingOrRunning = fetched.queued + fetched.running.length
      const status: EngineStatus = {
        ...fetched,
        batchSize: waitingOrRunning === 0 ? 0 : Math.max(previous?.batchSize ?? 0, waitingOrRunning),
      }
      refreshFinishedGames(queryClient, previous, status)
      return status
    },
    // Poll only while games are waiting or being analyzed.
    refetchInterval: (query) => (hasWork(query.state.data) ? 2_000 : false),
    retry: false,
  })
}

// Games that started or finished change the games list; finished games also change their detail page.
function refreshFinishedGames(queryClient: QueryClient, previous: EngineStatus | undefined, current: EngineStatus) {
  if (!previous) {
    return
  }
  const previousIds = previous.running.map((game) => game.gameId)
  const currentIds = current.running.map((game) => game.gameId)
  const finishedIds = previousIds.filter((id) => !currentIds.includes(id))
  const startedIds = currentIds.filter((id) => !previousIds.includes(id))
  const becameIdle = hasWork(previous) && !hasWork(current)

  for (const id of finishedIds) {
    queryClient.invalidateQueries({ queryKey: ['games', 'detail', String(id)] })
  }
  if (finishedIds.length > 0 || startedIds.length > 0 || becameIdle) {
    queryClient.invalidateQueries({ queryKey: ['games', 'list'] })
  }
  if (finishedIds.length > 0 || becameIdle) {
    queryClient.invalidateQueries({ queryKey: ['summary'] })
  }
}

export function useAnalyzeGame(id: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => sendJson<{ gameId: number; analysisStatus: AnalysisStatus }>('POST', `/api/games/${id}/analysis`, {}),
    // On success the game is queued (or already analyzed); on 409 it is already waiting.
    // Either way, fetch the game and the engine status again so the page shows what is happening.
    onSettled: () => {
      queryClient.invalidateQueries({ queryKey: statusKey })
      queryClient.invalidateQueries({ queryKey: ['games'] })
    },
  })
}

export function useQueueUnanalyzed() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => sendJson<{ queued: number }>('POST', '/api/analysis/queue-unanalyzed', {}),
    onSettled: () => {
      queryClient.invalidateQueries({ queryKey: statusKey })
      queryClient.invalidateQueries({ queryKey: ['games', 'list'] })
    },
  })
}

// Cancels every queued game and stops the one being analyzed. Games already analyzed are kept.
export function useCancelAnalysis() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => sendJson<{ cancelled: number }>('POST', '/api/analysis/cancel', {}),
    onSettled: () => {
      queryClient.invalidateQueries({ queryKey: statusKey })
      queryClient.invalidateQueries({ queryKey: ['games'] })
    },
  })
}
