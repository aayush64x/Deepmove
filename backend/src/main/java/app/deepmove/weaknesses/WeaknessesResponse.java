package app.deepmove.weaknesses;

import java.util.List;

// GET /api/weaknesses (docs/contracts/weaknesses.md).
public record WeaknessesResponse(
        int detectorVersion,
        long gamesAnalyzed,
        int gamesScanned,
        int recentGames,
        List<MotifSummary> motifs) {
}
