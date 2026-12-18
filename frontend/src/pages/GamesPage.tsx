import { Link, Navigate } from 'react-router-dom'
import { useProfile } from '../api/profile.ts'

export default function GamesPage() {
  const { data: profile, isPending, isError } = useProfile()

  if (isPending) {
    return <p>Loading…</p>
  }
  if (isError) {
    return <p className="error">Could not load your profile. Is the backend running?</p>
  }
  if (!profile.chesscomUsername) {
    return <Navigate to="/setup" replace />
  }

  return (
    <section>
      <h1>Games</h1>
      <p>
        Connected as <strong>{profile.chesscomUsername}</strong> · <Link to="/setup">Change</Link>
      </p>
      <p>Your imported games will be listed here. Coming in Slice 3.</p>
    </section>
  )
}
