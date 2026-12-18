package app.deepmove.classification;

import java.util.List;

// The classifier's verdict on one move. Win values are from the mover's point of view, 0 to 100, one decimal.
public record MoveClassification(
        int ply,
        double winBefore,
        double winAfter,
        double winLoss,
        String label,
        List<String> flags) {
}
