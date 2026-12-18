package app.deepmove.summary;

import java.util.List;

// Body of GET /api/summary (docs/contracts/slice-3.md).
public record SummaryResponse(
        WinLossRecord record,
        int gamesAnalyzed,
        MistakeRates allGames,
        MistakeRates last10,
        List<BiggestBlunder> biggestBlunders,
        List<RatingPoint> ratingHistory) {
}
