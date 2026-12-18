import { useHealth } from '../api/health.ts'

// A coloured dot in the header: is the backend (and its database) answering?
export default function HealthBadge() {
  const { data, isPending, isError } = useHealth()

  let state: 'checking' | 'good' | 'bad' = 'good'
  let text = 'Connected'
  if (isPending) {
    state = 'checking'
    text = 'Connecting…'
  } else if (isError) {
    state = 'bad'
    text = 'Backend offline'
  } else if (data.database === 'error') {
    state = 'bad'
    text = 'Database error'
  }

  return (
    <span className={`health health-${state}`} role="status" title={text}>
      <span className="health-dot" aria-hidden="true" />
      <span className="health-text">{text}</span>
    </span>
  )
}
