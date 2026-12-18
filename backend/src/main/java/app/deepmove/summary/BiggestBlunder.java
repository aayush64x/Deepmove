package app.deepmove.summary;

import java.time.Instant;

// One of the player's worst moves. `bestSan` is the engine's move in the position before, or null.
public record BiggestBlunder(
        long gameId,
        int ply,
        String san,
        String bestSan,
        double winLoss,
        Instant playedAt,
        String opponentUsername) {
}
