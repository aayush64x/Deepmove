// Key moments: the turning points of a game, found from the evals the game detail already has.
// A turning point is a move after which White's winning chances changed by at least
// `minimumSwing` percentage points, whoever made it.

import type { Color, GameDetail } from './api/games.ts'
import { whitePercentsByPly } from './evaluation.ts'

const minimumSwing = 20
const maximumMoments = 5

export type KeyMoment = {
  ply: number
  san: string
  color: Color
  // Change in White's winning chances made by this move, -100 to 100. Positive = good for White.
  whiteSwing: number
}

// At most five key moments, biggest swing first. Empty until the game is analyzed.
export function findKeyMoments(game: GameDetail): KeyMoment[] {
  if (game.analysisStatus !== 'analyzed') {
    return []
  }
  const percents = whitePercentsByPly(game)
  return game.plies
    .map((ply) => ({
      ply: ply.ply,
      san: ply.san,
      color: ply.color,
      whiteSwing: percents[ply.ply] - percents[ply.ply - 1],
    }))
    .filter((moment) => Math.abs(moment.whiteSwing) >= minimumSwing)
    .sort((a, b) => Math.abs(b.whiteSwing) - Math.abs(a.whiteSwing))
    .slice(0, maximumMoments)
}

// The side this move helped.
export function sideHelped(moment: KeyMoment): Color {
  return moment.whiteSwing > 0 ? 'white' : 'black'
}

// "+38% for White"
export function describeSwing(moment: KeyMoment): string {
  const side = sideHelped(moment) === 'white' ? 'White' : 'Black'
  return `+${Math.round(Math.abs(moment.whiteSwing))}% for ${side}`
}
