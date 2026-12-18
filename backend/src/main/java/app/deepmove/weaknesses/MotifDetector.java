package app.deepmove.weaknesses;

import java.util.ArrayList;
import java.util.List;

import app.deepmove.engine.Eval;
import io.github.wolfraam.chessgame.ChessGame;
import io.github.wolfraam.chessgame.move.Move;
import io.github.wolfraam.chessgame.notation.NotationType;

// Finds tactical motifs in one of the player's mistakes or blunders (rules in docs/contracts/weaknesses.md).
// A pure function of the stored positions and engine lines: no database, no engine, so it is easy to test.
public final class MotifDetector {

    // Bump when the rules below change: games are then scanned again (see MotifScanner).
    public static final int VERSION = 1;

    // "Ends up at least 2 points down / wins at least 2 points".
    static final int MIN_MATERIAL_SWING = 2;
    // The move itself plus 4 plies of the engine line after it.
    static final int LOOK_AHEAD_PLIES = 5;
    // A mate in this many moves or fewer is one a player can be expected to see.
    static final int SHORT_MATE = 3;
    // Fork and pin targets, and captured pieces, are worth at least a knight.
    private static final int MIN_PIECE_VALUE = 3;
    // A king that forks is worth more than anything it attacks.
    private static final int KING_AS_ATTACKER = 100;

    private MotifDetector() {
    }

    // A mate is the bigger story: when the move allows (or misses) a mate, the material it loses
    // (or would have won) along the way is not counted as well.
    public static List<MotifFinding> detect(MistakeToScan mistake) {
        List<MotifFinding> mates = findMates(mistake);
        List<String> mateMotifs = mates.stream().map(MotifFinding::motif).toList();
        List<MotifFinding> findings = new ArrayList<>();
        if (!mateMotifs.contains(Motifs.ALLOWED_MATE)) {
            findings.addAll(findAllowedTactics(mistake));
        }
        if (!mateMotifs.contains(Motifs.MISSED_MATE)) {
            findings.addAll(findMissedTactics(mistake));
        }
        findings.addAll(mates);
        return findings;
    }

    // What the opponent's best reply does to the player: a fork, a capture, a pin.
    private static List<MotifFinding> findAllowedTactics(MistakeToScan mistake) {
        if (mistake.replyLine().isEmpty()) {
            return List.of();
        }
        List<String> line = new ArrayList<>();
        line.add(mistake.playedUci());
        line.addAll(mistake.replyLine());
        List<String> fens = playLine(mistake.fenBefore(), line);
        if (fens.size() < 2) {
            return List.of();
        }

        boolean player = mistake.playerIsWhite();
        int materialLost = Position.fromFen(mistake.fenBefore()).balance(player)
                - settledBalance(fens, player, player, player);
        String replyUci = mistake.replyLine().get(0);
        String replySan = san(fens.get(0), replyUci);
        int replyTo = Position.square(replyUci.substring(2, 4));
        Position afterMove = Position.fromFen(fens.get(0));
        Position afterReply = Position.fromFen(fens.get(1));

        List<MotifFinding> findings = new ArrayList<>();
        List<Integer> forked = forkTargets(afterReply, replyTo);
        if (forked.size() >= 2 && materialLost >= MIN_MATERIAL_SWING) {
            findings.add(new MotifFinding(mistake.ply(), Motifs.ALLOWED_FORK, Motifs.CONFIRMED,
                    replySan + " forks your " + pieceList(afterReply, forked)));
        } else if (afterMove.belongsTo(replyTo, player)
                && Position.value(afterMove.typeAt(replyTo)) >= MIN_PIECE_VALUE
                && materialLost >= MIN_MATERIAL_SWING) {
            char captured = afterMove.typeAt(replyTo);
            char capturer = afterMove.typeAt(Position.square(replyUci.substring(0, 2)));
            boolean clearlyHanging = !afterMove.isDefended(replyTo)
                    || Position.value(captured) > Position.value(capturer);
            String where = Position.pieceName(captured) + " on " + Position.squareName(replyTo);
            findings.add(clearlyHanging
                    ? new MotifFinding(mistake.ply(), Motifs.HANGING_PIECE, Motifs.CONFIRMED,
                            replySan + " wins your " + where)
                    : new MotifFinding(mistake.ply(), Motifs.HANGING_PIECE, Motifs.POSSIBLE,
                            replySan + " takes your " + where + " and wins material"));
        }

        String pin = describePin(afterReply, replyTo, player);
        if (pin != null) {
            findings.add(new MotifFinding(mistake.ply(), Motifs.ALLOWED_PIN, Motifs.POSSIBLE, replySan + " pins your " + pin));
        }
        return findings;
    }

    // What the player's best move would have done: a fork, or winning a piece outright.
    private static List<MotifFinding> findMissedTactics(MistakeToScan mistake) {
        if (mistake.bestLine().isEmpty() || mistake.bestLine().get(0).equals(mistake.playedUci())) {
            return List.of();
        }
        List<String> fens = playLine(mistake.fenBefore(), mistake.bestLine());
        if (fens.isEmpty()) {
            return List.of();
        }

        boolean player = mistake.playerIsWhite();
        Position before = Position.fromFen(mistake.fenBefore());
        int materialWon = settledBalance(fens, player, !player, player) - before.balance(player);
        if (materialWon < MIN_MATERIAL_SWING) {
            return List.of();
        }
        String bestUci = mistake.bestLine().get(0);
        String bestSan = san(mistake.fenBefore(), bestUci);
        int bestFrom = Position.square(bestUci.substring(0, 2));
        int bestTo = Position.square(bestUci.substring(2, 4));
        Position afterBest = Position.fromFen(fens.get(0));

        List<Integer> forked = forkTargets(afterBest, bestTo);
        if (forked.size() >= 2) {
            return List.of(new MotifFinding(mistake.ply(), Motifs.MISSED_FORK, Motifs.CONFIRMED,
                    bestSan + " would have forked the " + pieceList(afterBest, forked)));
        }
        // Taking the same piece with another piece is not missing it.
        boolean playedTakesItToo = mistake.playedUci().substring(2, 4).equals(bestUci.substring(2, 4));
        if (!playedTakesItToo && before.belongsTo(bestTo, !player)
                && Position.value(before.typeAt(bestTo)) >= MIN_PIECE_VALUE) {
            char captured = before.typeAt(bestTo);
            boolean free = !before.isDefended(bestTo)
                    || Position.value(captured) > Position.value(before.typeAt(bestFrom));
            if (free) {
                return List.of(new MotifFinding(mistake.ply(), Motifs.MISSED_CAPTURE, Motifs.CONFIRMED,
                        bestSan + " would have won the " + Position.pieceName(captured) + " on "
                                + Position.squareName(bestTo)));
            }
        }
        return List.of();
    }

    // From the engine's mate scores and the classifier's missed_mate flag.
    private static List<MotifFinding> findMates(MistakeToScan mistake) {
        boolean player = mistake.playerIsWhite();
        List<MotifFinding> findings = new ArrayList<>();
        if (matesFor(mistake.evalAfter(), !player) && !matesFor(mistake.evalBefore(), !player)) {
            int moves = Math.abs(mistake.evalAfter().mate());
            List<String> afterMove = playLine(mistake.fenBefore(), List.of(mistake.playedUci()));
            String reply = mistake.replyLine().isEmpty() || afterMove.isEmpty()
                    ? "" : " (" + san(afterMove.get(0), mistake.replyLine().get(0)) + ")";
            findings.add(new MotifFinding(mistake.ply(), Motifs.ALLOWED_MATE, mateConfidence(moves),
                    "This allows mate in " + moves + reply));
        }
        if (mistake.flags().contains("missed_mate") && mistake.evalBefore().mate() != null) {
            int moves = Math.abs(mistake.evalBefore().mate());
            String best = mistake.bestLine().isEmpty() ? "" : " with " + san(mistake.fenBefore(), mistake.bestLine().get(0));
            findings.add(new MotifFinding(mistake.ply(), Motifs.MISSED_MATE, mateConfidence(moves),
                    "You had mate in " + moves + best));
        }
        return findings;
    }

    // The pieces of the other side that the piece on `square` attacks and that make a fork worth playing:
    // the king, or a piece worth a knight or more that is undefended or worth more than the attacker.
    static List<Integer> forkTargets(Position position, int square) {
        boolean attackerIsWhite = position.isWhite(square);
        char attacker = position.typeAt(square);
        int attackerValue = attacker == 'k' ? KING_AS_ATTACKER : Position.value(attacker);
        List<Integer> targets = new ArrayList<>();
        for (int target : position.attackedSquares(square)) {
            if (!position.belongsTo(target, !attackerIsWhite)) {
                continue;
            }
            char type = position.typeAt(target);
            int value = Position.value(type);
            if (type == 'k' || (value >= MIN_PIECE_VALUE && (value > attackerValue || !position.isDefended(target)))) {
                targets.add(target);
            }
        }
        return targets;
    }

    // "knight on c6 to your king" when the bishop, rook or queen on `pinner` pins a piece of the player
    // (knight or more) to the player's king, or a bishop or rook pins one to the player's queen; null when
    // there is no such pin. A pinned piece that can take the pinner is not counted.
    static String describePin(Position position, int pinner, boolean player) {
        char type = position.typeAt(pinner);
        List<int[]> directions = new ArrayList<>();
        if (type == 'b' || type == 'q') {
            directions.addAll(List.of(Position.DIAGONALS));
        }
        if (type == 'r' || type == 'q') {
            directions.addAll(List.of(Position.STRAIGHTS));
        }
        for (int[] direction : directions) {
            int pinned = position.firstPieceFrom(pinner, direction[0], direction[1]);
            if (pinned == -1 || !position.belongsTo(pinned, player)) {
                continue;
            }
            char pinnedType = position.typeAt(pinned);
            if (pinnedType == 'k' || Position.value(pinnedType) < MIN_PIECE_VALUE
                    || position.attackedSquares(pinned).contains(pinner)) {
                continue;
            }
            int behind = position.firstPieceFrom(pinned, direction[0], direction[1]);
            if (behind == -1 || !position.belongsTo(behind, player)) {
                continue;
            }
            char behindType = position.typeAt(behind);
            boolean toKing = behindType == 'k';
            // A queen "pinning" a piece to the other queen only offers a queen trade.
            boolean toQueen = behindType == 'q' && pinnedType != 'q' && type != 'q';
            if (toKing || toQueen) {
                return Position.pieceName(pinnedType) + " on " + Position.squareName(pinned)
                        + " to your " + Position.pieceName(behindType);
            }
        }
        return null;
    }

    // The FEN after each move of `uciMoves` played from `fen`, at most LOOK_AHEAD_PLIES of them.
    // Stops at a move the board does not accept, so a bad engine line never breaks a scan.
    static List<String> playLine(String fen, List<String> uciMoves) {
        ChessGame board = new ChessGame(fen);
        List<String> fens = new ArrayList<>();
        for (String uci : uciMoves) {
            if (fens.size() >= LOOK_AHEAD_PLIES) {
                break;
            }
            Move move;
            try {
                move = Move.fromUci(uci);
            } catch (RuntimeException e) {
                break;
            }
            if (!board.isLegalMove(move)) {
                break;
            }
            board.playMove(move);
            fens.add(board.getFen());
        }
        return fens;
    }

    // The player's material balance along a line, measured right after the losing side's last answer
    // (so a recapture counts): the last position, from ply 2 on, reached by a move of `victimIsWhite`.
    // When the victim never answered, the last position of the line.
    //   fens: positions after ply 1, 2, ... of the line; the side `firstMoverIsWhite` plays ply 1.
    static int settledBalance(List<String> fens, boolean playerIsWhite, boolean victimIsWhite, boolean firstMoverIsWhite) {
        String settled = fens.get(fens.size() - 1);
        for (int i = 1; i < fens.size(); i++) {
            boolean moverIsWhite = (i % 2 == 0) == firstMoverIsWhite;
            if (moverIsWhite == victimIsWhite) {
                settled = fens.get(i);
            }
        }
        return Position.fromFen(settled).balance(playerIsWhite);
    }

    // Does side `white` have a forced mate (not yet delivered)?
    private static boolean matesFor(Eval eval, boolean white) {
        return eval.mate() != null && eval.mate() != 0 && (eval.mate() > 0) == white;
    }

    private static String mateConfidence(int moves) {
        return moves <= SHORT_MATE ? Motifs.CONFIRMED : Motifs.POSSIBLE;
    }

    // "king and rook", "king, rook and bishop".
    private static String pieceList(Position position, List<Integer> squares) {
        List<String> names = squares.stream().map(square -> Position.pieceName(position.typeAt(square))).toList();
        if (names.size() == 1) {
            return names.get(0);
        }
        return String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.get(names.size() - 1);
    }

    private static String san(String fen, String uci) {
        return new ChessGame(fen).getNotation(NotationType.SAN, Move.fromUci(uci));
    }
}
