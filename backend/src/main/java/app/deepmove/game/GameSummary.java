package app.deepmove.game;

import java.time.Instant;

// One game in the games list, seen from the player's side (see docs/contracts/slice-1-import.md).
// `openingFamily` is the broad opening (docs/contracts/openings.md).
// `playerMistakes` is null until the game is analyzed (docs/contracts/slice-2.md).
public record GameSummary(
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
        PlayerMistakes playerMistakes) {
}
