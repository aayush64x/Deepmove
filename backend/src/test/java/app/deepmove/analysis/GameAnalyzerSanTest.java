package app.deepmove.analysis;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GameAnalyzerSanTest {

    private static final String START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

    @Test
    void convertsEngineLineToSanAndStopsAtSixMoves() {
        List<String> san = GameAnalyzer.toSan(START,
                List.of("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "e1g1", "f8c5"), 6);

        assertThat(san).containsExactly("e4", "e5", "Nf3", "Nc6", "Bc4", "Nf6");
    }

    @Test
    void stopsAtAnIllegalMove() {
        assertThat(GameAnalyzer.toSan(START, List.of("e2e4", "e2e4"), 6)).containsExactly("e4");
    }

    @Test
    void writesCastlingAndCheck() {
        String fen = "r1bqk1nr/pppp1ppp/2n5/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4";
        assertThat(GameAnalyzer.toSan(fen, List.of("e1g1", "g8f6", "c4f7"), 6))
                .containsExactly("O-O", "Nf6", "Bxf7+");
    }
}
