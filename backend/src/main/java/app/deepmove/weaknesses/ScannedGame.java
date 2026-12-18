package app.deepmove.weaknesses;

import java.time.Instant;

// A game scanned with the current detector, newest first in the weakness profile.
record ScannedGame(long gameId, Instant playedAt) {
}
