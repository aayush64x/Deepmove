# Slice 1 contract: Username setup

The app has one player. The backend keeps a single row in `users`.

## GET /api/profile

Response `200`:

```json
{
  "chesscomUsername": "hikaru",
  "lastSyncedAt": null
}
```

`chesscomUsername` is `null` until a username is saved. `lastSyncedAt` is an ISO-8601 timestamp or `null` (it is filled in by Slice 2).

## PUT /api/profile

Request:

```json
{ "chesscomUsername": "Hikaru" }
```

The backend trims the name and checks it exists with `GET https://api.chess.com/pub/player/{username}` (lowercased).

- `200`: saved. Body is the same shape as `GET /api/profile`, with the username as Chess.com spells it (the `username` field of the Chess.com response).
- `400` `{ "error": "username_required", "message": "Enter your Chess.com username." }` when blank.
- `404` `{ "error": "username_not_found", "message": "No Chess.com player named Hikaru." }` when Chess.com answers 404.
- `502` `{ "error": "chesscom_unavailable", "message": "Could not reach Chess.com. Try again." }` on any other failure.

Every error body has the same two fields: `error` (a fixed code) and `message` (text the UI can show as is).
