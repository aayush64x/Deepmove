# Insights contract

Where the player wins, loses and makes mistakes: by color, opening, game phase, time of day and how
games end. Built only from imported games and the stored analysis; nothing new is stored.

## GET /api/insights

```json
{
  "gamesTotal": 20,
  "gamesAnalyzed": 18,
  "timeZone": "America/Chicago",
  "byColor": [
    { "color": "white", "games": 10, "wins": 5, "losses": 4, "draws": 1, "winRate": 50.0,
      "analyzedGames": 9, "blundersPerGame": 1.2 },
    { "color": "black", "...": "..." }
  ],
  "byOpening": [
    { "opening": "Caro Kann Defense", "games": 3, "wins": 1, "losses": 2, "draws": 0,
      "winRate": 33.3, "analyzedGames": 3, "averageWinLossPerMove": 6.1 },
    { "opening": "Other", "...": "..." }
  ],
  "byPhase": [
    { "phase": "opening", "moves": 180, "averageWinLossPerMove": 2.1, "blunders": 3, "mistakes": 5 },
    { "phase": "middlegame", "...": "..." },
    { "phase": "endgame", "...": "..." }
  ],
  "byTimeOfDay": [
    { "period": "morning", "games": 2, "wins": 1, "losses": 1, "draws": 0, "winRate": 50.0,
      "analyzedGames": 2, "blundersPerGame": 0.5 },
    { "period": "afternoon", "...": "..." },
    { "period": "evening", "...": "..." },
    { "period": "night", "...": "..." }
  ],
  "byResultReason": {
    "wins":   [ { "reason": "checkmated", "games": 4 } ],
    "losses": [ { "reason": "resigned", "games": 6 } ],
    "draws":  [ { "reason": "stalemate", "games": 1 } ]
  }
}
```

Which data counts:

- `games`, `wins`, `losses`, `draws`, `winRate` and `byResultReason` count every imported game.
- Mistake numbers (`blundersPerGame`, `averageWinLossPerMove`, `byPhase`) use analyzed games only
  (the game's current analysis config and the current classifier version, as in `GET /api/summary`)
  and the player's own moves only. `analyzedGames` says how many games they come from.
- `winRate` = wins / games × 100. Draws are not wins.
- All decimals are rounded to one place (half up). A number with nothing to average (0 games, 0
  analyzed games, 0 moves) is `null`.

Sections:

- `byColor`: always `white` then `black`, also with 0 games.
- `byOpening`: grouped by `games.opening_family` (see openings.md: "Caro Kann Defense", not
  "Caro Kann Defense 2.Nf3 d5 3.d3"). Families with fewer than 2 games, and games without an opening
  name, are grouped under `"Other"`. Sorted by games played (most first, then by name);
  `"Other"` is always last and is left out when empty. `averageWinLossPerMove` = average win % lost
  per player move over the group's analyzed games.
- `byPhase`: always `opening`, `middlegame`, `endgame`. A move's phase:
  - `opening`: moves 1–10 (plies 1–20);
  - `endgame`: after that, when in the position before the move (`moves.fen_before`) each side has at
    most 13 points of non-pawn material (knight and bishop 3, rook 5, queen 9);
  - `middlegame`: everything else.
  `blunders` and `mistakes` are counts of the player's moves with that label.
- `byTimeOfDay`: always `morning` (6:00–11:59), `afternoon` (12:00–17:59), `evening` (18:00–23:59),
  `night` (0:00–5:59), by the hour `games.played_at` falls in, in the time zone setting
  `deepmove.insights.time-zone` (default `America/Chicago`). `played_at` is when the game ended.
  `timeZone` echoes the setting.
- `byResultReason`: Chess.com result codes (`games.result_reason`, e.g. `resigned`, `checkmated`,
  `timeout`, `abandoned`). For wins the code is how the opponent lost; for losses, how the player
  lost. Most games first, then by reason. A missing code is `"unknown"`.

Empty database: `gamesTotal` and `gamesAnalyzed` 0, the fixed rows with zeros and nulls, an empty
`byOpening`, and empty `byResultReason` lists.

## Frontend

- `/insights` page in the nav. One section per group, each with a one-line takeaway computed from the
  numbers (for example "Most of your blunders happen in the middlegame"), a table and small bars.
- Empty states when no games are imported or none is analyzed yet.
- Opening rows link to the games list filtered by `openingFamily` (see openings.md); "Other" does not.
