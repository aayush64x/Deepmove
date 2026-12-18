package app.deepmove.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import app.deepmove.analysis.AnalysisConfigRepository;
import app.deepmove.engine.EnginePool;
import app.deepmove.engine.EngineSettings;
import app.deepmove.importer.ChessComClient;
import app.deepmove.importer.ChessComFixtures;
import app.deepmove.importer.GameImporter;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The analysis endpoints and the analysis fields of the games endpoints.
// The engine pool is a mock and the worker is off (see pom.xml), so jobs stay queued
// and evals are written straight into the database.
@SpringBootTest
@AutoConfigureMockMvc
class AnalysisControllerTest {

    private static final String WHITE_WIN_UUID = "5f1c0a2e-d93b-11f1-9c11-6cfe544c0428";
    private static final String BLACK_WIN_UUID = "b2e85c16-db96-11f1-b044-6cfe544c0428";
    private static final EngineSettings SETTINGS = new EngineSettings("stockfish", 18, 10000, 1, 128, 2);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private GameImporter gameImporter;

    @Autowired
    private AnalysisConfigRepository configRepository;

    @MockitoBean
    private ChessComClient chessComClient;

    @MockitoBean
    private EnginePool enginePool;

    private long whiteGameId;
    private long blackGameId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM games");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('DeepmoveTester')");
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM users", Long.class);
        gameImporter.importGame(userId, "DeepmoveTester", ChessComFixtures.gameWithUuid(WHITE_WIN_UUID));
        gameImporter.importGame(userId, "DeepmoveTester", ChessComFixtures.gameWithUuid(BLACK_WIN_UUID));
        whiteGameId = gameId(WHITE_WIN_UUID);
        blackGameId = gameId(BLACK_WIN_UUID);

        engineIsAvailable(true);
        when(enginePool.getEngineName()).thenReturn("Stockfish Test");
        when(enginePool.getSettings()).thenReturn(SETTINGS);
    }

    @Test
    void requestAnalysisQueuesTheGame() throws Exception {
        mockMvc.perform(post("/api/games/" + whiteGameId + "/analysis"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.gameId").value(whiteGameId))
                .andExpect(jsonPath("$.analysisStatus").value("queued"));

        mockMvc.perform(get("/api/games/" + whiteGameId))
                .andExpect(jsonPath("$.analysisStatus").value("queued"));
    }

    @Test
    void requestingAPendingGameAgainIsAConflict() throws Exception {
        mockMvc.perform(post("/api/games/" + whiteGameId + "/analysis")).andExpect(status().isAccepted());

        mockMvc.perform(post("/api/games/" + whiteGameId + "/analysis"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("analysis_pending"));
    }

    @Test
    void cancelReturnsHowManyGamesWereCancelled() throws Exception {
        mockMvc.perform(post("/api/analysis/queue-unanalyzed")).andExpect(status().isAccepted());
        // Cancelling needs no engine.
        engineIsAvailable(false);

        mockMvc.perform(post("/api/analysis/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelled").value(2));

        mockMvc.perform(get("/api/games/" + whiteGameId))
                .andExpect(jsonPath("$.analysisStatus").value("not_analyzed"));
        mockMvc.perform(post("/api/analysis/cancel"))
                .andExpect(jsonPath("$.cancelled").value(0));
    }

    @Test
    void requestingAnUnknownGameIsNotFound() throws Exception {
        mockMvc.perform(post("/api/games/999999/analysis"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("game_not_found"));
    }

    @Test
    void analyzedGameIsOnlyAnalyzedAgainWhenEngineSettingsChanged() throws Exception {
        long configId = configRepository.findOrCreate("Stockfish Test", SETTINGS);
        storeAnalysis(whiteGameId, configId);

        mockMvc.perform(post("/api/games/" + whiteGameId + "/analysis"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.analysisStatus").value("analyzed"));

        when(enginePool.getSettings()).thenReturn(new EngineSettings("stockfish", 22, 10000, 1, 128, 2));
        mockMvc.perform(post("/api/games/" + whiteGameId + "/analysis"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.analysisStatus").value("queued"));
    }

    @Test
    void queueUnanalyzedQueuesNotAnalyzedAndFailedGames() throws Exception {
        jdbcTemplate.update("UPDATE games SET analysis_status = 'failed' WHERE id = ?", blackGameId);

        mockMvc.perform(post("/api/analysis/queue-unanalyzed"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.queued").value(2));

        // Nothing left to queue.
        mockMvc.perform(post("/api/analysis/queue-unanalyzed"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.queued").value(0));
    }

    @Test
    void statusShowsTheQueue() throws Exception {
        mockMvc.perform(post("/api/games/" + whiteGameId + "/analysis")).andExpect(status().isAccepted());
        jdbcTemplate.update("UPDATE games SET analysis_status = 'failed' WHERE id = ?", blackGameId);

        mockMvc.perform(get("/api/analysis/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.engineAvailable").value(true))
                .andExpect(jsonPath("$.engineName").value("Stockfish Test"))
                .andExpect(jsonPath("$.queued").value(1))
                .andExpect(jsonPath("$.failed").value(1))
                .andExpect(jsonPath("$.running", hasSize(0)));
    }

    @Test
    void missingEngineGives503ExceptForStatus() throws Exception {
        engineIsAvailable(false);
        when(enginePool.getEngineName()).thenReturn(null);

        mockMvc.perform(post("/api/games/" + whiteGameId + "/analysis"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("engine_unavailable"))
                .andExpect(jsonPath("$.message")
                        .value("Stockfish was not found. Install it with: brew install stockfish"));
        mockMvc.perform(post("/api/analysis/queue-unanalyzed"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("engine_unavailable"));
        mockMvc.perform(post("/api/analysis/reclassify"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("engine_unavailable"));

        mockMvc.perform(get("/api/analysis/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.engineAvailable").value(false))
                .andExpect(jsonPath("$.engineName").value(nullValue()));
    }

    @Test
    void gamesHaveNoAnalysisBeforeAnalyzing() throws Exception {
        mockMvc.perform(get("/api/games"))
                .andExpect(jsonPath("$.games[0].playerMistakes").value(nullValue()));
        mockMvc.perform(get("/api/games/" + whiteGameId))
                .andExpect(jsonPath("$.initialEval").value(nullValue()))
                .andExpect(jsonPath("$.plies[0].analysis").value(nullValue()));
    }

    @Test
    void reclassifyLabelsStoredEvalsAndGamesShowThem() throws Exception {
        long configId = configRepository.findOrCreate("Stockfish Test", SETTINGS);
        storeAnalysis(whiteGameId, configId);

        mockMvc.perform(post("/api/analysis/reclassify"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.movesRelabelled").value(13));

        // The player (White) blundered once, at ply 3.
        mockMvc.perform(get("/api/games"))
                .andExpect(jsonPath("$.games[1].id").value(whiteGameId))
                .andExpect(jsonPath("$.games[1].analysisStatus").value("analyzed"))
                .andExpect(jsonPath("$.games[1].playerMistakes.inaccuracies").value(0))
                .andExpect(jsonPath("$.games[1].playerMistakes.mistakes").value(0))
                .andExpect(jsonPath("$.games[1].playerMistakes.blunders").value(1))
                .andExpect(jsonPath("$.games[0].playerMistakes").value(nullValue()));

        mockMvc.perform(get("/api/games/" + whiteGameId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.initialEval.cp").value(20))
                .andExpect(jsonPath("$.initialEval.mate").value(nullValue()))
                // Ply 1: 1.e4 was the engine's move.
                .andExpect(jsonPath("$.plies[0].analysis.evalAfter.cp").value(20))
                .andExpect(jsonPath("$.plies[0].analysis.bestUci").value("e2e4"))
                .andExpect(jsonPath("$.plies[0].analysis.bestSan").value("e4"))
                .andExpect(jsonPath("$.plies[0].analysis.bestLine", hasSize(3)))
                .andExpect(jsonPath("$.plies[0].analysis.bestLine[2]").value("Nf3"))
                .andExpect(jsonPath("$.plies[0].analysis.label").value("best"))
                .andExpect(jsonPath("$.plies[0].analysis.winLoss").value(0.0))
                // Ply 3: from +0.20 to -4.00.
                .andExpect(jsonPath("$.plies[2].analysis.evalAfter.cp").value(-400))
                .andExpect(jsonPath("$.plies[2].analysis.winBefore").value(51.8))
                .andExpect(jsonPath("$.plies[2].analysis.winAfter").value(18.7))
                .andExpect(jsonPath("$.plies[2].analysis.winLoss").value(33.1))
                .andExpect(jsonPath("$.plies[2].analysis.label").value("blunder"))
                .andExpect(jsonPath("$.plies[2].analysis.flags", hasSize(0)))
                // Ply 13 is checkmate: mate 0, cp null.
                .andExpect(jsonPath("$.plies[12].analysis.evalAfter.mate").value(0))
                .andExpect(jsonPath("$.plies[12].analysis.evalAfter.cp").value(nullValue()))
                .andExpect(jsonPath("$.plies[12].analysis.winAfter").value(100.0));
    }

    private void engineIsAvailable(boolean available) {
        when(enginePool.ensureAvailable()).thenReturn(available);
        when(enginePool.isAvailable()).thenReturn(available);
    }

    // Fake evals for the 13-ply white win (14 positions): +0.20 until White's 2nd move drops to -4.00,
    // then -4.00 until the final position, which is checkmate. Marks the game analyzed with no labels yet.
    private void storeAnalysis(long gameId, long configId) {
        for (int ply = 0; ply <= 13; ply++) {
            Integer cp = ply < 3 ? Integer.valueOf(20) : Integer.valueOf(-400);
            Integer mate = null;
            if (ply == 13) {
                cp = null;
                mate = 0;
            }
            String bestUci = ply == 0 ? "e2e4" : "a2a3";
            String pvSan = ply == 0 ? "e4 e5 Nf3" : "a3";
            jdbcTemplate.update("""
                    INSERT INTO position_evals (game_id, ply, config_id, cp, mate, depth_reached, best_uci, pv, pv_san)
                    VALUES (?, ?, ?, ?, ?, 18, ?, ?, ?)
                    """, gameId, ply, configId, cp, mate, bestUci, bestUci, pvSan);
        }
        jdbcTemplate.update("UPDATE games SET analysis_status = 'analyzed', analysis_config_id = ? WHERE id = ?",
                configId, gameId);
    }

    private long gameId(String uuid) {
        return jdbcTemplate.queryForObject("SELECT id FROM games WHERE source_game_id = ?", Long.class, uuid);
    }
}
