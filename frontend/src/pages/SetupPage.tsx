import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { useProfile, useSaveProfile } from '../api/profile.ts'

export default function SetupPage() {
  const { data: profile, isPending, isError } = useProfile()

  if (isPending) {
    return <p>Loading…</p>
  }
  if (isError) {
    return <p className="error">Could not load your profile. Is the backend running?</p>
  }

  return (
    <section>
      <h1>Setup</h1>
      <p>Enter your Chess.com username to import your games.</p>
      <UsernameForm currentUsername={profile.chesscomUsername ?? ''} />
    </section>
  )
}

// Rendered only after the profile has loaded, so the input can start with the saved name.
function UsernameForm({ currentUsername }: { currentUsername: string }) {
  const [username, setUsername] = useState(currentUsername)
  const saveProfile = useSaveProfile()
  const navigate = useNavigate()

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    saveProfile.mutate(username, {
      onSuccess: () => navigate('/'),
    })
  }

  return (
    <form className="form" onSubmit={handleSubmit}>
      <label htmlFor="username">Chess.com username</label>
      <input
        id="username"
        type="text"
        value={username}
        onChange={(event) => setUsername(event.target.value)}
        disabled={saveProfile.isPending}
      />
      <button type="submit" disabled={saveProfile.isPending}>
        {saveProfile.isPending ? 'Saving…' : 'Save'}
      </button>
      {saveProfile.isError && <p className="error">{saveProfile.error.message}</p>}
    </form>
  )
}
