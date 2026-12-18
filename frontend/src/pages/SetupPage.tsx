import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useProfile, useSaveProfile } from '../api/profile.ts'
import { Button, ErrorBox, Loading } from '../components/ui.tsx'

export default function SetupPage() {
  const { data: profile, isPending, isError, error } = useProfile()

  if (isPending) {
    return <Loading label="Loading your profile…" />
  }
  if (isError) {
    return <ErrorBox title="Could not load your profile" message={error.message} />
  }

  const savedUsername = profile.chesscomUsername ?? ''
  return (
    <section className="card setup">
      <h1>{savedUsername ? 'Change your Chess.com account' : 'Connect your Chess.com account'}</h1>
      <p className="page-subtitle">
        Deepmove imports your 10-minute games from this account and reviews them with Stockfish.
      </p>
      <UsernameForm savedUsername={savedUsername} />
    </section>
  )
}

// Rendered only after the profile has loaded, so the input can start with the saved name.
function UsernameForm({ savedUsername }: { savedUsername: string }) {
  const [username, setUsername] = useState(savedUsername)
  const [showEmptyError, setShowEmptyError] = useState(false)
  const saveProfile = useSaveProfile()
  const navigate = useNavigate()
  const trimmed = username.trim()

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!trimmed) {
      setShowEmptyError(true)
      return
    }
    saveProfile.mutate(trimmed, { onSuccess: () => navigate('/') })
  }

  const errorMessage = showEmptyError && !trimmed ? 'Enter your Chess.com username.' : saveProfile.error?.message

  return (
    <form className="form" onSubmit={handleSubmit} noValidate>
      <label htmlFor="username">Chess.com username</label>
      <input
        id="username"
        type="text"
        value={username}
        placeholder="for example magnuscarlsen"
        autoComplete="off"
        autoCapitalize="off"
        spellCheck={false}
        autoFocus
        onChange={(event) => {
          setUsername(event.target.value)
          // The old error was about the old name.
          saveProfile.reset()
        }}
        disabled={saveProfile.isPending}
        aria-invalid={errorMessage ? true : undefined}
        aria-describedby="username-hint"
      />
      {errorMessage ? (
        <p id="username-hint" className="notice notice-error" role="alert">
          {errorMessage}
        </p>
      ) : (
        <p id="username-hint" className="form-hint">
          We check that the account exists before saving.
        </p>
      )}
      <div className="form-actions">
        <Button type="submit" variant="primary" busy={saveProfile.isPending}>
          {saveProfile.isPending ? 'Checking…' : 'Save username'}
        </Button>
        {savedUsername && (
          <Link to="/" className="button button-ghost">
            Cancel
          </Link>
        )}
      </div>
    </form>
  )
}
