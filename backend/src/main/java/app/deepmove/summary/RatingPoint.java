package app.deepmove.summary;

import java.time.Instant;

// The player's rating in one game. Chess.com keeps a separate rating per time class.
public record RatingPoint(Instant playedAt, int rating, String timeClass) {
}
