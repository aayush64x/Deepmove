import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { getJson, sendJson } from './client.ts'

// The Today plan and the streak. See docs/contracts/training.md.

export type TrainingItemKind = 'practice' | 'drill' | 'theme'

export type TrainingItem = {
  id: number
  kind: TrainingItemKind
  title: string
  reason: string
  done: boolean
  // Only the fields of the item's kind are set.
  gameId: number | null
  ply: number | null
  drillId: string | null
  theme: string | null
}

export type TodayPlan = {
  date: string
  streakDays: number
  trainedToday: boolean
  // Every practice position due today, not only the ones in the plan.
  practiceDue: number
  items: TrainingItem[]
}

export function useTodayPlan() {
  return useQuery({
    queryKey: ['training', 'today'],
    queryFn: () => getJson<TodayPlan>('/api/training/today'),
    retry: false,
  })
}

export function useMarkTrainingItemDone() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (itemId: number) => sendJson<TodayPlan>('POST', `/api/training/items/${itemId}/done`, {}),
    onSuccess: (plan) => queryClient.setQueryData(['training', 'today'], plan),
  })
}
