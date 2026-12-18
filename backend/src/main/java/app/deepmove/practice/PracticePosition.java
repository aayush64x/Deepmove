package app.deepmove.practice;

import java.time.Instant;

// One item of GET /api/practice/positions: a position before one of the player's mistakes or blunders.
// There is deliberately no bestUci: the list must not give the answer away (POST /check reveals it).
public record PracticePosition(
        long gameId,
        int ply,
        String fenBefore,
        String playerColor,
        String playedSan,
        String label,
        double winLoss,
        String bestSan,
        Instant playedAt,
        String opponentUsername) {
}
