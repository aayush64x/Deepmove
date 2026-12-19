package app.deepmove.practice;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import app.deepmove.weaknesses.MoveMotif;

// One item of GET /api/practice/positions: a position before one of the player's mistakes or blunders.
// There is deliberately no bestUci: the list must not give the answer away (POST /check reveals it).
// `motifs`: tactical motifs of the mistake (docs/contracts/weaknesses.md), empty when none.
// `reviewStatus` and `dueOn`: its review schedule (docs/contracts/training.md); dueOn is null for "new".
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
        List<MoveMotif> motifs,
        String reviewStatus,
        LocalDate dueOn) {

    PracticePosition withMotifs(List<MoveMotif> newMotifs) {
        return new PracticePosition(gameId, ply, fenBefore, playerColor, playedSan, label, winLoss, bestSan, playedAt,
                opponentUsername, newMotifs, reviewStatus, dueOn);
    }

    PracticePosition withReview(PracticeSchedule.Review review) {
        return new PracticePosition(gameId, ply, fenBefore, playerColor, playedSan, label, winLoss, bestSan, playedAt,
                opponentUsername, motifs, review.status(), review.dueOn());
    }
}
