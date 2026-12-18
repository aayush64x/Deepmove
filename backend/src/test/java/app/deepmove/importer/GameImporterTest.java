package app.deepmove.importer;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// The small mapping rules, checked without a database.
class GameImporterTest {

    @Test
    void mapsChessComCodesToPlayerResult() {
        assertThat(GameImporter.toPlayerResult("win")).isEqualTo("win");
        assertThat(GameImporter.toPlayerResult("agreed")).isEqualTo("draw");
        assertThat(GameImporter.toPlayerResult("repetition")).isEqualTo("draw");
        assertThat(GameImporter.toPlayerResult("stalemate")).isEqualTo("draw");
        assertThat(GameImporter.toPlayerResult("insufficient")).isEqualTo("draw");
        assertThat(GameImporter.toPlayerResult("50move")).isEqualTo("draw");
        assertThat(GameImporter.toPlayerResult("timevsinsufficient")).isEqualTo("draw");
        assertThat(GameImporter.toPlayerResult("checkmated")).isEqualTo("loss");
        assertThat(GameImporter.toPlayerResult("resigned")).isEqualTo("loss");
        assertThat(GameImporter.toPlayerResult("timeout")).isEqualTo("loss");
        assertThat(GameImporter.toPlayerResult("abandoned")).isEqualTo("loss");
    }

    @Test
    void openingNameIsLastPartOfEcoUrl() {
        assertThat(GameImporter.openingNameFromEcoUrl("https://www.chess.com/openings/Italian-Game"))
                .isEqualTo("Italian Game");
        assertThat(GameImporter.openingNameFromEcoUrl("https://www.chess.com/openings/Philidor-Defense-3.Bc4"))
                .isEqualTo("Philidor Defense 3.Bc4");
        assertThat(GameImporter.openingNameFromEcoUrl(null)).isNull();
        assertThat(GameImporter.openingNameFromEcoUrl("")).isNull();
    }

    @Test
    void findsPlayerColorIgnoringCase() {
        ChessComGame game = ChessComFixtures.gameWithUuid("b2e85c16-db96-11f1-b044-6cfe544c0428");

        assertThat(GameImporter.findPlayerColor("deepmovetester", game)).isEqualTo("black");
        assertThat(GameImporter.findPlayerColor("PAWNSTORMER", game)).isEqualTo("white");
        assertThat(GameImporter.findPlayerColor("someone-else", game)).isNull();
    }
}
