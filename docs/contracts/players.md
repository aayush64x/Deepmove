# Players contract: Deepmove for any player

Anyone can run Deepmove with their own Chess.com username. There are no accounts and no login:
the app shows one player at a time, the **current player**.

- Every Chess.com username is its own row in `users`, with its own settings.
- The current player is the one picked last on the setup page (newest `users.selected_at`).
- Every page reads only the current player's games, practice tries, drill sessions and Today plan.
  Switching to another username keeps the old player's data; picking that username again brings it back.
- Games are unique per player: `(user_id, source, source_game_id)`, so two players of this app can
  both have the same Chess.com game.

## Settings

| Setting       | Column         | Default   | Used for                                                    |
|---------------|----------------|-----------|-------------------------------------------------------------|
| `timeClasses` | `time_classes` | `[rapid]` | Which Chess.com time classes are imported (`bullet`, `blitz`, `rapid`, `daily`). Only standard chess (`rules = "chess"`) is imported. |
| `ratingGoal`  | `rating_goal`  | null      | The goal line on the Summary page's rating chart. Null: no goal. |
| `timeZone`    | `time_zone`    | `UTC`     | "Today", the streak, practice review days and time of day on the Insights page. The setup page sends the browser's zone. |

Changing `timeClasses` affects later imports only. An incremental sync does not go back to older
months, so use "Import latest 20" to pull older games of a newly added time class.

The rating chart shows the time class the player has the most rated games in (Chess.com rates each
time class apart); every rating point carries its `timeClass`.

## GET /api/profile

```json
{
  "chesscomUsername": "Hikaru",
  "lastSyncedAt": "2026-12-19T20:00:00Z",
  "timeClasses": ["blitz", "rapid"],
  "ratingGoal": 1200,
  "timeZone": "Europe/Paris"
}
```

Before any username is saved: `chesscomUsername`, `lastSyncedAt` and `ratingGoal` are null and the
other fields hold the defaults.

## PUT /api/profile

Request: the same fields without `lastSyncedAt`. Only `chesscomUsername` is required; a missing
setting takes its default. The username is checked with Chess.com and saved in Chess.com's spelling.
Saving makes that player current. Answers the saved profile.

| Status | `error`                | When                                                   |
|--------|------------------------|--------------------------------------------------------|
| 400    | `username_required`    | Blank username.                                        |
| 400    | `invalid_time_classes` | An empty list, or a value that is not a time class.    |
| 400    | `invalid_rating_goal`  | Not between 100 and 3500.                              |
| 404    | `username_not_found`   | Chess.com has no such player.                          |
| 502    | `chesscom_unavailable` | Chess.com could not be reached.                        |

An unknown `timeZone` is saved as `UTC` instead of failing.

## Core puzzle themes by rating

The Puzzles page and the Today plan suggest core themes for the player's latest rating:
under 1200 (or no rating yet) hanging piece, fork, mate in 1; 1200 to 1799 fork, pin, mate in 2;
1800 and up discovered attack, skewer, defensive move.
