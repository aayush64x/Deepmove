package app.deepmove.engine;

// An engine evaluation from WHITE's point of view. Exactly one of the two fields is set.
//   cp:   centipawns, positive = White is better.
//   mate: moves to mate, positive = White mates, negative = Black mates.
//         0 means the side to move is checkmated (the side that just moved delivered mate).
public record Eval(Integer cp, Integer mate) {

    public static Eval ofCentipawns(int cp) {
        return new Eval(cp, null);
    }

    public static Eval ofMate(int mate) {
        return new Eval(null, mate);
    }

    // UCI engines report the score from the point of view of the side to move.
    // We store everything from White's point of view, so a score reported while Black is to move is negated.
    // "mate 0" (side to move is checkmated) stays 0: its meaning depends on who is to move, not on a sign.
    public static Eval fromSideToMove(Integer cp, Integer mate, boolean whiteToMove) {
        int sign = whiteToMove ? 1 : -1;
        if (mate != null) {
            return ofMate(sign * mate);
        }
        if (cp == null) {
            throw new IllegalArgumentException("A score needs cp or mate");
        }
        return ofCentipawns(sign * cp);
    }
}
