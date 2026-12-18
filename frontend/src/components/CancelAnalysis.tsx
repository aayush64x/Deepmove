import type { useCancelAnalysis } from '../api/analysis.ts'
import { Button, Notice } from './ui.tsx'

type CancelMutation = ReturnType<typeof useCancelAnalysis>

// Stops all queued and running analysis (never just one game). Pages show it only while there is work.
export function CancelAnalysisButton({ mutation, label = 'Cancel' }: { mutation: CancelMutation; label?: string }) {
  return (
    <Button
      variant="ghost"
      onClick={() => mutation.mutate()}
      busy={mutation.isPending}
      title="Stop all queued and running analysis. Analyzed games are kept."
    >
      {label}
    </Button>
  )
}

// The outcome of the last cancel, or nothing before the first one.
export function CancelResult({ mutation }: { mutation: CancelMutation }) {
  if (mutation.isError) {
    return <Notice tone="error">Could not cancel: {mutation.error.message}</Notice>
  }
  if (!mutation.isSuccess) {
    return null
  }
  const count = mutation.data.cancelled
  if (count === 0) {
    return <Notice tone="neutral">Nothing was being analyzed.</Notice>
  }
  return (
    <Notice tone="success">
      Cancelled analysis of {count} {count === 1 ? 'game' : 'games'}.
    </Notice>
  )
}
