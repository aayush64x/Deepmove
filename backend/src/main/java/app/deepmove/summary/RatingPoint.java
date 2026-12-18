package app.deepmove.summary;

import java.time.Instant;

// The player's rating in one game.
public record RatingPoint(Instant playedAt, int rating) {
}
