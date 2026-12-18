package app.deepmove.weaknesses;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import app.deepmove.analysis.AnalysisConfigRepository;
import app.deepmove.engine.EngineSettings;
import app.deepmove.importer.ChessComClient;
import io.github.wolfraam.chessgame.ChessGame;
import io.github.wolfraam.chessgame.notation.NotationType;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The weakness endpoints, and the motifs added to the game review and practice, on games written
// straight into the tables. The player is White in every game.
//   games 1-3 (days 1-3): 1. d4 e5 2. Bf4?? exf4, a blunder: the bishop is left hanging.
//   game 4 (day 4): analyzed, no mistakes.
//   game 5 (day 5): not analyzed.
@SpringBootTest
@AutoConfigureMockMvc
class WeaknessControllerTest {

    private static final int CLASSIFIER_VERSION = 1;   // deepmove.classifier.version in application.yml
    private static final Instant DAY_ONE = Instant.parse("2026-11-01T19:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AnalysisConfigRepository configRepository;

    @MockitoBean
    private ChessComClient chessComClient;

    private long userId;
    private long configId;
    private long game3;

    @BeforeEach
    void seedGames() {
        jdbcTemplate.update("DELETE FROM games");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('DeepmoveTester')");
        userId = jdbcTemplate.queryForObject("SELECT id FROM users", Long.class);
        configId = configRepository.findOrCreate("Weakness test engine",
                new EngineSettings("stockfish", 18, 10000, 1, 128, 2));

        for (int n = 1; n <= 3; n++) {
            long gameId = insertGame(n, true, "d4", "e5", "Bf4", "exf4");
            insertPositionEval(gameId, 2, "d4e5 b8c6 g1f3");
            insertPositionEval(gameId, 3, "e5f4 e2e3 f4e3 f2e3");
            insertMoveAnalysis(gameId, 3, 50.0, 30.0, "blunder");
            game3 = gameId;
        }
        long game4 = insertGame(4, true, "d4", "d5");
        insertMoveAnalysis(game4, 1, 50.0, 0.0, "best");
        insertGame(5, false, "d4", "e5", "Bf4", "exf4");
    }

    @Test
    void scanFindsTheHangingBishopInEveryAnalyzedGame() throws Exception {
        mockMvc.perform(post("/api/weaknesses/scan"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gamesScanned").value(4))
                .andExpect(jsonPath("$.findings").value(3));

        // Scanning again replaces the findings instead of adding to them.
        mockMvc.perform(post("/api/weaknesses/scan"))
                .andExpect(jsonPath("$.findings").value(3));
    }

    @Test
    void profileCountsARecurringWeakness() throws Exception {
        mockMvc.perform(post("/api/weaknesses/scan"));

        mockMvc.perform(get("/api/weaknesses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.detectorVersion").value(MotifDetector.VERSION))
                .andExpect(jsonPath("$.gamesAnalyzed").value(4))
                .andExpect(jsonPath("$.gamesScanned").value(4))
                .andExpect(jsonPath("$.recentGames").value(4))
                .andExpect(jsonPath("$.motifs", hasSize(7)))
                .andExpect(jsonPath("$.motifs[0].motif").value("hanging_piece"))
                .andExpect(jsonPath("$.motifs[0].status").value("recurring"))
                .andExpect(jsonPath("$.motifs[0].occurrences").value(3))
                .andExpect(jsonPath("$.motifs[0].confirmed").value(3))
                .andExpect(jsonPath("$.motifs[0].confidence").value("confirmed"))
                .andExpect(jsonPath("$.motifs[0].games").value(3))
                .andExpect(jsonPath("$.motifs[0].ratePerGame").value(0.75))
                .andExpect(jsonPath("$.motifs[0].olderRatePerGame").doesNotExist())
                .andExpect(jsonPath("$.motifs[0].trend").doesNotExist())
                .andExpect(jsonPath("$.motifs[0].averageWinLoss").value(30.0))
                .andExpect(jsonPath("$.motifs[0].firstSeen").value("2026-11-01T19:00:00Z"))
                .andExpect(jsonPath("$.motifs[0].lastSeen").value("2026-11-03T19:00:00Z"))
                .andExpect(jsonPath("$.motifs[0].examples", hasSize(3)))
                .andExpect(jsonPath("$.motifs[0].examples[0].gameId").value(game3))
                .andExpect(jsonPath("$.motifs[0].examples[0].ply").value(3))
                .andExpect(jsonPath("$.motifs[0].examples[0].moveNumber").value(2))
                .andExpect(jsonPath("$.motifs[0].examples[0].san").value("Bf4"))
                .andExpect(jsonPath("$.motifs[0].examples[0].label").value("blunder"))
                .andExpect(jsonPath("$.motifs[0].examples[0].detail").value("exf4 wins your bishop on f4"))
                .andExpect(jsonPath("$.motifs[0].examples[0].opponentUsername").value("opponent3"))
                .andExpect(jsonPath("$.motifs[1].status").value("not_seen"))
                .andExpect(jsonPath("$.motifs[1].motif").value("allowed_fork"))
                .andExpect(jsonPath("$.motifs[1].confidence").doesNotExist());
    }

    @Test
    void unscannedGamesAreNotCounted() throws Exception {
        mockMvc.perform(get("/api/weaknesses"))
                .andExpect(jsonPath("$.gamesAnalyzed").value(4))
                .andExpect(jsonPath("$.gamesScanned").value(0))
                .andExpect(jsonPath("$.motifs[0].status").value("not_seen"))
                .andExpect(jsonPath("$.motifs[0].ratePerGame").value(0.0));
    }

    @Test
    void gameReviewShowsTheMotifsOfAMove() throws Exception {
        mockMvc.perform(post("/api/weaknesses/scan"));

        mockMvc.perform(get("/api/games/" + game3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plies[2].analysis.motifs", hasSize(1)))
                .andExpect(jsonPath("$.plies[2].analysis.motifs[0].motif").value("hanging_piece"))
                .andExpect(jsonPath("$.plies[2].analysis.motifs[0].confidence").value("confirmed"))
                .andExpect(jsonPath("$.plies[2].analysis.motifs[0].detail").value("exf4 wins your bishop on f4"));
    }

    @Test
    void practiceFiltersByMotif() throws Exception {
        mockMvc.perform(post("/api/weaknesses/scan"));

        mockMvc.perform(get("/api/practice/positions?motif=hanging_piece"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].motifs[0].motif").value("hanging_piece"));
        mockMvc.perform(get("/api/practice/positions?motif=allowed_fork"))
                .andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/practice/positions?motif=nonsense"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("unknown_motif"));
    }

    // Game n is played on day n against "opponent" + n. `analyzed` sets the game's analysis config.
    private long insertGame(int n, boolean analyzed, String... sans) {
        long gameId = jdbcTemplate.queryForObject("""
                INSERT INTO games (user_id, source, source_game_id, pgn, player_color, white_username,
                                   black_username, player_result, played_at, ply_count, initial_fen)
                VALUES (?, 'chesscom', ?, '', 'white', 'DeepmoveTester', ?, 'loss', ?, ?, ?)
                RETURNING id
                """, Long.class,
                userId, "weakness-" + n, "opponent" + n,
                Timestamp.from(DAY_ONE.plus(n - 1, ChronoUnit.DAYS)), sans.length, ChessGame.STANDARD_INITIAL_FEN);
        if (analyzed) {
            jdbcTemplate.update("UPDATE games SET analysis_config_id = ?, analysis_status = 'analyzed' WHERE id = ?",
                    configId, gameId);
        }
        ChessGame board = new ChessGame();
        for (int ply = 1; ply <= sans.length; ply++) {
            String fenBefore = board.getFen();
            board.playMove(NotationType.SAN, sans[ply - 1]);
            jdbcTemplate.update("""
                    INSERT INTO moves (game_id, ply, color, san, uci, fen_before, fen_after)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, gameId, ply, ply % 2 == 1 ? "white" : "black", sans[ply - 1],
                    board.getLastMove().toUci(), fenBefore, board.getFen());
        }
        return gameId;
    }

    private void insertMoveAnalysis(long gameId, int ply, double winBefore, double winLoss, String label) {
        jdbcTemplate.update("""
                INSERT INTO move_analyses (game_id, ply, config_id, classifier_version,
                                           win_before, win_after, win_loss, label)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, gameId, ply, configId, CLASSIFIER_VERSION, winBefore, winBefore - winLoss, winLoss, label);
    }

    // The engine's verdict on position `ply` (the position after ply moves), with its line in UCI.
    private void insertPositionEval(long gameId, int ply, String pv) {
        jdbcTemplate.update("""
                INSERT INTO position_evals (game_id, ply, config_id, cp, depth_reached, best_uci, pv, pv_san)
                VALUES (?, ?, ?, 20, 18, ?, ?, '')
                """, gameId, ply, configId, pv.split(" ")[0], pv);
    }
}
