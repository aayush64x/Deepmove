package app.deepmove.engine;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// Lines recorded from Stockfish 16 (`go depth 18 movetime 10000` after 1.e4 e5 2.Nf3 Nc6 3.Bc4).
class UciInfoParserTest {

    @Test
    void readsCentipawnScoreDepthAndPv() {
        UciInfo info = UciInfoParser.parseInfo(
                "info depth 18 seldepth 25 multipv 1 score cp -21 nodes 449205 nps 518114 hashfull 27 "
                        + "tbhits 0 time 867 pv g8f6 d2d3 f8c5 e1g1");

        assertThat(info.depth()).isEqualTo(18);
        assertThat(info.cp()).isEqualTo(-21);
        assertThat(info.mate()).isNull();
        assertThat(info.pv()).containsExactly("g8f6", "d2d3", "f8c5", "e1g1");
    }

    @Test
    void readsMateScores() {
        UciInfo mateFor = UciInfoParser.parseInfo(
                "info depth 5 seldepth 4 multipv 1 score mate 2 nodes 1000 nps 100000 time 10 pv d1h5 g7g6 h5f7");
        assertThat(mateFor.mate()).isEqualTo(2);
        assertThat(mateFor.cp()).isNull();

        UciInfo mateAgainst = UciInfoParser.parseInfo(
                "info depth 3 seldepth 2 multipv 1 score mate -1 nodes 50 nps 5000 time 1 pv e1e2 d8h4");
        assertThat(mateAgainst.mate()).isEqualTo(-1);

        // What Stockfish prints for a position where the side to move is already checkmated.
        UciInfo checkmated = UciInfoParser.parseInfo("info depth 0 score mate 0");
        assertThat(checkmated.mate()).isEqualTo(0);
        assertThat(checkmated.pv()).isEmpty();
    }

    @Test
    void skipsLinesWithoutAUsableScore() {
        assertThat(UciInfoParser.parseInfo("info string NNUE evaluation using nn-5af11540bbfe.nnue enabled"))
                .isNull();
        assertThat(UciInfoParser.parseInfo("info depth 12 currmove e2e4 currmovenumber 1")).isNull();
        assertThat(UciInfoParser.parseInfo(
                "info depth 17 seldepth 22 multipv 1 score cp 35 lowerbound nodes 1 nps 1 time 1 pv e2e4"))
                .isNull();
        assertThat(UciInfoParser.parseInfo(
                "info depth 17 seldepth 22 multipv 1 score cp 15 upperbound nodes 1 nps 1 time 1 pv e2e4"))
                .isNull();
        assertThat(UciInfoParser.parseInfo(
                "info depth 10 seldepth 12 multipv 2 score cp 10 nodes 1 nps 1 time 1 pv d2d4")).isNull();
        assertThat(UciInfoParser.parseInfo("bestmove e2e4 ponder e7e5")).isNull();
        assertThat(UciInfoParser.parseInfo("readyok")).isNull();
    }

    @Test
    void lastScoredLineOfARecordedSearchWins() {
        List<String> recorded = List.of(
                "info string NNUE evaluation using nn-5af11540bbfe.nnue enabled",
                "info depth 1 seldepth 1 multipv 1 score cp 18 nodes 20 nps 10000 time 2 pv e2e4",
                "info depth 2 seldepth 2 multipv 1 score cp 30 nodes 60 nps 20000 time 3 pv e2e4 e7e5",
                "info depth 3 seldepth 4 multipv 1 score cp 40 upperbound nodes 90 nps 30000 time 3 pv e2e4",
                "info depth 3 seldepth 4 multipv 1 score cp 25 nodes 120 nps 30000 time 4 pv d2d4 d7d5 c2c4",
                "info depth 3 currmove g1f3 currmovenumber 3",
                "bestmove d2d4 ponder d7d5");

        UciInfo last = null;
        String bestMove = null;
        for (String line : recorded) {
            if (line.startsWith("bestmove")) {
                bestMove = UciInfoParser.parseBestMove(line);
                break;
            }
            UciInfo info = UciInfoParser.parseInfo(line);
            if (info != null) {
                last = info;
            }
        }

        assertThat(bestMove).isEqualTo("d2d4");
        assertThat(last.depth()).isEqualTo(3);
        assertThat(last.cp()).isEqualTo(25);
        assertThat(last.pv()).containsExactly("d2d4", "d7d5", "c2c4");
    }

    @Test
    void readsBestMoveAndEngineName() {
        assertThat(UciInfoParser.parseBestMove("bestmove g8f6 ponder d2d3")).isEqualTo("g8f6");
        assertThat(UciInfoParser.parseBestMove("bestmove e7e8q")).isEqualTo("e7e8q");
        assertThat(UciInfoParser.parseBestMove("bestmove (none)")).isNull();

        assertThat(UciInfoParser.parseEngineName("id name Stockfish 16")).isEqualTo("Stockfish 16");
        assertThat(UciInfoParser.parseEngineName("id author the Stockfish developers")).isNull();
    }
}
