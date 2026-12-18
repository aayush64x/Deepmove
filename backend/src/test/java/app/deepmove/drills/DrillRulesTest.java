package app.deepmove.drills;

import org.junit.jupiter.api.Test;

import app.deepmove.engine.Eval;
import io.github.wolfraam.chessgame.ChessGame;
import io.github.wolfraam.chessgame.move.Move;

import static org.assertj.core.api.Assertions.assertThat;

// Game end, goal and "in reach" rules of a drill, without Stockfish.
class DrillRulesTest {

    private static final Drill WIN_AS_WHITE = drill("white", Drill.WIN, "8/8/8/4k3/8/8/8/3QK3 w - - 0 1");
    private static final Drill DRAW_AS_BLACK = drill("black", Drill.DRAW, "8/4k3/8/8/4K3/4P3/8/8 b - - 0 1");

    @Test
    void theWinGoalNeedsAWinAndTheDrawGoalOnlyNotLosing() {
        assertThat(DrillRules.goalReached(WIN_AS_WHITE, "white")).isTrue();
        assertThat(DrillRules.goalReached(WIN_AS_WHITE, null)).isFalse();
        assertThat(DrillRules.goalReached(WIN_AS_WHITE, "black")).isFalse();

        assertThat(DrillRules.goalReached(DRAW_AS_BLACK, null)).isTrue();
        assertThat(DrillRules.goalReached(DRAW_AS_BLACK, "black")).isTrue();
        assertThat(DrillRules.goalReached(DRAW_AS_BLACK, "white")).isFalse();
    }

    @Test
    void aWinIsInReachWithAMateOrAtLeast150Centipawns() {
        assertThat(DrillRules.goalInReach(WIN_AS_WHITE, Eval.ofMate(5))).isTrue();
        assertThat(DrillRules.goalInReach(WIN_AS_WHITE, Eval.ofCentipawns(150))).isTrue();
        assertThat(DrillRules.goalInReach(WIN_AS_WHITE, Eval.ofCentipawns(149))).isFalse();
        assertThat(DrillRules.goalInReach(WIN_AS_WHITE, Eval.ofCentipawns(0))).isFalse();
        assertThat(DrillRules.goalInReach(WIN_AS_WHITE, Eval.ofMate(-3))).isFalse();
    }

    @Test
    void aDrawIsInReachUntilTheEngineHasAMateOrIs150CentipawnsUp() {
        // The player has Black: evals are from White's point of view, so the signs flip.
        assertThat(DrillRules.goalInReach(DRAW_AS_BLACK, Eval.ofCentipawns(0))).isTrue();
        assertThat(DrillRules.goalInReach(DRAW_AS_BLACK, Eval.ofCentipawns(149))).isTrue();
        assertThat(DrillRules.goalInReach(DRAW_AS_BLACK, Eval.ofCentipawns(150))).isFalse();
        assertThat(DrillRules.goalInReach(DRAW_AS_BLACK, Eval.ofMate(4))).isFalse();
        assertThat(DrillRules.goalInReach(DRAW_AS_BLACK, Eval.ofMate(-4))).isTrue();
    }

    @Test
    void noOutcomeWhileTheGameGoesOn() {
        assertThat(DrillRules.outcome(new ChessGame(WIN_AS_WHITE.fen()), WIN_AS_WHITE)).isNull();
    }

    @Test
    void checkmateByThePlayerIsASuccess() {
        ChessGame game = new ChessGame("4k3/8/4K3/8/8/8/8/7Q w - - 0 1");
        game.playMove(Move.fromUci("h1h8"));
        DrillRules.Outcome outcome = DrillRules.outcome(game, WIN_AS_WHITE);
        assertThat(outcome).isEqualTo(new DrillRules.Outcome("checkmate", "white", "success"));
    }

    @Test
    void stalemateFailsAWinDrill() {
        ChessGame game = new ChessGame("7k/8/6K1/8/8/8/8/5Q2 w - - 0 1");
        game.playMove(Move.fromUci("f1f7"));
        assertThat(DrillRules.outcome(game, WIN_AS_WHITE))
                .isEqualTo(new DrillRules.Outcome("stalemate", null, "failed"));
    }

    @Test
    void takingTheLastPawnIsAnInsufficientMaterialDraw() {
        ChessGame game = new ChessGame("8/8/8/8/4k3/4P3/4K3/8 b - - 0 1");
        game.playMove(Move.fromUci("e4e3"));
        assertThat(DrillRules.outcome(game, DRAW_AS_BLACK))
                .isEqualTo(new DrillRules.Outcome("insufficient_material", null, "success"));
    }

    @Test
    void theThirdRepetitionIsADraw() {
        ChessGame game = new ChessGame(WIN_AS_WHITE.fen());
        // Both kings step out and back twice: the start position appears for the third time.
        for (int i = 0; i < 2; i++) {
            assertThat(DrillRules.outcome(game, WIN_AS_WHITE)).isNull();
            for (String uci : new String[] { "e1f1", "e5e6", "f1e1", "e6e5" }) {
                game.playMove(Move.fromUci(uci));
            }
        }
        assertThat(DrillRules.outcome(game, WIN_AS_WHITE))
                .isEqualTo(new DrillRules.Outcome("threefold_repetition", null, "failed"));
    }

    @Test
    void fiftyMovesWithoutACaptureOrPawnMoveIsADraw() {
        // Halfmove clock 99: one more quiet move makes 100 half moves.
        ChessGame game = new ChessGame("8/8/8/4k3/8/8/8/3QK3 w - - 99 80");
        game.playMove(Move.fromUci("d1d2"));
        assertThat(DrillRules.outcome(game, WIN_AS_WHITE))
                .isEqualTo(new DrillRules.Outcome("fifty_moves", null, "failed"));
    }

    private static Drill drill(String playerColor, String goal, String fen) {
        return new Drill("test", "Test", "basic-mates", fen, playerColor, goal, "A hint.");
    }
}
