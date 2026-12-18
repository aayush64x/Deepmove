package app.deepmove.insights;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GamePhaseTest {

    private static final String START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

    @Test
    void movesOneToTenAreTheOpeningWhateverTheMaterial() {
        assertThat(GamePhase.of(1, START)).isEqualTo(GamePhase.OPENING);
        assertThat(GamePhase.of(20, "4k3/8/8/8/8/8/8/4K3 b - - 0 1")).isEqualTo(GamePhase.OPENING);
    }

    @Test
    void fullArmiesAfterMoveTenAreTheMiddlegame() {
        assertThat(GamePhase.of(21, START)).isEqualTo(GamePhase.MIDDLEGAME);
    }

    @Test
    void endgameWhenBothSidesHaveAtMostThirteenPoints() {
        // White: queen + rook = 14, black: rook + knight = 8.
        assertThat(GamePhase.of(40, "4k3/8/8/3n4/8/8/r7/R2QK3 w - - 0 1")).isEqualTo(GamePhase.MIDDLEGAME);
        // White: queen + bishop = 12 (+ pawns, which do not count), black: rook + rook + bishop = 13.
        assertThat(GamePhase.of(40, "r3k2r/5ppp/8/2b5/8/8/PPP5/3QKB2 w - - 0 1")).isEqualTo(GamePhase.ENDGAME);
    }

    @Test
    void countsNonPawnMaterialPerSide() {
        assertThat(GamePhase.nonPawnMaterial(START)).containsExactly(31, 31);
    }

    @Test
    void hoursFallIntoFourPeriods() {
        assertThat(InsightsService.periodOf(0)).isEqualTo("night");
        assertThat(InsightsService.periodOf(5)).isEqualTo("night");
        assertThat(InsightsService.periodOf(6)).isEqualTo("morning");
        assertThat(InsightsService.periodOf(11)).isEqualTo("morning");
        assertThat(InsightsService.periodOf(12)).isEqualTo("afternoon");
        assertThat(InsightsService.periodOf(17)).isEqualTo("afternoon");
        assertThat(InsightsService.periodOf(18)).isEqualTo("evening");
        assertThat(InsightsService.periodOf(23)).isEqualTo("evening");
    }
}
