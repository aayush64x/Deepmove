# Openings contract

What the player plays in the first 10 moves of their games and how those games go, separately for
White and Black. Built only from the player's own imported games and the stored analysis; no outside
opening data yet (see docs/PRD.md section 13, "Opening explorer").

## Opening family

Chess.com opening names are very specific ("Caro Kann Defense 2.Nf3 d5 3.d3"), so most names are
played once. Every game also gets an `opening_family`, set at import from the opening name and
backfilled for existing games by migration V7:

1. The name up to and including the first word that is one of `Opening`, `Defense`, `Defence`,
   `Game`, `Gambit`, `Attack`, `System`:
   "Caro Kann Defense Advance Variation" → "Caro Kann Defense",
   "Queens Pawn Opening Accelerated London System 2...Nc6" → "Queens Pawn Opening",
   "Indian Game 2.Bf4" → "Indian Game".
2. Otherwise the name up to the first word with a digit in it: "Ruy Lopez 3...a6" → "Ruy Lopez".
3. Otherwise the whole name. No opening name gives no family.

The full name stays in `openingName` on the games list and the review page. `GET /api/games` also
returns `openingFamily`. Insights' `byOpening` groups by family (see insights.md).

## GET /api/openings/tree?color=white&moves=e4,e5

`color` is `white` or `black` (required): only games where the player had that color count.
`moves` is the line so far, in SAN, comma separated (optional; empty or missing = the start
position). The tree covers moves 1–10 (plies 1–20), so `moves` may hold at most 20 moves.

```json
{
  "color": "white",
  "moves": ["e4", "e5"],
  "fen": "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2",
  "games": 6,
  "playerToMove": true,
  "nextMoves": [
    { "san": "Nf3", "games": 4, "wins": 2, "losses": 1, "draws": 1, "winRate": 50.0,
      "analyzedGames": 3, "averageWinLossPerMove": 3.4, "bestMoveRate": 66.7 },
    { "san": "Bc4", "games": 2, "...": "..." }
  ]
}
```

- `fen`: the position after `moves` (the start position when `moves` is empty). `null` when no
  game reached it.
- `games`: how many of the player's games with this color reached the position.
- `playerToMove`: whether the next move is the player's (White after an even number of moves).
- `nextMoves`: each move played next in those games, most games first, then by SAN. Empty when no
  game reached the position, when every game ended there, or after 20 moves.
  - `games`, `wins`, `losses`, `draws`, `winRate`: the games that went on with this move, results
    from the player's side. `winRate` = wins / games × 100.
  - `analyzedGames`: how many of them have a current analysis (the game's analysis config and the
    current classifier version, as on Insights).
  - `averageWinLossPerMove`: average win % the player lost per own move in moves 1–10 of those
    analyzed games (the whole opening, not only this position).
  - `bestMoveRate`: only when `playerToMove`; the share of the analyzed games where this move was
    the engine's best move in this position (`position_evals.best_uci` of the position before it),
    × 100. `null` when it is the opponent's move or no game is analyzed.
- Decimals are rounded to one place (half up); a number with nothing to average is `null`.

Errors (`{ "error", "message" }`, status 400):

- `invalid_color`: `color` is missing or not `white` / `black`.
- `invalid_moves`: more than 20 moves.

## GET /api/games filters

`GET /api/games` takes three optional filters, combined with AND; `totalGames` counts the filtered
games:

- `color=white|black`: the player's color.
- `moves=e4,e5`: games whose first moves are exactly these (SAN, comma separated).
- `openingFamily=Caro Kann Defense`: games of this opening family.

## Frontend

- `/openings` page in the nav: a White / Black toggle, a board with the current position (from the
  player's side), a breadcrumb of the moves so far (click a move to go back; "Start" goes to the
  start position), and a table of next moves; clicking a row goes one move deeper.
- The line and the color are kept in the URL (`/openings?color=white&moves=e4,e5`) so the back
  button and links work.
- A link "See the N games" opens the games list filtered by `color` and `moves`.
- Insights opening rows link to the games list filtered by `openingFamily`.
