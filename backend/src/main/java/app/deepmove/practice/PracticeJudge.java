package app.deepmove.practice;

import app.deepmove.classification.MoveClassifier;
import app.deepmove.engine.Eval;

// Judges a try that is not the engine's best move (rules in docs/contracts/practice.md).
// A pure function, like MoveClassifier, so the math is tested without Stockfish.
public final class PracticeJudge {

    public static final String BEST = "best";
    public static final String GOOD = "good";
    public static final String MISS = "miss";

    public record Verdict(String result, double winLoss) {
    }

    private PracticeJudge() {
    }

    // `winBefore`: the player's win % before the try (stored, already rounded).
    // `evalAfter`: the position after the try, from WHITE's point of view. The player is not the side
    // to move there, so "mate 0" means the try delivered checkmate.
    // `inaccuracy`: the classifier's threshold; losing less than this is still a good move.
    public static Verdict judge(double winBefore, Eval evalAfter, boolean playerIsWhite, double inaccuracy) {
        // Rounded the same way the classifier rounds, so a try and the game's move compare fairly.
        double winAfter = roundToOneDecimal(MoveClassifier.winPercentForMover(evalAfter, playerIsWhite, false));
        double winLoss = roundToOneDecimal(Math.max(0, winBefore - winAfter));
        String result = winLoss < inaccuracy ? GOOD : MISS;
        return new Verdict(result, winLoss);
    }

    private static double roundToOneDecimal(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
