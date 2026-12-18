package app.deepmove.weaknesses;

import java.util.List;

// The motif ids (docs/contracts/weaknesses.md), in the order the contract lists them.
public final class Motifs {

    public static final String HANGING_PIECE = "hanging_piece";
    public static final String ALLOWED_FORK = "allowed_fork";
    public static final String MISSED_FORK = "missed_fork";
    public static final String MISSED_CAPTURE = "missed_capture";
    public static final String ALLOWED_MATE = "allowed_mate";
    public static final String MISSED_MATE = "missed_mate";
    public static final String ALLOWED_PIN = "allowed_pin";

    public static final List<String> ALL = List.of(
            HANGING_PIECE, ALLOWED_FORK, MISSED_FORK, MISSED_CAPTURE, ALLOWED_MATE, MISSED_MATE, ALLOWED_PIN);

    public static final String CONFIRMED = "confirmed";
    public static final String POSSIBLE = "possible";

    private Motifs() {
    }
}
