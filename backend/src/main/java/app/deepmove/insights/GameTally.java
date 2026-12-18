package app.deepmove.insights;

import java.math.BigDecimal;
import java.math.RoundingMode;

// Adds up a group of games: results over every game, mistakes over the analyzed ones.
class GameTally {

    int games;
    int wins;
    int losses;
    int draws;
    int analyzedGames;
    private int playerMoves;
    private double totalWinLoss;
    private int blunders;

    void add(InsightsGame game) {
        games++;
        switch (game.result()) {
            case "win" -> wins++;
            case "loss" -> losses++;
            default -> draws++;
        }
        if (game.analyzed()) {
            analyzedGames++;
            playerMoves += game.playerMoves();
            totalWinLoss += game.totalWinLoss();
            blunders += game.blunders();
        }
    }

    Double winRate() {
        return games == 0 ? null : round(100.0 * wins / games);
    }

    Double blundersPerGame() {
        return analyzedGames == 0 ? null : round((double) blunders / analyzedGames);
    }

    Double averageWinLossPerMove() {
        return playerMoves == 0 ? null : round(totalWinLoss / playerMoves);
    }

    // BigDecimal so 1.25 becomes 1.3 (half up), as people round, not 1.2 from binary floating point.
    static double round(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
