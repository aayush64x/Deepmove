package app.deepmove.classification;

import org.springframework.boot.context.properties.ConfigurationProperties;

// `deepmove.classifier` in application.yml. Thresholds are win-percentage points lost by one move.
// `decided`: when the mover's win % is above this before and after the move (or below 100 - decided),
// the game is already decided and the move is labelled at most an inaccuracy.
// Bump `version` when the rules change, then call POST /api/analysis/reclassify.
@ConfigurationProperties("deepmove.classifier")
public record ClassifierSettings(
        int version,
        double inaccuracy,
        double mistake,
        double blunder,
        double decided) {
}
