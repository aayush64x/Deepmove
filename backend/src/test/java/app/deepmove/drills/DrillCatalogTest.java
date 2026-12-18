package app.deepmove.drills;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.wolfraam.chessgame.ChessGame;
import io.github.wolfraam.chessgame.board.Side;

import static org.assertj.core.api.Assertions.assertThat;

// The built-in drill file is well formed: every FEN is a legal position and the fields agree.
// That each goal is right with best play is checked against Stockfish in DrillStockfishIntegrationTest.
class DrillCatalogTest {

    private static final Set<String> CATEGORIES = Set.of("basic-mates", "king-and-pawn", "rook-endings", "convert");

    private final List<Drill> drills = new DrillCatalog().all();

    @Test
    void holdsAboutTwentyDrillsWithUniqueIds() {
        assertThat(drills).hasSizeBetween(15, 25);
        Set<String> ids = new HashSet<>();
        for (Drill drill : drills) {
            assertThat(ids.add(drill.id())).as("duplicate id %s", drill.id()).isTrue();
        }
    }

    @Test
    void everyDrillIsComplete() {
        for (Drill drill : drills) {
            assertThat(drill.title()).as(drill.id()).isNotBlank();
            assertThat(drill.hint()).as(drill.id()).isNotBlank();
            assertThat(CATEGORIES).as(drill.id()).contains(drill.category());
            assertThat(drill.goal()).as(drill.id()).isIn(Drill.WIN, Drill.DRAW);
            assertThat(drill.playerColor()).as(drill.id()).isIn("white", "black");
        }
    }

    @Test
    void everyFenIsLegalWithThePlayerToMove() {
        for (Drill drill : drills) {
            ChessGame game = new ChessGame(drill.fen());
            assertThat(game.getIllegalPositionReason()).as(drill.id()).isNull();
            Side player = drill.playerIsWhite() ? Side.WHITE : Side.BLACK;
            assertThat(game.getSideToMove()).as(drill.id()).isEqualTo(player);
            assertThat(game.getLegalMoves()).as(drill.id()).isNotEmpty();
            assertThat(game.getGameResult()).as(drill.id()).isNull();
        }
    }

    @Test
    void aKingThatCanBeCapturedIsCaughtAsIllegal() {
        // The black queen on d8 attacks the white king on d4, with Black to move.
        assertThat(new ChessGame("3qk3/8/8/8/3K4/8/8/8 b - - 0 1").getIllegalPositionReason()).isNotNull();
    }
}
