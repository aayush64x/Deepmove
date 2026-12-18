package app.deepmove.weaknesses;

import java.util.List;

import app.deepmove.engine.Eval;

// One of the player's mistakes or blunders, with what the engine saw around it.
//   fenBefore:  the position the player moved from.
//   bestLine:   the engine's line in that position (UCI), starting with the player's best move.
//   replyLine:  the engine's line after the move that was played, starting with the opponent's best reply.
//   evalBefore, evalAfter: White's point of view, before and after the move.
//   flags:      the classifier's flags of the move (e.g. missed_mate).
// Either line may be empty (no engine line stored, or the game ended).
public record MistakeToScan(
        int ply,
        String fenBefore,
        String playedUci,
        boolean playerIsWhite,
        List<String> bestLine,
        List<String> replyLine,
        Eval evalBefore,
        Eval evalAfter,
        List<String> flags) {
}
