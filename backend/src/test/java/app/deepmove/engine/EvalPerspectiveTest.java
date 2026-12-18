package app.deepmove.engine;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// Engines score from the side to move; we store White's point of view.
class EvalPerspectiveTest {

    @Test
    void whiteToMoveKeepsTheSign() {
        assertThat(Eval.fromSideToMove(35, null, true)).isEqualTo(Eval.ofCentipawns(35));
        assertThat(Eval.fromSideToMove(null, 3, true)).isEqualTo(Eval.ofMate(3));
        assertThat(Eval.fromSideToMove(null, -2, true)).isEqualTo(Eval.ofMate(-2));
    }

    @Test
    void blackToMoveFlipsTheSign() {
        // "cp 35" with Black to move = Black is better = -35 for White.
        assertThat(Eval.fromSideToMove(35, null, false)).isEqualTo(Eval.ofCentipawns(-35));
        // "mate 3" with Black to move = Black mates in 3 = -3.
        assertThat(Eval.fromSideToMove(null, 3, false)).isEqualTo(Eval.ofMate(-3));
        // "mate -2" with Black to move = White mates in 2 = +2.
        assertThat(Eval.fromSideToMove(null, -2, false)).isEqualTo(Eval.ofMate(2));
    }

    @Test
    void mateZeroStaysZero() {
        assertThat(Eval.fromSideToMove(null, 0, false)).isEqualTo(Eval.ofMate(0));
        assertThat(Eval.fromSideToMove(null, 0, true)).isEqualTo(Eval.ofMate(0));
    }

    @Test
    void sideToMoveComesFromTheFen() {
        assertThat(UciEngine.isWhiteToMove("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")).isTrue();
        assertThat(UciEngine.isWhiteToMove("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1")).isFalse();
    }
}
