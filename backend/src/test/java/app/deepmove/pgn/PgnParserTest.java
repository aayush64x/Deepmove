package app.deepmove.pgn;

import java.util.List;

import org.junit.jupiter.api.Test;

import app.deepmove.importer.ChessComFixtures;
import app.deepmove.importer.ChessComGame;
import io.github.wolfraam.chessgame.ChessGame;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PgnParserTest {

    private static final String START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
    private static final String WHITE_WIN_UUID = "5f1c0a2e-d93b-11f1-9c11-6cfe544c0428";
    private static final String BLACK_WIN_UUID = "b2e85c16-db96-11f1-b044-6cfe544c0428";

    private final PgnParser parser = new PgnParser();

    @Test
    void firstMovesGiveKnownFens() {
        ParsedGame game = parser.parse(fixturePgn(WHITE_WIN_UUID));

        assertThat(game.initialFen()).isEqualTo(START_FEN);
        ParsedPly first = game.plies().get(0);
        // The library always writes the en passant square after a double pawn step, as the PGN standard does.
        assertThat(first.ply()).isEqualTo(1);
        assertThat(first.color()).isEqualTo("white");
        assertThat(first.san()).isEqualTo("e4");
        assertThat(first.uci()).isEqualTo("e2e4");
        assertThat(first.fenBefore()).isEqualTo(START_FEN);
        assertThat(first.fenAfter()).isEqualTo("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1");

        ParsedPly second = game.plies().get(1);
        assertThat(second.color()).isEqualTo("black");
        assertThat(second.san()).isEqualTo("e5");
        assertThat(second.fenBefore()).isEqualTo(first.fenAfter());
        assertThat(second.fenAfter()).isEqualTo("rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq e6 0 2");
    }

    @Test
    void readsEcoHeaders() {
        ParsedGame game = parser.parse(fixturePgn(WHITE_WIN_UUID));

        assertThat(game.eco()).isEqualTo("C41");
        assertThat(game.ecoUrl()).isEqualTo("https://www.chess.com/openings/Philidor-Defense-3.Bc4");
    }

    @Test
    void readsClockAfterEveryMove() {
        ParsedGame game = parser.parse(fixturePgn(WHITE_WIN_UUID));

        assertThat(game.plies().get(0).clockMs()).isEqualTo(598200);
        assertThat(game.plies().get(1).clockMs()).isEqualTo(597600);
        for (ParsedPly ply : game.plies()) {
            assertThat(ply.clockMs()).isNotNull();
        }
    }

    @Test
    void lastPlyOfCheckmateGameIsMate() {
        ParsedGame game = parser.parse(fixturePgn(WHITE_WIN_UUID));
        ParsedPly last = game.plies().get(game.plies().size() - 1);

        assertThat(game.plies()).hasSize(13);
        assertThat(last.san()).isEqualTo("Nd5#");
        assertThat(last.uci()).isEqualTo("c3d5");
        assertThat(new ChessGame(last.fenAfter()).isCheckmate()).isTrue();
    }

    @Test
    void handlesPromotionAndCastling() {
        List<ParsedPly> plies = parser.parse(fixturePgn(BLACK_WIN_UUID)).plies();

        ParsedPly promotion = findBySan(plies, "fxg1=N+");
        assertThat(promotion.color()).isEqualTo("black");
        assertThat(promotion.uci()).isEqualTo("f2g1n");
        assertThat(promotion.fenAfter()).startsWith("rnbqk1nr/ppp2ppp/8/4P3/1BP5/8/PP2K1PP/RN1Q1BnR w kq");

        ParsedPly castling = findBySan(plies, "O-O-O");
        assertThat(castling.uci()).isEqualTo("e8c8");
        assertThat(castling.fenAfter()).startsWith("2kr2nr/ppp2ppp/2n5/4P3/2P3b1/2B5/PPK3PP/RN3BR1 w");
    }

    @Test
    void everyStandardFixtureParses() {
        for (ChessComGame game : ChessComFixtures.december2026Games()) {
            if (game.rules().equals("chess")) {
                assertThat(parser.parse(game.pgn()).plies()).isNotEmpty();
            }
        }
    }

    @Test
    void clockFormats() {
        assertThat(PgnParser.parseClockMs("[%clk 0:09:58.2]")).isEqualTo(598200);
        assertThat(PgnParser.parseClockMs("[%clk 0:00:05]")).isEqualTo(5000);
        assertThat(PgnParser.parseClockMs("[%clk 1:30:00]")).isEqualTo(5400000);
        assertThat(PgnParser.parseClockMs("no clock here")).isNull();
    }

    @Test
    void illegalMoveIsRejected() {
        String pgn = "[Event \"Live Chess\"]\n[Result \"*\"]\n\n1. e4 e5 2. Ke3 Ke6 3. Qh8 *\n";

        assertThatThrownBy(() -> parser.parse(pgn)).isInstanceOf(PgnParseException.class);
    }

    @Test
    void emptyPgnIsRejected() {
        assertThatThrownBy(() -> parser.parse("  ")).isInstanceOf(PgnParseException.class);
    }

    private static String fixturePgn(String uuid) {
        return ChessComFixtures.gameWithUuid(uuid).pgn();
    }

    private static ParsedPly findBySan(List<ParsedPly> plies, String san) {
        for (ParsedPly ply : plies) {
            if (ply.san().equals(san)) {
                return ply;
            }
        }
        throw new AssertionError("No ply with SAN " + san);
    }
}
