// The tactical motifs in words, shared by the Weaknesses, Review, Practice and Puzzles pages.
// See docs/contracts/weaknesses.md.
import type { MotifId } from './api/weaknesses.ts'

type MotifText = {
  name: string
  about: string
  // Why its puzzles are suggested, on the Puzzles page.
  habit: string
  // Lichess puzzle themes that train it: https://lichess.org/training/{theme}
  themes: string[]
}

export const motifs: Record<MotifId, MotifText> = {
  hanging_piece: {
    name: 'Leaving pieces hanging',
    about: 'A move left one of your pieces where the opponent could simply take it.',
    habit: 'You often leave pieces hanging',
    themes: ['hangingPiece'],
  },
  allowed_fork: {
    name: 'Walking into forks',
    about: 'A move let one enemy piece attack two of yours at once.',
    habit: 'You often walk into forks',
    themes: ['fork'],
  },
  missed_fork: {
    name: 'Missing forks',
    about: 'You had a move that attacked two pieces at once and played something else.',
    habit: 'You often miss forks',
    themes: ['fork'],
  },
  missed_capture: {
    name: 'Missing free material',
    about: 'An undefended or bigger piece was there to take and you did not take it.',
    habit: 'You often miss free material',
    themes: ['hangingPiece'],
  },
  allowed_mate: {
    name: 'Allowing checkmate',
    about: 'A move gave the opponent a forced checkmate.',
    habit: 'You often allow checkmate',
    themes: ['mateIn1', 'mateIn2'],
  },
  missed_mate: {
    name: 'Missing checkmate',
    about: 'You had a forced checkmate and let it slip.',
    habit: 'You often miss checkmate',
    themes: ['mateIn1', 'mateIn2'],
  },
  allowed_pin: {
    name: 'Walking into pins',
    about: 'A move let the opponent pin one of your pieces to your king or queen.',
    habit: 'You often walk into pins',
    themes: ['pin'],
  },
}

// In the contract's table order, for filters.
export const motifIds = Object.keys(motifs) as MotifId[]
