package app.deepmove.weaknesses;

import java.util.ArrayList;
import java.util.List;

// A chess position read from a FEN, answering the questions the motif detector asks:
// what is on a square, which squares a piece attacks, who defends a square, how much material a side has.
// Playing moves is left to the chess library (MotifDetector), which knows castling, en passant and promotion.
//
// Squares are numbered 0..63: a1 = 0, b1 = 1, ..., h1 = 7, a2 = 8, ..., h8 = 63.
// Pieces are FEN letters: upper case White, lower case Black, EMPTY for an empty square.
final class Position {

    static final char EMPTY = '.';

    private static final int[][] KNIGHT_STEPS = {{1, 2}, {2, 1}, {2, -1}, {1, -2}, {-1, -2}, {-2, -1}, {-2, 1}, {-1, 2}};
    private static final int[][] KING_STEPS = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
    static final int[][] DIAGONALS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    static final int[][] STRAIGHTS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private final char[] squares = new char[64];

    private Position() {
    }

    // Only the piece placement (the first field of the FEN) is read.
    static Position fromFen(String fen) {
        Position position = new Position();
        String[] ranks = fen.trim().split(" ")[0].split("/");
        for (int row = 0; row < 8; row++) {
            int rank = 7 - row;   // the FEN starts with rank 8
            int file = 0;
            for (char symbol : ranks[row].toCharArray()) {
                if (Character.isDigit(symbol)) {
                    for (int i = 0; i < symbol - '0'; i++) {
                        position.squares[rank * 8 + file++] = EMPTY;
                    }
                } else {
                    position.squares[rank * 8 + file++] = symbol;
                }
            }
        }
        return position;
    }

    char pieceAt(int square) {
        return squares[square];
    }

    boolean isEmpty(int square) {
        return squares[square] == EMPTY;
    }

    // True for a White piece on the square; false for a Black piece. Only ask for an occupied square.
    boolean isWhite(int square) {
        return Character.isUpperCase(squares[square]);
    }

    boolean belongsTo(int square, boolean white) {
        return !isEmpty(square) && isWhite(square) == white;
    }

    // Lower case letter of the piece on the square: 'p', 'n', 'b', 'r', 'q' or 'k'.
    char typeAt(int square) {
        return Character.toLowerCase(squares[square]);
    }

    // The squares the piece on `from` attacks (a square holding a piece of its own side is "defended").
    List<Integer> attackedSquares(int from) {
        List<Integer> attacked = new ArrayList<>();
        switch (typeAt(from)) {
            case 'p' -> {
                int forward = isWhite(from) ? 1 : -1;
                addStep(from, -1, forward, attacked);
                addStep(from, 1, forward, attacked);
            }
            case 'n' -> {
                for (int[] step : KNIGHT_STEPS) {
                    addStep(from, step[0], step[1], attacked);
                }
            }
            case 'k' -> {
                for (int[] step : KING_STEPS) {
                    addStep(from, step[0], step[1], attacked);
                }
            }
            case 'b' -> addRays(from, DIAGONALS, attacked);
            case 'r' -> addRays(from, STRAIGHTS, attacked);
            case 'q' -> {
                addRays(from, DIAGONALS, attacked);
                addRays(from, STRAIGHTS, attacked);
            }
            default -> {
            }
        }
        return attacked;
    }

    // The squares of the pieces of side `white` that attack `square`.
    List<Integer> attackersOf(int square, boolean white) {
        List<Integer> attackers = new ArrayList<>();
        for (int from = 0; from < 64; from++) {
            if (belongsTo(from, white) && attackedSquares(from).contains(square)) {
                attackers.add(from);
            }
        }
        return attackers;
    }

    // The piece on `square` is defended when another piece of its own side attacks the square.
    boolean isDefended(int square) {
        return !attackersOf(square, isWhite(square)).isEmpty();
    }

    // Sum of piece values of one side (kings count 0).
    int material(boolean white) {
        int total = 0;
        for (int square = 0; square < 64; square++) {
            if (belongsTo(square, white)) {
                total += value(typeAt(square));
            }
        }
        return total;
    }

    // Material balance from the point of view of side `white`.
    int balance(boolean white) {
        return material(white) - material(!white);
    }

    // The first occupied square from `from` in direction (fileStep, rankStep), or -1 when there is none.
    int firstPieceFrom(int from, int fileStep, int rankStep) {
        int square = step(from, fileStep, rankStep);
        while (square != -1 && isEmpty(square)) {
            square = step(square, fileStep, rankStep);
        }
        return square;
    }

    // Pawn 1, knight and bishop 3, rook 5, queen 9. The king has no material value.
    static int value(char type) {
        return switch (Character.toLowerCase(type)) {
            case 'p' -> 1;
            case 'n', 'b' -> 3;
            case 'r' -> 5;
            case 'q' -> 9;
            default -> 0;
        };
    }

    static String pieceName(char type) {
        return switch (Character.toLowerCase(type)) {
            case 'p' -> "pawn";
            case 'n' -> "knight";
            case 'b' -> "bishop";
            case 'r' -> "rook";
            case 'q' -> "queen";
            default -> "king";
        };
    }

    // "e4" -> 28.
    static int square(String name) {
        return (name.charAt(1) - '1') * 8 + (name.charAt(0) - 'a');
    }

    // 28 -> "e4".
    static String squareName(int square) {
        return "" + (char) ('a' + square % 8) + (char) ('1' + square / 8);
    }

    // The square one step away, or -1 when that is off the board.
    private static int step(int from, int fileStep, int rankStep) {
        int file = from % 8 + fileStep;
        int rank = from / 8 + rankStep;
        if (file < 0 || file > 7 || rank < 0 || rank > 7) {
            return -1;
        }
        return rank * 8 + file;
    }

    private static void addStep(int from, int fileStep, int rankStep, List<Integer> attacked) {
        int target = step(from, fileStep, rankStep);
        if (target != -1) {
            attacked.add(target);
        }
    }

    // Slides in each direction until the edge or the first piece (which is attacked too).
    private void addRays(int from, int[][] directions, List<Integer> attacked) {
        for (int[] direction : directions) {
            int square = step(from, direction[0], direction[1]);
            while (square != -1) {
                attacked.add(square);
                if (!isEmpty(square)) {
                    break;
                }
                square = step(square, direction[0], direction[1]);
            }
        }
    }
}
