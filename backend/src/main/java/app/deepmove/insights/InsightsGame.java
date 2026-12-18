package app.deepmove.insights;

import java.time.Instant;

// One imported game as the insights need it. The last four fields come from the game's current
// analysis (player's moves only); `analyzed` is false and they are 0 when there is none.
record InsightsGame(
        String playerColor,
        String result,
        String resultReason,
        String openingFamily,
        Instant playedAt,
        boolean analyzed,
        int playerMoves,
        double totalWinLoss,
        int blunders) {
}
