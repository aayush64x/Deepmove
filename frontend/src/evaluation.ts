// Helpers that turn engine evaluations and move labels into numbers and text for the page.
// The win% formula is the one in docs/contracts/slice-2.md.

import type { Color, Evaluation, GameDetail, MoveLabel, Ply } from './api/games.ts'

// Centipawns (White's view) -> White's winning chances, 0 to 100.
function winPercentFromCp(cp: number): number {
  const clamped = Math.max(-1000, Math.min(1000, cp))
  return 50 + 50 * (2 / (1 + Math.exp(-0.00368208 * clamped)) - 1)
}

// White's winning chances in a position. `fen` is only needed for `mate: 0` (checkmate on the board):
// the side to move is the side that has been mated.
export function whiteWinPercent(evaluation: Evaluation, fen: string): number {
  if (evaluation.mate === null) {
    return winPercentFromCp(evaluation.cp ?? 0)
  }
  if (evaluation.mate > 0) {
    return 100
  }
  if (evaluation.mate < 0) {
    return 0
  }
  return sideToMove(fen) === 'white' ? 0 : 100
}

// White's winning chances after every ply. Index 0 is the starting position, index N the position
// after ply N. Missing evals count as even.
export function whitePercentsByPly(game: GameDetail): number[] {
  const start = game.initialEval ? whiteWinPercent(game.initialEval, game.initialFen) : 50
  const afterEachPly = game.plies.map((ply) => (ply.analysis ? whiteWinPercent(ply.analysis.evalAfter, ply.fenAfter) : 50))
  return [start, ...afterEachPly]
}

// "+1.4", "-0.6", "M3", "-M2", or "1-0" / "0-1" when the position is checkmate.
export function formatEvaluation(evaluation: Evaluation, fen: string): string {
  if (evaluation.mate === null) {
    const pawns = (evaluation.cp ?? 0) / 100
    return pawns > 0 ? `+${pawns.toFixed(1)}` : pawns.toFixed(1)
  }
  if (evaluation.mate > 0) {
    return `M${evaluation.mate}`
  }
  if (evaluation.mate < 0) {
    return `-M${-evaluation.mate}`
  }
  return sideToMove(fen) === 'white' ? '0-1' : '1-0'
}

function sideToMove(fen: string): Color {
  return fen.split(' ')[1] === 'b' ? 'black' : 'white'
}

// The marks chess players write after a move.
export const labelMarkers: Partial<Record<MoveLabel, string>> = {
  inaccuracy: '?!',
  mistake: '?',
  blunder: '??',
}

export function isMistakeOrBlunder(ply: Ply): boolean {
  const label = ply.analysis?.label
  return label === 'mistake' || label === 'blunder'
}

export function isBadMove(ply: Ply): boolean {
  return ply.analysis?.label === 'inaccuracy' || isMistakeOrBlunder(ply)
}

// ["Nf3", "Nc6", "O-O"] played from ply 14 (Black's 7th) -> "7... Nf3 8. Nc6 O-O"
export function formatLine(moves: string[], firstPly: number): string {
  const parts: string[] = []
  moves.forEach((san, index) => {
    const ply = firstPly + index
    const moveNumber = Math.ceil(ply / 2)
    const isWhiteMove = ply % 2 === 1
    if (isWhiteMove) {
      parts.push(`${moveNumber}. ${san}`)
    } else if (index === 0) {
      parts.push(`${moveNumber}... ${san}`)
    } else {
      parts.push(san)
    }
  })
  return parts.join(' ')
}

// 62.1 -> "62%"
export function formatPercent(percent: number): string {
  return `${Math.round(percent)}%`
}
