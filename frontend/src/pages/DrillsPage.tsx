import { Link } from 'react-router-dom'
import { categoryOrder, categoryTitles, goalText, useDrills, type Drill } from '../api/drills.ts'
import { ErrorBox, Loading, PageHeader } from '../components/ui.tsx'

// All built-in drills, grouped by category, with how the player has done on each.
export default function DrillsPage() {
  const { data: drills, isPending, isError, error } = useDrills()

  if (isPending) {
    return <Loading label="Loading drills…" />
  }
  if (isError) {
    return <ErrorBox title="Could not load drills" message={error.message} />
  }

  const solved = drills.filter((drill) => drill.bestResult === 'success').length

  return (
    <section>
      <PageHeader
        title="Drills"
        subtitle="Set endgame positions to play out against Stockfish. Win them, or hold the draw."
        actions={
          <span className="practice-progress">
            {solved} of {drills.length} done
          </span>
        }
      />
      {categoryOrder.map((category) => {
        const inCategory = drills.filter((drill) => drill.category === category)
        if (inCategory.length === 0) return null
        return (
          <div key={category} className="section">
            <h2>{categoryTitles[category]}</h2>
            <ul className="drill-grid">
              {inCategory.map((drill) => (
                <li key={drill.id}>
                  <DrillCard drill={drill} />
                </li>
              ))}
            </ul>
          </div>
        )
      })}
    </section>
  )
}

function DrillCard({ drill }: { drill: Drill }) {
  return (
    <Link to={`/drills/${drill.id}`} className="card drill-card">
      <span className="drill-card-title">{drill.title}</span>
      <span className="drill-card-goal">{goalText(drill)}</span>
      <DrillResultPill drill={drill} />
    </Link>
  )
}

function DrillResultPill({ drill }: { drill: Drill }) {
  if (drill.bestResult === 'success') return <span className="pill pill-win">Done</span>
  if (drill.bestResult === 'failed') return <span className="pill pill-failed">Not yet</span>
  return <span className="pill">New</span>
}
