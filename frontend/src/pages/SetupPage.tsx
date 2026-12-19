import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useProfile, useSaveProfile, type Profile, type TimeClass } from '../api/profile.ts'
import { Button, ErrorBox, Loading } from '../components/ui.tsx'

const timeClassOptions: { value: TimeClass; label: string }[] = [
  { value: 'bullet', label: 'Bullet' },
  { value: 'blitz', label: 'Blitz' },
  { value: 'rapid', label: 'Rapid' },
  { value: 'daily', label: 'Daily' },
]

export default function SetupPage() {
  const { data: profile, isPending, isError, error } = useProfile()

  if (isPending) {
    return <Loading label="Loading your profile…" />
  }
  if (isError) {
    return <ErrorBox title="Could not load your profile" message={error.message} />
  }

  return (
    <section className="card setup">
      <h1>{profile.chesscomUsername ? 'Your Chess.com account' : 'Connect your Chess.com account'}</h1>
      <p className="page-subtitle">
        Deepmove imports your games from this account and reviews them with Stockfish. Switching to another
        username keeps the games of the one before; switch back any time.
      </p>
      <ProfileForm profile={profile} />
    </section>
  )
}

// Rendered only after the profile has loaded, so the fields can start with the saved values.
function ProfileForm({ profile }: { profile: Profile }) {
  const savedUsername = profile.chesscomUsername ?? ''
  const [username, setUsername] = useState(savedUsername)
  const [timeClasses, setTimeClasses] = useState<TimeClass[]>(profile.timeClasses)
  const [ratingGoal, setRatingGoal] = useState(profile.ratingGoal?.toString() ?? '')
  const [localError, setLocalError] = useState<string | null>(null)
  const saveProfile = useSaveProfile()
  const navigate = useNavigate()

  function toggleTimeClass(value: TimeClass) {
    setTimeClasses((current) =>
      current.includes(value) ? current.filter((item) => item !== value) : [...current, value],
    )
    saveProfile.reset()
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const trimmed = username.trim()
    if (!trimmed) {
      setLocalError('Enter your Chess.com username.')
      return
    }
    if (timeClasses.length === 0) {
      setLocalError('Pick at least one kind of game.')
      return
    }
    setLocalError(null)
    saveProfile.mutate(
      {
        chesscomUsername: trimmed,
        timeClasses,
        ratingGoal: ratingGoal.trim() ? Number(ratingGoal) : null,
        // The browser knows the player's zone; "today" and streaks are counted in it.
        timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone,
      },
      { onSuccess: () => navigate('/') },
    )
  }

  const errorMessage = localError ?? saveProfile.error?.message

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
      />
      <p className="form-hint">We check that the account exists before saving.</p>

      <fieldset className="form-choices" disabled={saveProfile.isPending}>
        <legend>Games to import</legend>
        {timeClassOptions.map((option) => (
          <label key={option.value} className="form-choice">
            <input
              type="checkbox"
              checked={timeClasses.includes(option.value)}
              onChange={() => toggleTimeClass(option.value)}
            />
            {option.label}
          </label>
        ))}
      </fieldset>
      <p className="form-hint">Rapid and daily games teach the most: you have time to think.</p>

      <label htmlFor="rating-goal">Rating goal (optional)</label>
      <input
        id="rating-goal"
        type="number"
        inputMode="numeric"
        min={100}
        max={3500}
        step={50}
        value={ratingGoal}
        placeholder="for example 1200"
        onChange={(event) => {
          setRatingGoal(event.target.value)
          saveProfile.reset()
        }}
        disabled={saveProfile.isPending}
      />
      <p className="form-hint">Shown as a line on your rating chart.</p>

      {errorMessage && (
        <p className="notice notice-error" role="alert">
          {errorMessage}
        </p>
      )}
      <div className="form-actions">
        <Button type="submit" variant="primary" busy={saveProfile.isPending}>
          {saveProfile.isPending ? 'Checking…' : 'Save'}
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
