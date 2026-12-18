# Slice 3 contract: Sync and summary

## POST /api/sync with mode "incremental"

Request: `{ "mode": "incremental" }`. `"latest20"` still works as before.

- Fetches the archive list, then only the newest archive month already seen plus any newer months.
- Sends `If-None-Match` (stored `ETag`) and `If-Modified-Since` (stored `Last-Modified`) per month; `304` means nothing new in that month.
- Imports every matching game in those months (no cap of 20). Existing games are skipped as before.
- If no month has been fetched yet, it behaves like `"latest20"`.
- Every fetched month's `ETag`, `Last-Modified` and fetch time are stored in a new `sync_state` table (one row per archive URL).
- Status body is unchanged (`gamesAdded`, `gamesSkipped`, ...).

## Auto-analysis

Setting `deepmove.import.auto-analyze` (default `true`): every game added by any sync is queued for analysis right away.

## Retry failed analysis

`POST /api/games/{id}/analysis` already queues a `failed` game again. No new endpoint.

## GET /api/summary

```json
{
  "record": { "wins": 9, "losses": 10, "draws": 1 },
  "gamesAnalyzed": 20,
  "allGames": {
    "games": 20,
    "averageWinLossPerMove": 6.4,
    "blundersPerGame": 1.8,
    "mistakesPerGame": 1.2,
    "inaccuraciesPerGame": 2.1
  },
  "last10": {
    "games": 10,
    "averageWinLossPerMove": 5.9,
    "blundersPerGame": 1.5,
    "mistakesPerGame": 1.1,
    "inaccuraciesPerGame": 2.0
  },
  "biggestBlunders": [
    {
      "gameId": 12,
      "ply": 23,
      "san": "Qxb7",
      "bestSan": "Nf3",
      "winLoss": 71.2,
      "playedAt": "2026-12-17T18:42:10Z",
      "opponentUsername": "someone"
    }
  ],
  "ratingHistory": [
    { "playedAt": "2026-11-02T19:00:00Z", "rating": 488 }
  ]
}
```

- `record` counts all imported games.
- `allGames` and `last10` use analyzed games only, player's moves only, so more games never look worse by themselves. `last10` = the 10 most recently played analyzed games. Values rounded to one decimal. When there are no analyzed games, both have `games: 0` and the other fields `null`.
- `biggestBlunders`: the player's 10 largest `winLoss` moves labelled `blunder`, largest first.
- `ratingHistory`: the player's rating in every imported game, oldest first.

## Review deep link

The frontend route `/games/:id?ply=23` opens the review with ply 23 selected.
