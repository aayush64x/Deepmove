import { useParams } from 'react-router-dom'

export default function ReviewPage() {
  const { id } = useParams()

  return (
    <section>
      <h1>Review game {id}</h1>
      <p>Board, moves and engine analysis for this game. Coming in Slice 2.</p>
    </section>
  )
}
