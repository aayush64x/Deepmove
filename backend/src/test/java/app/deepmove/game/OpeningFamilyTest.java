package app.deepmove.game;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

// Names as Chess.com writes them in its opening URLs (dashes turned into spaces, no apostrophes).
class OpeningFamilyTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Caro Kann Defense                                              | Caro Kann Defense
            Caro Kann Defense Advance Variation                            | Caro Kann Defense
            Caro Kann Defense 2.Nf3 d5 3.exd5 cxd5                         | Caro Kann Defense
            Queens Pawn Opening Accelerated London System 2...Nc6          | Queens Pawn Opening
            Queens Pawn Opening Chigorin Variation 2...Nf6 3.Bf4 Bf5 4.e3  | Queens Pawn Opening
            Indian Game 2.Bf4                                              | Indian Game
            Englund Gambit                                                 | Englund Gambit
            Slav Defense Exchange Variation 3...cxd5 4.Nc3 Nf6             | Slav Defense
            Sicilian Defense Najdorf Variation 6.Bg5                       | Sicilian Defense
            Italian Game Two Knights Defense                               | Italian Game
            Queens Gambit Declined Albin Countergambit Lasker Trap         | Queens Gambit
            Kings Indian Attack                                            | Kings Indian Attack
            London System                                                  | London System
            Philidor Defense 3.Bc4                                         | Philidor Defense
            """)
    void nameUpToTheFirstFamilyWord(String openingName, String family) {
        assertThat(OpeningFamily.of(openingName)).isEqualTo(family);
    }

    @Test
    void withoutAFamilyWordTheNameUpToTheMoves() {
        assertThat(OpeningFamily.of("Ruy Lopez 3...a6 4.Ba4")).isEqualTo("Ruy Lopez");
        assertThat(OpeningFamily.of("Mieses")).isEqualTo("Mieses");
    }

    @Test
    void aNameThatStartsWithAMoveIsKeptWhole() {
        assertThat(OpeningFamily.of("1.e4 e5")).isEqualTo("1.e4 e5");
    }

    @Test
    void noNameGivesNoFamily() {
        assertThat(OpeningFamily.of(null)).isNull();
        assertThat(OpeningFamily.of("  ")).isNull();
    }
}
