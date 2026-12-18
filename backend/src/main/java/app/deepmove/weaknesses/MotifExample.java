package app.deepmove.weaknesses;

import java.time.Instant;

// A position that shows a motif, for linking to the game review (docs/contracts/weaknesses.md).
public record MotifExample(
        long gameId,
        int ply,
        int moveNumber,
        String color,
        String san,
        String label,
        String confidence,
        String detail,
        Instant playedAt,
        String opponentUsername) {
}
