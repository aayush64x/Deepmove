package app.deepmove.drills;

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

import app.deepmove.engine.EngineException;
import app.deepmove.engine.EnginePool;
import app.deepmove.engine.Eval;
import app.deepmove.engine.PositionAnalysis;
import app.deepmove.engine.UciEngine;
import app.deepmove.importer.ChessComClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The drill endpoints with a mocked engine pool and engine, so no Stockfish is needed
// (see DrillStockfishIntegrationTest for the real engine).
@SpringBootTest
@AutoConfigureMockMvc
class DrillControllerTest {

    // The "queen-mate" drill: White Qd1 and Ke1 against the black king on e5.
    private static final String QUEEN_MATE = "8/8/8/4k3/8/8/8/3QK3 w - - 0 1";
    private static final String AFTER_QD4 = "8/8/8/4k3/3Q4/8/8/4K3 b - - 1 1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private ChessComClient chessComClient;

    @MockitoBean
    private EnginePool enginePool;

    private final UciEngine engine = mock(UciEngine.class);

    @BeforeEach
    void setUp() {
        // Drill sessions belong to the current player, so there must be one.
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('DeepmoveTester')");
        when(enginePool.ensureAvailable()).thenReturn(true);
        when(enginePool.borrow(any(Duration.class))).thenReturn(engine);
    }

    @Test
    void listsEveryDrillInFileOrderWithTheBestResult() throws Exception {
        insertFinished("queen-mate", "failed");
        insertFinished("queen-mate", "success");
        insertFinished("rook-mate", "failed");
        // Unfinished sessions do not count.
        jdbcTemplate.update("INSERT INTO drill_sessions (user_id, drill_id) VALUES ((SELECT id FROM users), 'two-rooks')");

        int drillCount = new DrillCatalog().all().size();
        mockMvc.perform(get("/api/drills"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(drillCount)))
                .andExpect(jsonPath("$[0].id").value("queen-mate"))
                .andExpect(jsonPath("$[0].title").value("Queen and king mate"))
                .andExpect(jsonPath("$[0].category").value("basic-mates"))
                .andExpect(jsonPath("$[0].fen").value(QUEEN_MATE))
                .andExpect(jsonPath("$[0].playerColor").value("white"))
                .andExpect(jsonPath("$[0].goal").value("win"))
                .andExpect(jsonPath("$[0].hint").isString())
                .andExpect(jsonPath("$[0].bestResult").value("success"))
                .andExpect(jsonPath("$[0].finishedSessions").value(2))
                .andExpect(jsonPath("$[2].id").value("rook-mate"))
                .andExpect(jsonPath("$[2].bestResult").value("failed"))
                .andExpect(jsonPath("$[2].finishedSessions").value(1))
                .andExpect(jsonPath("$[4].id").value("two-rooks"))
                .andExpect(jsonPath("$[4].bestResult").isEmpty())
                .andExpect(jsonPath("$[4].finishedSessions").value(0));
    }

    @Test
    void startingASessionGivesTheDrillsPosition() throws Exception {
        mockMvc.perform(post("/api/drills/queen-mate/sessions"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sessionId").isNumber())
                .andExpect(jsonPath("$.drillId").value("queen-mate"))
                .andExpect(jsonPath("$.fen").value(QUEEN_MATE))
                .andExpect(jsonPath("$.playerColor").value("white"))
                .andExpect(jsonPath("$.goal").value("win"));

        mockMvc.perform(post("/api/drills/no-such-drill/sessions"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("drill_not_found"));
    }

    @Test
    void theEngineRepliesAndTheMovesAreStored() throws Exception {
        long sessionId = startSession("queen-mate");
        when(engine.analyse(AFTER_QD4, DrillService.REPLY_DEPTH, DrillService.REPLY_TIME_MS))
                .thenReturn(new PositionAnalysis(Eval.ofMate(9), 22, "e5e6", List.of("e5e6")));

        move(sessionId, "d1d4")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.yourMove.uci").value("d1d4"))
                .andExpect(jsonPath("$.yourMove.san").value("Qd4+"))
                .andExpect(jsonPath("$.reply.uci").value("e5e6"))
                .andExpect(jsonPath("$.reply.san").value("Ke6"))
                .andExpect(jsonPath("$.fen").value("8/8/4k3/8/3Q4/8/8/4K3 w - - 2 2"))
                .andExpect(jsonPath("$.outcome").isEmpty())
                .andExpect(jsonPath("$.goalSlipped").value(false));

        verify(enginePool).release(engine);
        assertThat(session(sessionId)).containsEntry("moves", "d1d4 e5e6").containsEntry("result", null);
    }

    @Test
    void droppingFromWinningToDrawnIsReportedOnceAsASlip() throws Exception {
        long sessionId = startSession("queen-mate");
        when(engine.analyse(anyString(), anyInt(), anyInt()))
                .thenReturn(new PositionAnalysis(Eval.ofCentipawns(0), 22, "e5e6", List.of("e5e6")));

        move(sessionId, "d1d4").andExpect(jsonPath("$.goalSlipped").value(true));
        // Still out of reach: not a new slip.
        when(engine.analyse(anyString(), anyInt(), anyInt()))
                .thenReturn(new PositionAnalysis(Eval.ofCentipawns(0), 22, "e6e5", List.of("e6e5")));
        move(sessionId, "d4d3").andExpect(jsonPath("$.goalSlipped").value(false));

        assertThat(session(sessionId)).containsEntry("slipped", true).containsEntry("goal_in_reach", false);
    }

    @Test
    void aMatingMoveEndsTheDrillWithoutAnEngineReply() throws Exception {
        // Two rooks ladder: 1. Ra5 Kc6 2. Rh6+ Kb7 3. Rh7+ Kb8 4. Rg5 Kc8, and the player mates with 5. Rg8#.
        long sessionId = startSession("two-rooks");
        jdbcTemplate.update("UPDATE drill_sessions SET moves = ? WHERE id = ?",
                "a1a5 d6c6 h1h6 c6b7 h6h7 b7b8 a5g5 b8c8", sessionId);

        move(sessionId, "g5g8")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.yourMove.san").value("Rg8#"))
                .andExpect(jsonPath("$.reply").isEmpty())
                .andExpect(jsonPath("$.outcome.reason").value("checkmate"))
                .andExpect(jsonPath("$.outcome.winner").value("white"))
                .andExpect(jsonPath("$.outcome.result").value("success"))
                .andExpect(jsonPath("$.goalSlipped").value(false));

        verify(enginePool, never()).borrow(any(Duration.class));
        assertThat(session(sessionId)).containsEntry("result", "success").containsEntry("end_reason", "checkmate");

        move(sessionId, "g8g1")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("drill_session_over"));
    }

    @Test
    void anEngineReplyThatEndsTheGameIsTheOutcome() throws Exception {
        // Draw goal as Black. The kings step back and forth; the engine's reply 4. Kb5 brings the start
        // position back for the third time.
        long sessionId = startSession("c-pawn-draw");
        jdbcTemplate.update("UPDATE drill_sessions SET moves = ? WHERE id = ?",
                "c8c7 b5b4 c7c8 b4b5 c8c7 b5b4", sessionId);
        when(engine.analyse(anyString(), anyInt(), anyInt()))
                .thenReturn(new PositionAnalysis(Eval.ofCentipawns(0), 22, "b4b5", List.of("b4b5")));

        move(sessionId, "c7c8")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply.san").value("Kb5"))
                .andExpect(jsonPath("$.outcome.reason").value("threefold_repetition"))
                .andExpect(jsonPath("$.outcome.winner").isEmpty())
                .andExpect(jsonPath("$.outcome.result").value("success"));
        assertThat(session(sessionId)).containsEntry("result", "success");
    }

    @Test
    void illegalMovesAre400AndNothingIsStored() throws Exception {
        long sessionId = startSession("queen-mate");
        for (String uci : new String[] { "d1h5x", "e1e3", "", "zz", "e5e4" }) {
            move(sessionId, uci)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("illegal_move"));
        }
        assertThat(session(sessionId)).containsEntry("moves", "");
    }

    @Test
    void unknownSessionIs404() throws Exception {
        move(123456789, "d1d4")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("drill_session_not_found"));
    }

    @Test
    void engineProblemsAre503AndTheMoveIsNotKept() throws Exception {
        long sessionId = startSession("queen-mate");

        when(engine.analyse(anyString(), anyInt(), anyInt())).thenThrow(new EngineException("crashed"));
        move(sessionId, "d1d4")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("engine_error"));
        verify(enginePool).release(engine);

        when(enginePool.borrow(any(Duration.class))).thenReturn(null);
        move(sessionId, "d1d4").andExpect(jsonPath("$.error").value("engine_busy"));

        when(enginePool.ensureAvailable()).thenReturn(false);
        move(sessionId, "d1d4").andExpect(jsonPath("$.error").value("engine_unavailable"));

        assertThat(session(sessionId)).containsEntry("moves", "");
        verify(engine, never()).analyse(eq(QUEEN_MATE), anyInt(), anyInt());
    }

    private long startSession(String drillId) throws Exception {
        String body = mockMvc.perform(post("/api/drills/" + drillId + "/sessions"))
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll(".*\"sessionId\":(\\d+).*", "$1"));
    }

    private ResultActions move(long sessionId, String uci) throws Exception {
        return mockMvc.perform(post("/api/drills/sessions/" + sessionId + "/moves")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"uci\": \"" + uci + "\"}"));
    }

    private void insertFinished(String drillId, String result) {
        jdbcTemplate.update("""
                INSERT INTO drill_sessions (user_id, drill_id, result, end_reason, finished_at)
                VALUES ((SELECT id FROM users), ?, ?, 'checkmate', now())
                """, drillId, result);
    }

    private Map<String, Object> session(long sessionId) {
        return jdbcTemplate.queryForMap(
                "SELECT moves, result, end_reason, slipped, goal_in_reach FROM drill_sessions WHERE id = ?",
                sessionId);
    }
}
