package app.deepmove.insights;

import java.util.List;

// GET /api/insights (docs/contracts/insights.md).
public record InsightsResponse(
        int gamesTotal,
        int gamesAnalyzed,
        String timeZone,
        List<ColorInsight> byColor,
        List<OpeningInsight> byOpening,
        List<PhaseInsight> byPhase,
        List<TimeOfDayInsight> byTimeOfDay,
        ResultReasons byResultReason) {

    public record ColorInsight(
            String color, int games, int wins, int losses, int draws, Double winRate,
            int analyzedGames, Double blundersPerGame) {
    }

    public record OpeningInsight(
            String opening, int games, int wins, int losses, int draws, Double winRate,
            int analyzedGames, Double averageWinLossPerMove) {
    }

    public record PhaseInsight(
            String phase, int moves, Double averageWinLossPerMove, int blunders, int mistakes) {
    }

    public record TimeOfDayInsight(
            String period, int games, int wins, int losses, int draws, Double winRate,
            int analyzedGames, Double blundersPerGame) {
    }

    public record ResultReasons(List<ReasonCount> wins, List<ReasonCount> losses, List<ReasonCount> draws) {
    }

    public record ReasonCount(String reason, int games) {
    }
}
