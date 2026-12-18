import type { MoveMotif } from '../api/weaknesses.ts'
import { motifs } from '../motifs.ts'

// One tag per motif of a move. With `showDetail` each tag is followed by its sentence, which can name
// the best move, so Practice leaves it out.
export default function MotifTags({ tags, showDetail = false }: { tags: MoveMotif[]; showDetail?: boolean }) {
  if (tags.length === 0) {
    return null
  }
  return (
    <ul className="motif-tags">
      {tags.map((tag) => (
        <li key={tag.motif}>
          <span className="pill motif-pill">
            {motifs[tag.motif].name}
            {tag.confidence === 'possible' && <span className="motif-possible">possible</span>}
          </span>
          {showDetail && <span className="motif-detail">{tag.detail}</span>}
        </li>
      ))}
    </ul>
  )
}
