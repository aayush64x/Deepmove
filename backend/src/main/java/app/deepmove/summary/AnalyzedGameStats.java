package app.deepmove.summary;

// Totals over the player's own moves in one analyzed game. Read by SummaryRepository,
// added up by SummaryService.
public record AnalyzedGameStats(
        long gameId,
        int playerMoves,
        double totalWinLoss,
        int blunders,
        int mistakes,
        int inaccuracies) {
}
