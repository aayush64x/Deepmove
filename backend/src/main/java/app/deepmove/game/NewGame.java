package app.deepmove.game;

import java.time.Instant;
import java.util.List;

import app.deepmove.pgn.ParsedPly;

// Everything needed to store one imported game and its moves.
public record NewGame(
        long userId,
        String source,
        String sourceGameId,
        String url,
        String pgn,
        String playerColor,
        String whiteUsername,
        String blackUsername,
        int whiteRating,
        int blackRating,
        String playerResult,
        String resultReason,
        String timeClass,
        String timeControl,
        boolean rated,
        String eco,
        String openingName,
        Instant playedAt,
        String initialFen,
        List<ParsedPly> plies) {
}
