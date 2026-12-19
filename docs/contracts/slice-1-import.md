# Slice 1 contract, part 2: Import and replay

Only standard chess (`rules = "chess"`, `deepmove.import.rules` in `application.yml`) in one of the
current player's time classes is imported (players.md). This slice first imported 10-minute games only.

## POST /api/sync

Starts an import in the background and returns at once.

Request: `{ "mode": "latest20" }` (the only mode in this slice).

"latest20" walks the monthly archives newest first and stops once it has seen 20 matching games.
Games already in the database are skipped, so running it twice adds nothing the second time.

- `202` with the status body below (`running: true`).
- `400` `{ "error": "username_required", "message": "Set your Chess.com username first." }`
- `409` `{ "error": "sync_running", "message": "An import is already running." }`

## GET /api/sync/status

```json
{
  "running": false,
  "gamesAdded": 20,
  "gamesSkipped": 0,
  "startedAt": "2026-12-18T20:10:00Z",
  "finishedAt": "2026-12-18T20:10:09Z",
  "error": null
}
```

All fields except `running` are `null` before the first import. `error` is a message the UI can show.
When an import finishes without error, `users.last_synced_at` is set, so `GET /api/profile` shows it.

## GET /api/games?page=0&size=50

Newest first.

```json
{
  "games": [
    {
      "id": 12,
      "playedAt": "2026-12-17T18:42:10Z",
      "url": "https://www.chess.com/game/live/123456789",
      "playerColor": "white",
      "playerUsername": "Hikaru",
      "playerRating": 512,
      "opponentUsername": "someone",
      "opponentRating": 530,
      "result": "loss",
      "resultReason": "resigned",
      "timeControl": "600",
      "eco": "C50",
      "openingName": "Italian Game",
      "plyCount": 57,
      "analysisStatus": "not_analyzed"
    }
  ],
  "page": 0,
  "size": 50,
  "totalGames": 20
}
```

- `playerColor`: `"white"` or `"black"`.
- `result`: `"win"`, `"loss"` or `"draw"`, from the player's side. `resultReason` is Chess.com's raw code for the player (`win`, `checkmated`, `resigned`, `timeout`, `agreed`, `repetition`, `stalemate`, `insufficient`, `50move`, `timevsinsufficient`, `abandoned`). When the player won, `resultReason` is the opponent's code (for example `resigned`), which says how the game ended.
- `openingName` comes from the last part of the PGN's `ECOUrl` header, dashes turned into spaces; `null` if missing.
- `analysisStatus` is always `"not_analyzed"` in this slice.

## GET /api/games/{id}

The list fields above, plus the moves:

```json
{
  "id": 12,
  "...": "all fields from the list item",
  "initialFen": "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
  "plies": [
    { "ply": 1, "color": "white", "san": "e4", "uci": "e2e4", "fenAfter": "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1", "clockMs": 598200 }
  ]
}
```

- `ply` starts at 1. The position before ply 1 is `initialFen`.
- `uci` is from-square + to-square (+ promotion letter), so the UI can highlight the last move.
- `clockMs` is the clock after the move from the PGN `%clk` comment, or `null`.
- `404` `{ "error": "game_not_found", "message": "Game 12 does not exist." }`
