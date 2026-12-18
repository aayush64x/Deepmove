import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { getJson, sendJson } from './client.ts'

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
      if (previous?.running && !status.running) {
        queryClient.invalidateQueries({ queryKey: ['games'] })
        queryClient.invalidateQueries({ queryKey: ['profile'] })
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
    mutationFn: () => sendJson<SyncStatus>('POST', '/api/sync', { mode: 'latest20' }),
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
