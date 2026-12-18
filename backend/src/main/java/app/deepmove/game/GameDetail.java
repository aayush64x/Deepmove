package app.deepmove.game;

import java.time.Instant;
import java.util.List;

// The fields of GameSummary plus the moves. The fields are repeated on purpose
// so the JSON stays flat, as the contract shows.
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
        int plyCount,
        String analysisStatus,
        String initialFen,
        List<GamePly> plies) {

    public static GameDetail of(GameSummary summary, String initialFen, List<GamePly> plies) {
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
                summary.plyCount(),
                summary.analysisStatus(),
                initialFen,
                plies);
    }
}
