import { useQuery } from '@tanstack/react-query'
import { getJson } from './client.ts'

export type Health = {
  status: string
  database: 'ok' | 'error'
}

export function useHealth() {
  return useQuery({
    queryKey: ['health'],
    queryFn: () => getJson<Health>('/api/health'),
    // Re-check now and then so the badge recovers when the backend is started later.
    refetchInterval: 15_000,
    retry: false,
  })
}
