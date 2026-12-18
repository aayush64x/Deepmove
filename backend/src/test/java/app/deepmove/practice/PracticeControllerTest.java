package app.deepmove.practice;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import app.deepmove.analysis.AnalysisConfigRepository;
import app.deepmove.engine.EngineException;
import app.deepmove.engine.EnginePool;
import app.deepmove.engine.EngineSettings;
import app.deepmove.engine.Eval;
import app.deepmove.engine.PositionAnalysis;
import app.deepmove.engine.UciEngine;
import app.deepmove.importer.ChessComClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The practice endpoints on games written straight into the tables. The engine pool is a mock,
// and so is the engine it lends out, so no Stockfish is needed (see PracticeStockfishIntegrationTest).
//
// All games have the player as White:
//   game 1 (day 1): 1. e4 e5 2. Bc4 Nc6 3. Qh5 Nf6 4. d3
//     ply 1 "mistake" without a stored best move (left out), ply 3 Bc4 "mistake" (best Nf3),
//     ply 5 Qh5 "good", ply 7 d3 "blunder" (best stored as Bxf7+, although Qxf7# mates),
//     every opponent move a "blunder" (never a practice position).
//   game 2 (day 2): 1. e4 e5 2. Qh5 Nc6. Ply 3 Qh5 "mistake", win before 55.0 (best Nf3).
//   game 3 (day 3): a "blunder" of an old classifier version only.
//   game 4 (day 4): a "blunder", but the game's analysis is not finished (no analysis config).
@SpringBootTest
@AutoConfigureMockMvc
class PracticeControllerTest {

    private static final String AFTER_E4_E5_NC3 =
            "rnbqkbnr/pppp1ppp/8/4p3/4P3/2N5/PPPP1PPP/R1BQKBNR b KQkq - 1 2";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AnalysisConfigRepository configRepository;

    @MockitoBean
    private ChessComClient chessComClient;

    @MockitoBean
    private EnginePool enginePool;

    private final UciEngine engine = mock(UciEngine.class);

    private long game1;
    private long game2;

    @BeforeEach
    void seedGames() {
        jdbcTemplate.update("DELETE FROM games");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('DeepmoveTester')");
        long userId = jdbcTemplate.queryForObject("SELECT id FROM users", Long.class);
        long configId = configRepository.findOrCreate("Practice test engine",
                new EngineSettings("stockfish", 18, 10000, 1, 128, 2));
        PracticeFixtures fixtures = new PracticeFixtures(jdbcTemplate, userId, configId);
        int version = PracticeFixtures.CURRENT_CLASSIFIER_VERSION;

        game1 = fixtures.insertGame(1, true, "e4", "e5", "Bc4", "Nc6", "Qh5", "Nf6", "d3");
        fixtures.insertMoveAnalysis(game1, 1, version, 52.0, 12.0, "mistake");
        fixtures.insertMoveAnalysis(game1, 3, version, 52.0, 11.0, "mistake");
        fixtures.insertMoveAnalysis(game1, 5, version, 45.0, 2.0, "good");
        fixtures.insertMoveAnalysis(game1, 7, version, 99.0, 40.0, "blunder");
        for (int ply = 2; ply <= 6; ply += 2) {
            fixtures.insertMoveAnalysis(game1, ply, version, 50.0, 30.0, "blunder");
        }
        fixtures.insertPositionEval(game1, 2, "g1f3", "Nf3 Nc6");
        fixtures.insertPositionEval(game1, 6, "c4f7", "Bxf7+ Ke7");

        game2 = fixtures.insertGame(2, true, "e4", "e5", "Qh5", "Nc6");
        fixtures.insertMoveAnalysis(game2, 3, version, 55.0, 15.0, "mistake");
        fixtures.insertPositionEval(game2, 2, "g1f3", "Nf3 Nc6 Bb5 a6 Ba4 Nf6");

        long game3 = fixtures.insertGame(3, true, "e4", "e5", "Qh5", "Nc6");
        fixtures.insertMoveAnalysis(game3, 3, version - 1, 55.0, 30.0, "blunder");
        fixtures.insertPositionEval(game3, 2, "g1f3", "Nf3");

        long game4 = fixtures.insertGame(4, false, "e4", "e5", "Qh5", "Nc6");
        fixtures.insertMoveAnalysis(game4, 3, version, 55.0, 30.0, "blunder");
        fixtures.insertPositionEval(game4, 2, "g1f3", "Nf3");

        when(enginePool.ensureAvailable()).thenReturn(true);
        when(enginePool.borrow(any(Duration.class))).thenReturn(engine);
    }

    @Test
    void listsThePlayersMistakesAndBlundersNewestGameFirst() throws Exception {
        mockMvc.perform(get("/api/practice/positions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].gameId").value(game2))
                .andExpect(jsonPath("$[0].ply").value(3))
                .andExpect(jsonPath("$[0].fenBefore")
                        .value("rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq e6 0 2"))
                .andExpect(jsonPath("$[0].playerColor").value("white"))
                .andExpect(jsonPath("$[0].playedSan").value("Qh5"))
                .andExpect(jsonPath("$[0].label").value("mistake"))
                .andExpect(jsonPath("$[0].winLoss").value(15.0))
                .andExpect(jsonPath("$[0].bestSan").value("Nf3"))
                .andExpect(jsonPath("$[0].playedAt").value("2026-11-02T19:00:00Z"))
                .andExpect(jsonPath("$[0].opponentUsername").value("opponent2"))
                // The answer is only given by the check endpoint.
                .andExpect(jsonPath("$[0].bestUci").doesNotExist())
                // Within a game, in ply order.
                .andExpect(jsonPath("$[1].gameId").value(game1))
                .andExpect(jsonPath("$[1].ply").value(3))
                .andExpect(jsonPath("$[2].gameId").value(game1))
                .andExpect(jsonPath("$[2].ply").value(7))
                .andExpect(jsonPath("$[2].label").value("blunder"))
                .andExpect(jsonPath("$[2].bestSan").value("Bxf7+"));
    }

    @Test
    void limitCutsTheList() throws Exception {
        mockMvc.perform(get("/api/practice/positions").param("limit", "2"))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].gameId").value(game1))
                .andExpect(jsonPath("$[1].ply").value(3));
    }

    @Test
    void emptyListWhenNothingIsAnalyzed() throws Exception {
        jdbcTemplate.update("DELETE FROM move_analyses");
        mockMvc.perform(get("/api/practice/positions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void theStoredBestMoveIsBestWithoutTheEngine() throws Exception {
        check(game2, 3, "g1f3")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("best"))
                .andExpect(jsonPath("$.yourSan").value("Nf3"))
                .andExpect(jsonPath("$.bestSan").value("Nf3"))
                .andExpect(jsonPath("$.bestUci").value("g1f3"))
                .andExpect(jsonPath("$.bestLine", hasSize(6)))
                .andExpect(jsonPath("$.bestLine[0]").value("Nf3"))
                .andExpect(jsonPath("$.bestLine[5]").value("Nf6"))
                .andExpect(jsonPath("$.winLoss").value(0.0));

        verify(enginePool, never()).borrow(any(Duration.class));
        assertThat(attempts()).containsExactly(Map.of("game_id", game2, "ply", 3, "uci", "g1f3", "result", "best"));
    }

    @Test
    void anotherMoveIsJudgedByTheEngineAtDepth14() throws Exception {
        // +20 cp for White after 2. Nc3: 51.8 %, so 55.0 - 51.8 = 3.2, less than the threshold of 5.
        when(engine.analyse(AFTER_E4_E5_NC3, 14))
                .thenReturn(new PositionAnalysis(Eval.ofCentipawns(20), 14, "g8f6", List.of("g8f6")));

        check(game2, 3, "b1c3")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("good"))
                .andExpect(jsonPath("$.yourSan").value("Nc3"))
                .andExpect(jsonPath("$.bestSan").value("Nf3"))
                .andExpect(jsonPath("$.bestUci").value("g1f3"))
                .andExpect(jsonPath("$.winLoss").value(3.2));

        verify(enginePool).release(engine);
        assertThat(attempts()).containsExactly(Map.of("game_id", game2, "ply", 3, "uci", "b1c3", "result", "good"));
    }

    @Test
    void aBigLossIsAMiss() throws Exception {
        // -200 cp for White: 32.4 %, so 55.0 - 32.4 = 22.6.
        when(engine.analyse(AFTER_E4_E5_NC3, 14))
                .thenReturn(new PositionAnalysis(Eval.ofCentipawns(-200), 14, "g8f6", List.of("g8f6")));

        check(game2, 3, "b1c3")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("miss"))
                .andExpect(jsonPath("$.winLoss").value(22.6));
    }

    @Test
    void anEngineCrashIsAClearErrorAndTheEngineIsGivenBack() throws Exception {
        when(engine.analyse(anyString(), anyInt())).thenThrow(new EngineException("engine crashed"));

        check(game2, 3, "b1c3")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("engine_error"));
        verify(enginePool).release(engine);
        assertThat(attempts()).isEmpty();
    }

    @Test
    void aTryThatMatesNeedsNoEngine() throws Exception {
        check(game1, 7, "h5f7")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("good"))
                .andExpect(jsonPath("$.yourSan").value("Qxf7#"))
                .andExpect(jsonPath("$.bestSan").value("Bxf7+"))
                .andExpect(jsonPath("$.winLoss").value(0.0));

        verify(enginePool, never()).borrow(any(Duration.class));
    }

    @Test
    void illegalOrMalformedMovesAre400() throws Exception {
        for (String uci : new String[] { "e1e3", "e2e5", "zz", "", "g1f3x", "e7e8q" }) {
            check(game2, 3, uci)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("illegal_move"))
                    .andExpect(jsonPath("$.message").isString());
        }
        mockMvc.perform(post("/api/practice/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gameId\": " + game2 + ", \"ply\": 3}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("illegal_move"));
        assertThat(attempts()).isEmpty();
    }

    @Test
    void movesThatAreNotPracticePositionsAre404() throws Exception {
        long game3 = gameId(3);
        long game4 = gameId(4);
        long[][] notFound = {
                { game1 + game2 + 1000, 3 },  // no such game
                { game2, 9 },                 // no such ply
                { game1, 2 },                 // the opponent's move
                { game1, 5 },                 // a good move
                { game1, 1 },                 // a mistake without a stored best move
                { game3, 3 },                 // only labelled by an old classifier version
                { game4, 3 },                 // analysis not finished
        };
        for (long[] position : notFound) {
            check(position[0], (int) position[1], "g1f3")
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error").value("practice_position_not_found"));
        }
        assertThat(attempts()).isEmpty();
    }

    @Test
    void noStockfishIs503EngineUnavailable() throws Exception {
        when(enginePool.ensureAvailable()).thenReturn(false);

        check(game2, 3, "b1c3")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("engine_unavailable"));
        // The best move needs no engine, so it still works.
        check(game2, 3, "g1f3").andExpect(status().isOk());
    }

    @Test
    void noFreeEngineIs503EngineBusy() throws Exception {
        when(enginePool.borrow(any(Duration.class))).thenReturn(null);

        check(game2, 3, "b1c3")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("engine_busy"))
                .andExpect(jsonPath("$.message").value("The engine is busy analyzing games. Try again in a moment."));
        verify(enginePool).borrow(Duration.ofSeconds(15));
        assertThat(attempts()).isEmpty();
    }

    private ResultActions check(long gameId, int ply, String uci) throws Exception {
        return mockMvc.perform(post("/api/practice/check")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"gameId\": " + gameId + ", \"ply\": " + ply + ", \"uci\": \"" + uci + "\"}"));
    }

    private List<Map<String, Object>> attempts() {
        return jdbcTemplate.queryForList("SELECT game_id, ply, uci, result FROM practice_attempts ORDER BY id");
    }

    private long gameId(int n) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM games WHERE source_game_id = ?", Long.class, "practice-" + n);
    }
}
