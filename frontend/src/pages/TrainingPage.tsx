import { Link } from 'react-router-dom'
import { useMarkTrainingItemDone, useTodayPlan, type TodayPlan, type TrainingItem } from '../api/training.ts'
import { ErrorBox, Loading, PageHeader } from '../components/ui.tsx'
import { plural } from '../format.ts'

// The Today plan (docs/contracts/training.md): a few practice positions, a drill and a puzzle theme,
// picked from the player's own data. Made once a day, so it stays put while the player works through it.
export default function TrainingPage() {
  const { data: plan, isPending, isError, error } = useTodayPlan()

  if (isPending) {
    return <Loading label="Making today’s plan…" />
  }
  if (isError) {
    return <ErrorBox title="Could not load today’s plan" message={error.message} />
  }

  const practice = plan.items.filter((item) => item.kind === 'practice')
  const others = plan.items.filter((item) => item.kind !== 'practice')

  return (
    <section>
      <PageHeader title="Training" subtitle="Today’s plan, picked from your own games. A new one every day." />
      <TodayStats plan={plan} />

      <div className="section">
        <h2>Retry your mistakes</h2>
        {practice.length === 0 ? (
          <p className="muted">
            Nothing due today. Analyze more games for new positions, or come back when a review is due.
          </p>
        ) : (
          <ol className="card training-list">
            {practice.map((item) => (
              <PlanRow key={item.id} item={item} />
            ))}
          </ol>
        )}
      </div>

      <div className="section">
        <h2>Drill and puzzles</h2>
        <ol className="card training-list">
          {others.map((item) => (
            <PlanRow key={item.id} item={item} />
          ))}
        </ol>
      </div>
    </section>
  )
}

function TodayStats({ plan }: { plan: TodayPlan }) {
  const done = plan.items.filter((item) => item.done).length
  return (
    <div className="stat-grid training-stats">
      <div className="card stat">
        <span className="stat-label">Streak</span>
        <span className="stat-value">{plural(plan.streakDays, 'day')}</span>
        <span className="stat-detail">{plan.trainedToday ? 'Trained today' : 'Train today to keep it going'}</span>
      </div>
      <div className="card stat">
        <span className="stat-label">Today</span>
        <span className="stat-value">
          {done} of {plan.items.length}
        </span>
        <span className="stat-detail">{done === plan.items.length ? 'All done. Nice work.' : 'items done'}</span>
      </div>
      <div className="card stat">
        <span className="stat-label">Due in Practice</span>
        <span className="stat-value">{plan.practiceDue}</span>
        <span className="stat-detail">
          <Link to="/practice">Open Practice →</Link>
        </span>
      </div>
    </div>
  )
}

const kindLabels = { practice: 'Practice', drill: 'Drill', theme: 'Puzzles' }

function PlanRow({ item }: { item: TrainingItem }) {
  return (
    <li className={item.done ? 'training-row training-row-done' : 'training-row'}>
      <span className="training-check" aria-label={item.done ? 'Done' : 'Not done yet'}>
        {item.done ? '✓' : ''}
      </span>
      <span className="training-text">
        <span className="training-title">
          <span className="training-kind">{kindLabels[item.kind]}</span>
          {item.title}
        </span>
        <span className="training-reason">{item.reason}</span>
      </span>
      <PlanAction item={item} />
    </li>
  )
}

function PlanAction({ item }: { item: TrainingItem }) {
  const markDone = useMarkTrainingItemDone()
  const label = item.done ? 'Again' : 'Start'

  if (item.kind === 'practice') {
    return (
      <Link to={`/practice?game=${item.gameId}&ply=${item.ply}`} className="button button-secondary button-small">
        {label}
      </Link>
    )
  }
  if (item.kind === 'drill') {
    return (
      <Link to={`/drills/${item.drillId}`} className="button button-secondary button-small">
        {label}
      </Link>
    )
  }
  // A Lichess theme: opening it counts as done, since its puzzles are solved over there.
  return (
    <a
      href={`https://lichess.org/training/${item.theme}`}
      target="_blank"
      rel="noreferrer"
      className="button button-secondary button-small"
      onClick={() => {
        if (!item.done) markDone.mutate(item.id)
      }}
    >
      {label} <span aria-hidden="true">↗</span>
    </a>
  )
}
