package app.deepmove.summary;

import java.time.Instant;

// One block of 10 games in GET /api/summary's `progress` (docs/contracts/progress.md).
// The averages are null when there is nothing to average.
public record ProgressBlock(
        int fromGame,
        int toGame,
        Instant firstPlayedAt,
        Instant lastPlayedAt,
        int games,
        double winRate,
        int analyzedGames,
        Double blundersPerGame,
        Double averageWinLossPerMove,
        int practiceTries,
        Double practiceAccuracy) {
}
