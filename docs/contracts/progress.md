# Progress contract: improvement over time on the Summary page

So the player can see whether they are getting better. Uses only stored games, analysis and
practice tries.

## `progress` in GET /api/summary

`GET /api/summary` (slice-3.md) gets one more field:

```json
{
  "...": "...",
  "progress": [
    {
      "fromGame": 1,
      "toGame": 10,
      "firstPlayedAt": "2026-12-01T18:00:00Z",
      "lastPlayedAt": "2026-12-08T20:50:01Z",
      "games": 10,
      "winRate": 40.0,
      "analyzedGames": 10,
      "blundersPerGame": 1.8,
      "averageWinLossPerMove": 6.4,
      "practiceTries": 12,
      "practiceAccuracy": 58.3
    }
  ]
}
```

- All imported games, oldest first, cut into blocks of 10 (`fromGame`/`toGame` count from 1). The
  last block can be shorter. Empty list when there are no games.
- `winRate`: wins / games x 100 over the block's games.
- `blundersPerGame` and `averageWinLossPerMove`: as in `allGames`, over the block's analyzed games;
  `null` when none of them is analyzed.
- `practiceTries` and `practiceAccuracy`: practice made while those games were being played, i.e.
  from the block's first game up to the next block's first game (the last block: up to now).
  Only the first try of a day on a position counts, as in the review schedule (training.md).
  `practiceAccuracy` = `best` or `good` tries / tries x 100; `null` when there are no tries.
- All numbers rounded to one decimal.

## Frontend

A "Progress" section on the Summary page: a table with a row per block, and a small line per
metric so the trend is visible at a glance.
