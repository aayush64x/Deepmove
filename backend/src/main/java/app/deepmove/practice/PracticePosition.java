package app.deepmove.practice;

import java.time.Instant;
import java.util.List;

import app.deepmove.weaknesses.MoveMotif;

// One item of GET /api/practice/positions: a position before one of the player's mistakes or blunders.
// There is deliberately no bestUci: the list must not give the answer away (POST /check reveals it).
// `motifs`: tactical motifs of the mistake (docs/contracts/weaknesses.md), empty when none.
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
        String opponentUsername,
        List<MoveMotif> motifs) {

    PracticePosition withMotifs(List<MoveMotif> newMotifs) {
        return new PracticePosition(gameId, ply, fenBefore, playerColor, playedSan, label, winLoss, bestSan, playedAt,
                opponentUsername, newMotifs);
    }
}
