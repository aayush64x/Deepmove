package app.deepmove.summary;

import java.time.Instant;

// One imported game, for the progress blocks.
public record PlayedGame(long gameId, Instant playedAt, boolean won) {
}
