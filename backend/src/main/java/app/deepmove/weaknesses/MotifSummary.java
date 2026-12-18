package app.deepmove.weaknesses;

import java.time.Instant;
import java.util.List;

// One motif of GET /api/weaknesses. See docs/contracts/weaknesses.md for what each number means.
public record MotifSummary(
        String motif,
        String status,
        int occurrences,
        int confirmed,
        int possible,
        String confidence,
        int games,
        double ratePerGame,
        double recentRatePerGame,
        Double olderRatePerGame,
        String trend,
        Double averageWinLoss,
        Instant firstSeen,
        Instant lastSeen,
        List<MotifExample> examples) {
}
