package app.deepmove.classification;

import java.util.ArrayList;
import java.util.List;

import app.deepmove.engine.Eval;

// Labels every move of a game from the engine's evals (rules in docs/contracts/slice-2.md).
// A pure function: no database, no Spring, so the rules are easy to test and to change.
//
// Evals come in from WHITE's point of view. Everything below is turned to the MOVER's point of view
// first, because "how much did this move cost the player who made it" is the question we answer.
public class MoveClassifier {

    public static final String BEST = "best";
    public static final String GOOD = "good";
    public static final String INACCURACY = "inaccuracy";
    public static final String MISTAKE = "mistake";
    public static final String BLUNDER = "blunder";

    public static final String MISSED_MATE = "missed_mate";
    public static final String MISSED_WIN = "missed_win";

    // Centipawns beyond this count as this much: the win % curve is flat there anyway.
    private static final int CP_CLAMP = 1000;
    // Slope of the centipawn -> win % curve (same curve Lichess uses).
    private static final double WIN_CURVE_SLOPE = 0.00368208;

    private final ClassifierSettings settings;

    public MoveClassifier(ClassifierSettings settings) {
        this.settings = settings;
    }

    // `plies` must be in game order. Returns one classification per ply, in the same order.
    public List<MoveClassification> classify(List<ClassifierPly> plies) {
        List<MoveClassification> results = new ArrayList<>();
        MoveClassification previous = null;
        for (ClassifierPly ply : plies) {
            MoveClassification result = classifyMove(ply, previous);
            results.add(result);
            previous = result;
        }
        return results;
    }

    // `previous` is the opponent's move just before this one (null for the first move).
    private MoveClassification classifyMove(ClassifierPly ply, MoveClassification previous) {
        boolean playedBest = ply.bestUci() != null && ply.bestUci().equals(ply.playedUci());

        // The mover is to move in the position before, and not in the position after.
        double winBefore = roundToOneDecimal(winPercentForMover(ply.evalBefore(), ply.moverIsWhite(), true));
        double winAfter = roundToOneDecimal(winPercentForMover(ply.evalAfter(), ply.moverIsWhite(), false));

        // Rule 2: playing the engine's move never costs anything, even if a deeper search
        // of the next position came out a little lower.
        double winLoss = playedBest ? 0 : roundToOneDecimal(Math.max(0, winBefore - winAfter));

        // Rule 3.
        String label = labelForLoss(winLoss, playedBest);

        // Rule 5: in a position that was already won (or lost) and still is, don't shout about it.
        boolean bothWon = winBefore > settings.decided() && winAfter > settings.decided();
        boolean bothLost = winBefore < 100 - settings.decided() && winAfter < 100 - settings.decided();
        if ((bothWon || bothLost) && rank(label) > rank(INACCURACY)) {
            label = INACCURACY;
        }

        boolean mateForMoverBefore = hasMateFor(ply.evalBefore(), ply.moverIsWhite(), true);
        boolean mateForMoverAfter = hasMateFor(ply.evalAfter(), ply.moverIsWhite(), false);
        // In the position after, the opponent is the side to move.
        boolean mateAgainstMoverAfter = hasMateFor(ply.evalAfter(), !ply.moverIsWhite(), true);

        // Rule 4: turning your own forced mate into the opponent's forced mate is always a blunder.
        if (mateForMoverBefore && mateAgainstMoverAfter) {
            label = BLUNDER;
        }

        List<String> flags = new ArrayList<>();
        // Rule 6.
        if (mateForMoverBefore && !mateForMoverAfter) {
            flags.add(MISSED_MATE);
        }
        // Rule 7: the opponent just made a big mistake and this move gave at least half of it back.
        if (previous != null
                && rank(previous.label()) >= rank(MISTAKE)
                && rank(label) >= rank(INACCURACY)
                && winLoss >= 0.5 * previous.winLoss()) {
            flags.add(MISSED_WIN);
        }

        return new MoveClassification(ply.ply(), winBefore, winAfter, winLoss, label, flags);
    }

    private String labelForLoss(double winLoss, boolean playedBest) {
        if (playedBest || winLoss == 0) {
            return BEST;
        }
        if (winLoss < settings.inaccuracy()) {
            return GOOD;
        }
        if (winLoss < settings.mistake()) {
            return INACCURACY;
        }
        if (winLoss < settings.blunder()) {
            return MISTAKE;
        }
        return BLUNDER;
    }

    // Rule 1. `moverIsSideToMove` tells us how to read "mate 0" (the side to move is checkmated):
    // in the position after the mover's move, mate 0 means the mover delivered checkmate.
    // Public because practice (PracticeJudge) judges a try with the same curve.
    public static double winPercentForMover(Eval eval, boolean moverIsWhite, boolean moverIsSideToMove) {
        if (eval.mate() != null) {
            return hasMateFor(eval, moverIsWhite, moverIsSideToMove) ? 100 : 0;
        }
        int cpForMover = moverIsWhite ? eval.cp() : -eval.cp();
        int clamped = Math.max(-CP_CLAMP, Math.min(CP_CLAMP, cpForMover));
        return 50 + 50 * (2 / (1 + Math.exp(-WIN_CURVE_SLOPE * clamped)) - 1);
    }

    // Does `side` (white if sideIsWhite) have a forced mate, or has it already mated, in this position?
    // `sideIsSideToMove` is only needed for "mate 0", which has no sign.
    static boolean hasMateFor(Eval eval, boolean sideIsWhite, boolean sideIsSideToMove) {
        if (eval.mate() == null) {
            return false;
        }
        if (eval.mate() == 0) {
            // The side to move is checkmated, so the other side has won.
            return !sideIsSideToMove;
        }
        boolean whiteMates = eval.mate() > 0;
        return whiteMates == sideIsWhite;
    }

    private static int rank(String label) {
        return switch (label) {
            case BEST -> 0;
            case GOOD -> 1;
            case INACCURACY -> 2;
            case MISTAKE -> 3;
            case BLUNDER -> 4;
            default -> throw new IllegalArgumentException("Unknown label " + label);
        };
    }

    private static double roundToOneDecimal(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
