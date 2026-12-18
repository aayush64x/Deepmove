import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { getJson, sendJson } from './client.ts'

// "latest20" imports the newest 20 games; "incremental" fetches only months that may have new games.
export type SyncMode = 'latest20' | 'incremental'

export type SyncStatus = {
  running: boolean
  gamesAdded: number | null
  gamesSkipped: number | null
  startedAt: string | null
  finishedAt: string | null
  error: string | null
}

const syncStatusKey = ['sync-status']

export function useSyncStatus() {
  const queryClient = useQueryClient()
  return useQuery({
    queryKey: syncStatusKey,
    queryFn: async () => {
      const previous = queryClient.getQueryData<SyncStatus>(syncStatusKey)
      const status = await getJson<SyncStatus>('/api/sync/status')
      // An import just finished: the games list and the profile's last sync time have changed.
      // New games are queued for analysis right away, so fetch the engine status too; that starts its polling.
      if (previous?.running && !status.running) {
        queryClient.invalidateQueries({ queryKey: ['games'] })
        queryClient.invalidateQueries({ queryKey: ['profile'] })
        queryClient.invalidateQueries({ queryKey: ['analysis-status'] })
        queryClient.invalidateQueries({ queryKey: ['summary'] })
      }
      return status
    },
    // Poll only while an import is running.
    refetchInterval: (query) => (query.state.data?.running ? 2_000 : false),
    retry: false,
  })
}

export function useStartSync() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (mode: SyncMode) => sendJson<SyncStatus>('POST', '/api/sync', { mode }),
    // The answer has `running: true`, which starts the status polling above.
    onSuccess: (status) => {
      queryClient.setQueryData(syncStatusKey, status)
    },
    // For example 409 "already running": fetch the real status so the page shows it.
    onError: () => {
      queryClient.invalidateQueries({ queryKey: syncStatusKey })
    },
  })
}
