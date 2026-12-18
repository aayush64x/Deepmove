import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { getJson, sendJson } from './client.ts'

export type Profile = {
  chesscomUsername: string | null
  lastSyncedAt: string | null
}

const profileKey = ['profile']

export function useProfile() {
  return useQuery({
    queryKey: profileKey,
    queryFn: () => getJson<Profile>('/api/profile'),
    retry: false,
  })
}

export function useSaveProfile() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (chesscomUsername: string) => sendJson<Profile>('PUT', '/api/profile', { chesscomUsername }),
    // The backend answers with the saved profile, so put it straight into the cache.
    onSuccess: (savedProfile) => {
      queryClient.setQueryData(profileKey, savedProfile)
    },
  })
}
