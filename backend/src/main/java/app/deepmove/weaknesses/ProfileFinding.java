package app.deepmove.weaknesses;

import java.time.Instant;

// A finding with the move and game facts the weakness profile shows.
// `san`, `color` and `label` are the player's move; `winLoss` is what it cost (win % points).
record ProfileFinding(
        long gameId,
        int ply,
        String motif,
        String confidence,
        String detail,
        String san,
        String color,
        String label,
        double winLoss,
        Instant playedAt,
        String opponentUsername) {
}
