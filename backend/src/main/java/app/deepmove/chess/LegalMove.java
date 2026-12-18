package app.deepmove.chess;

import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;

import app.deepmove.api.ApiException;
import io.github.wolfraam.chessgame.ChessGame;
import io.github.wolfraam.chessgame.move.Move;

// Turns a move the player sent as UCI into a legal move, for the practice and drill endpoints.
public final class LegalMove {

    // e.g. "g1f3", or "e7e8q" for a promotion.
    private static final Pattern UCI = Pattern.compile("[a-h][1-8][a-h][1-8][qrbn]?");

    private LegalMove() {
    }

    // 400 "illegal_move" unless `uci` is well formed and legal on `board`. Comparing with the legal
    // moves (instead of isLegalMove) also rejects a pawn reaching the last rank without a promotion letter.
    public static Move parse(ChessGame board, String uci) {
        if (uci != null) {
            String normalized = uci.trim().toLowerCase();
            if (UCI.matcher(normalized).matches()) {
                Move move = Move.fromUci(normalized);
                if (board.getLegalMoves().contains(move)) {
                    return move;
                }
            }
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "illegal_move",
                "That move is not legal in this position.");
    }
}
