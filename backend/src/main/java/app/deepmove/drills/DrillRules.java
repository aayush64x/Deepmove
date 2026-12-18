package app.deepmove.drills;

import app.deepmove.engine.Eval;
import io.github.wolfraam.chessgame.ChessGame;
import io.github.wolfraam.chessgame.result.ChessGameResult;

// The rules of a drill (docs/contracts/drills.md): when the game is over, whether the goal was
// reached, and whether the goal is still in reach. Pure functions, tested without Stockfish.
public final class DrillRules {

    public static final String SUCCESS = "success";
    public static final String FAILED = "failed";

    // The goal "win" is in reach from this many centipawns up; "draw" until this many down.
    static final int IN_REACH_CP = 150;

    private DrillRules() {
    }

    // How a finished game ended. `winner` is "white", "black" or null for a draw.
    public record Outcome(String reason, String winner, String result) {
    }

    // Null while the game goes on. `game` must hold the session's moves from the drill's FEN, so that
    // threefold repetition can be seen.
    static Outcome outcome(ChessGame game, Drill drill) {
        ChessGameResult gameResult = game.getGameResult();
        if (gameResult == null) {
            return null;
        }
        String winner = switch (gameResult.chessGameResultType) {
            case WHITE_WINS -> "white";
            case BLACK_WINS -> "black";
            case DRAW -> null;
        };
        String reason = winner != null ? "checkmate" : drawReason(gameResult);
        return new Outcome(reason, winner, goalReached(drill, winner) ? SUCCESS : FAILED);
    }

    // Goal "win": the player won. Goal "draw": the player did not lose.
    static boolean goalReached(Drill drill, String winner) {
        if (drill.goal().equals(Drill.WIN)) {
            return drill.playerColor().equals(winner);
        }
        return winner == null || drill.playerColor().equals(winner);
    }

    // `eval` is the engine's eval (White's point of view) of the position after the player's move.
    // A mate for the player keeps either goal in reach; a mate for the engine puts both out of reach.
    static boolean goalInReach(Drill drill, Eval eval) {
        int sign = drill.playerIsWhite() ? 1 : -1;
        if (eval.mate() != null) {
            return sign * eval.mate() > 0;
        }
        int playerCp = sign * eval.cp();
        return drill.goal().equals(Drill.WIN) ? playerCp >= IN_REACH_CP : playerCp > -IN_REACH_CP;
    }

    private static String drawReason(ChessGameResult gameResult) {
        if (gameResult.drawType == null) {
            return "draw";
        }
        return switch (gameResult.drawType) {
            case STALE_MATE -> "stalemate";
            case THREEFOLD_REPETITION -> "threefold_repetition";
            case FIFTY_MOVE_RULE -> "fifty_moves";
            case INSUFFICIENT_MATERIAL, TIMEOUT_VS_INSUFFICIENT_MATERIAL -> "insufficient_material";
        };
    }
}
