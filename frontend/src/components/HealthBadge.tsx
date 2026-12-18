import { useHealth } from '../api/health.ts'

export default function HealthBadge() {
  const { data, isPending, isError } = useHealth()

  if (isPending) {
    return <span className="badge">Checking…</span>
  }
  if (isError) {
    return <span className="badge badge-bad">Backend unreachable</span>
  }
  if (data.database === 'error') {
    return <span className="badge badge-bad">Database error</span>
  }
  return <span className="badge badge-good">Backend OK</span>
}
