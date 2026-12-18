package app.deepmove.insights;

// The phase of the game a move is played in (docs/contracts/insights.md).
enum GamePhase {
    OPENING, MIDDLEGAME, ENDGAME;

    // Moves 1-10 of each side.
    static final int LAST_OPENING_PLY = 20;
    // A side with at most this much non-pawn material has an endgame army.
    static final int ENDGAME_MATERIAL = 13;

    static GamePhase of(int ply, String fenBefore) {
        if (ply <= LAST_OPENING_PLY) {
            return OPENING;
        }
        int[] material = nonPawnMaterial(fenBefore);
        boolean bothSidesLight = material[0] <= ENDGAME_MATERIAL && material[1] <= ENDGAME_MATERIAL;
        return bothSidesLight ? ENDGAME : MIDDLEGAME;
    }

    // { white, black } from the piece placement field of a FEN. Knight and bishop 3, rook 5, queen 9.
    static int[] nonPawnMaterial(String fen) {
        String placement = fen.split(" ")[0];
        int white = 0;
        int black = 0;
        for (char square : placement.toCharArray()) {
            int value = switch (Character.toLowerCase(square)) {
                case 'n', 'b' -> 3;
                case 'r' -> 5;
                case 'q' -> 9;
                default -> 0;
            };
            if (Character.isUpperCase(square)) {
                white += value;
            } else {
                black += value;
            }
        }
        return new int[] { white, black };
    }

    String jsonName() {
        return name().toLowerCase();
    }
}
