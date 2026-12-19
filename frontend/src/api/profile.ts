import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { getJson, sendJson } from './client.ts'

export type TimeClass = 'bullet' | 'blitz' | 'rapid' | 'daily'

// The current player and their settings (docs/contracts/players.md).
export type Profile = {
  chesscomUsername: string | null
  lastSyncedAt: string | null
  timeClasses: TimeClass[]
  ratingGoal: number | null
  timeZone: string
}

export type ProfileRequest = {
  chesscomUsername: string
  timeClasses: TimeClass[]
  ratingGoal: number | null
  timeZone: string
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
    mutationFn: (request: ProfileRequest) => sendJson<Profile>('PUT', '/api/profile', request),
    // The player may have changed, so everything cached belongs to the old one: drop it all.
    // The backend answers with the saved profile, so put that straight back into the cache.
    onSuccess: (savedProfile) => {
      queryClient.clear()
      queryClient.setQueryData(profileKey, savedProfile)
    },
  })
}
