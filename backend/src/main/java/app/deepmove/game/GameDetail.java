package app.deepmove.game;

import java.time.Instant;
import java.util.List;

import app.deepmove.engine.Eval;

// The fields of GameSummary plus the moves. The fields are repeated on purpose
// so the JSON stays flat, as the contract shows. `initialEval` (White's point of view) is null
// until the game is analyzed. The list's playerMistakes is not part of the detail.
public record GameDetail(
        long id,
        Instant playedAt,
        String url,
        String playerColor,
        String playerUsername,
        Integer playerRating,
        String opponentUsername,
        Integer opponentRating,
        String result,
        String resultReason,
        String timeControl,
        String eco,
        String openingName,
        String openingFamily,
        int plyCount,
        String analysisStatus,
        String initialFen,
        Eval initialEval,
        List<GamePly> plies) {

    public static GameDetail of(GameSummary summary, String initialFen, Eval initialEval, List<GamePly> plies) {
        return new GameDetail(
                summary.id(),
                summary.playedAt(),
                summary.url(),
                summary.playerColor(),
                summary.playerUsername(),
                summary.playerRating(),
                summary.opponentUsername(),
                summary.opponentRating(),
                summary.result(),
                summary.resultReason(),
                summary.timeControl(),
                summary.eco(),
                summary.openingName(),
                summary.openingFamily(),
                summary.plyCount(),
                summary.analysisStatus(),
                initialFen,
                initialEval,
                plies);
    }
}
