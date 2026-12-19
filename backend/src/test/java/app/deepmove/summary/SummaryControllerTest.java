package app.deepmove.summary;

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

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// GET /api/summary on a small dataset written straight into the tables.
//
// Games 1..12 (game 12 played last) are analyzed. Every game has 4 plies and the player is White,
// so the player's moves are plies 1 and 3. Every opponent move is a 50-point blunder, which must
// never show up in the numbers.
//   ply 1: 2.0 "good"            (game 12: 12.0 "mistake")
//   ply 3: games 1 and 2: 30.0 and 40.0 "blunder"; games 3..12: 6.0 "inaccuracy"
// Game 13 is not analyzed. Game 14 only has labels of an old classifier version (60-point blunder),
// so it counts as not analyzed. Both are played after game 12.
@SpringBootTest
@AutoConfigureMockMvc
class SummaryControllerTest {

    private static final Instant DAY_ONE = Instant.parse("2026-11-01T19:00:00Z");
    private static final int CURRENT_CLASSIFIER_VERSION = 1;   // deepmove.classifier.version in application.yml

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

    @BeforeEach
    void emptyTables() {
        jdbcTemplate.update("DELETE FROM games");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('DeepmoveTester')");
        userId = jdbcTemplate.queryForObject("SELECT id FROM users", Long.class);
        configId = configRepository.findOrCreate("Summary test engine",
                new EngineSettings("stockfish", 18, 10000, 1, 128, 2));
    }

    @Test
    void emptyDatabaseGivesZerosAndNulls() throws Exception {
        mockMvc.perform(get("/api/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.record.wins").value(0))
                .andExpect(jsonPath("$.record.losses").value(0))
                .andExpect(jsonPath("$.record.draws").value(0))
                .andExpect(jsonPath("$.gamesAnalyzed").value(0))
                .andExpect(jsonPath("$.allGames.games").value(0))
                .andExpect(jsonPath("$.allGames.averageWinLossPerMove").value(nullValue()))
                .andExpect(jsonPath("$.allGames.blundersPerGame").value(nullValue()))
                .andExpect(jsonPath("$.allGames.mistakesPerGame").value(nullValue()))
                .andExpect(jsonPath("$.allGames.inaccuraciesPerGame").value(nullValue()))
                .andExpect(jsonPath("$.last10.games").value(0))
                .andExpect(jsonPath("$.last10.averageWinLossPerMove").value(nullValue()))
                .andExpect(jsonPath("$.biggestBlunders", hasSize(0)))
                .andExpect(jsonPath("$.ratingHistory", hasSize(0)))
                .andExpect(jsonPath("$.progress", hasSize(0)));
    }

    @Test
    void progressCutsTheGamesIntoBlocksOf10() throws Exception {
        seedGames();
        // Practice on game 1's ply 3. Game n is played on Nov n at 19:00 UTC.
        insertPracticeTry("2026-11-05T20:00:00Z", "miss");
        insertPracticeTry("2026-11-05T20:05:00Z", "best");   // the same day again: not counted
        insertPracticeTry("2026-11-12T20:00:00Z", "good");   // after game 11: second block
        insertPracticeTry("2026-11-13T20:00:00Z", "miss");

        mockMvc.perform(get("/api/summary"))
                .andExpect(jsonPath("$.progress", hasSize(2)))
                .andExpect(jsonPath("$.progress[0].fromGame").value(1))
                .andExpect(jsonPath("$.progress[0].toGame").value(10))
                .andExpect(jsonPath("$.progress[0].firstPlayedAt").value("2026-11-01T19:00:00Z"))
                .andExpect(jsonPath("$.progress[0].lastPlayedAt").value("2026-11-10T19:00:00Z"))
                .andExpect(jsonPath("$.progress[0].games").value(10))
                .andExpect(jsonPath("$.progress[0].winRate").value(30.0))                 // games 3, 6, 9
                .andExpect(jsonPath("$.progress[0].analyzedGames").value(10))
                .andExpect(jsonPath("$.progress[0].blundersPerGame").value(0.2))
                .andExpect(jsonPath("$.progress[0].averageWinLossPerMove").value(6.9))   // 138 / 20 moves
                .andExpect(jsonPath("$.progress[0].practiceTries").value(1))
                .andExpect(jsonPath("$.progress[0].practiceAccuracy").value(0.0))
                // Games 11 to 14: 13 is not analyzed, 14 only with an old classifier version.
                .andExpect(jsonPath("$.progress[1].fromGame").value(11))
                .andExpect(jsonPath("$.progress[1].toGame").value(14))
                .andExpect(jsonPath("$.progress[1].games").value(4))
                .andExpect(jsonPath("$.progress[1].winRate").value(25.0))                // game 12
                .andExpect(jsonPath("$.progress[1].analyzedGames").value(2))
                .andExpect(jsonPath("$.progress[1].blundersPerGame").value(0.0))
                .andExpect(jsonPath("$.progress[1].averageWinLossPerMove").value(6.5))   // 26 / 4 moves
                .andExpect(jsonPath("$.progress[1].practiceTries").value(2))
                .andExpect(jsonPath("$.progress[1].practiceAccuracy").value(50.0));
    }

    @Test
    void noPracticeGivesNoAccuracy() throws Exception {
        insertGame(1);

        mockMvc.perform(get("/api/summary"))
                .andExpect(jsonPath("$.progress", hasSize(1)))
                .andExpect(jsonPath("$.progress[0].analyzedGames").value(0))
                .andExpect(jsonPath("$.progress[0].blundersPerGame").value(nullValue()))
                .andExpect(jsonPath("$.progress[0].practiceTries").value(0))
                .andExpect(jsonPath("$.progress[0].practiceAccuracy").value(nullValue()));
    }

    private void insertPracticeTry(String at, String result) {
        jdbcTemplate.update("INSERT INTO practice_attempts (game_id, ply, uci, result, created_at) VALUES (?, 3, 'a1a2', ?, ?)",
                gameId(1), result, Timestamp.from(java.time.Instant.parse(at)));
    }

    @Test
    void summaryOfTheSeededGames() throws Exception {
        seedGames();

        mockMvc.perform(get("/api/summary"))
                .andExpect(status().isOk())
                // Results: game n is a win when n % 3 == 0, a draw for game 1, else a loss.
                .andExpect(jsonPath("$.record.wins").value(4))
                .andExpect(jsonPath("$.record.losses").value(9))
                .andExpect(jsonPath("$.record.draws").value(1))
                .andExpect(jsonPath("$.gamesAnalyzed").value(12))
                // (12 * 2.0 + 10.0 + 30 + 40 + 10 * 6.0) / 24 moves = 6.83
                .andExpect(jsonPath("$.allGames.games").value(12))
                .andExpect(jsonPath("$.allGames.averageWinLossPerMove").value(6.8))
                .andExpect(jsonPath("$.allGames.blundersPerGame").value(0.2))      // 2 / 12
                .andExpect(jsonPath("$.allGames.mistakesPerGame").value(0.1))      // 1 / 12
                .andExpect(jsonPath("$.allGames.inaccuraciesPerGame").value(0.8))  // 10 / 12
                // Games 3..12: (10 * 2.0 + 10.0 + 10 * 6.0) / 20 moves = 4.5
                .andExpect(jsonPath("$.last10.games").value(10))
                .andExpect(jsonPath("$.last10.averageWinLossPerMove").value(4.5))
                .andExpect(jsonPath("$.last10.blundersPerGame").value(0.0))
                .andExpect(jsonPath("$.last10.mistakesPerGame").value(0.1))
                .andExpect(jsonPath("$.last10.inaccuraciesPerGame").value(1.0))
                // Largest first; opponent blunders and old-version labels left out.
                .andExpect(jsonPath("$.biggestBlunders", hasSize(2)))
                .andExpect(jsonPath("$.biggestBlunders[0].gameId").value(gameId(2)))
                .andExpect(jsonPath("$.biggestBlunders[0].ply").value(3))
                .andExpect(jsonPath("$.biggestBlunders[0].san").value("Qh5"))
                .andExpect(jsonPath("$.biggestBlunders[0].bestSan").value("Nf3"))
                .andExpect(jsonPath("$.biggestBlunders[0].winLoss").value(40.0))
                .andExpect(jsonPath("$.biggestBlunders[0].playedAt").value("2026-11-02T19:00:00Z"))
                .andExpect(jsonPath("$.biggestBlunders[0].opponentUsername").value("opponent2"))
                .andExpect(jsonPath("$.biggestBlunders[1].gameId").value(gameId(1)))
                .andExpect(jsonPath("$.biggestBlunders[1].winLoss").value(30.0))
                .andExpect(jsonPath("$.biggestBlunders[1].bestSan").value(nullValue()))
                // Every game, oldest first; the player's rating is 400 + n.
                .andExpect(jsonPath("$.ratingHistory", hasSize(14)))
                .andExpect(jsonPath("$.ratingHistory[0].playedAt").value("2026-11-01T19:00:00Z"))
                .andExpect(jsonPath("$.ratingHistory[0].rating").value(401))
                .andExpect(jsonPath("$.ratingHistory[13].rating").value(414));
    }

    @Test
    void last10TakesTheMostRecentlyPlayedGamesNotTheLastImported() throws Exception {
        seedGames();
        // Game 1 (with its 30-point blunder) is now the newest game.
        jdbcTemplate.update("UPDATE games SET played_at = ? WHERE id = ?",
                Timestamp.from(DAY_ONE.plus(100, ChronoUnit.DAYS)), gameId(1));

        // Games 1 and 4..12: (10 * 2.0 + 10.0 + 30 + 9 * 6.0) / 20 = 5.7
        mockMvc.perform(get("/api/summary"))
                .andExpect(jsonPath("$.last10.games").value(10))
                .andExpect(jsonPath("$.last10.averageWinLossPerMove").value(5.7))
                .andExpect(jsonPath("$.last10.blundersPerGame").value(0.1))
                .andExpect(jsonPath("$.last10.inaccuraciesPerGame").value(0.9));
    }

    private void seedGames() {
        for (int n = 1; n <= 12; n++) {
            long gameId = insertGame(n);
            jdbcTemplate.update("UPDATE games SET analysis_config_id = ?, analysis_status = 'analyzed' WHERE id = ?",
                    configId, gameId);

            if (n == 12) {
                insertMoveAnalysis(gameId, 1, CURRENT_CLASSIFIER_VERSION, 12.0, "mistake");
            } else {
                insertMoveAnalysis(gameId, 1, CURRENT_CLASSIFIER_VERSION, 2.0, "good");
            }
            if (n == 1) {
                insertMoveAnalysis(gameId, 3, CURRENT_CLASSIFIER_VERSION, 30.0, "blunder");
            } else if (n == 2) {
                insertMoveAnalysis(gameId, 3, CURRENT_CLASSIFIER_VERSION, 40.0, "blunder");
            } else {
                insertMoveAnalysis(gameId, 3, CURRENT_CLASSIFIER_VERSION, 6.0, "inaccuracy");
            }
            insertMoveAnalysis(gameId, 2, CURRENT_CLASSIFIER_VERSION, 50.0, "blunder");
            insertMoveAnalysis(gameId, 4, CURRENT_CLASSIFIER_VERSION, 50.0, "blunder");
        }

        // The engine's best move in the position before game 2's blunder.
        jdbcTemplate.update("""
                INSERT INTO position_evals (game_id, ply, config_id, cp, depth_reached, best_uci, pv_san)
                VALUES (?, 2, ?, 20, 18, 'g1f3', 'Nf3 Nc6 Bb5')
                """, gameId(2), configId);

        insertGame(13);

        long oldVersionGame = insertGame(14);
        jdbcTemplate.update("UPDATE games SET analysis_config_id = ?, analysis_status = 'analyzed' WHERE id = ?",
                configId, oldVersionGame);
        insertMoveAnalysis(oldVersionGame, 1, CURRENT_CLASSIFIER_VERSION - 1, 60.0, "blunder");
    }

    // Game n is played on day n, as White, with rating 400 + n, against "opponent" + n.
    private long insertGame(int n) {
        String result = n % 3 == 0 ? "win" : (n == 1 ? "draw" : "loss");
        long gameId = jdbcTemplate.queryForObject("""
                INSERT INTO games (user_id, source, source_game_id, pgn, player_color, white_username,
                                   black_username, white_rating, black_rating, player_result,
                                   played_at, ply_count, initial_fen)
                VALUES (?, 'chesscom', ?, '', 'white', 'DeepmoveTester', ?, ?, 999, ?, ?, 4, 'start')
                RETURNING id
                """, Long.class,
                userId, "summary-" + n, "opponent" + n, 400 + n, result,
                Timestamp.from(DAY_ONE.plus(n - 1, ChronoUnit.DAYS)));

        String[] sans = { "e4", "e5", "Qh5", "Nc6" };
        for (int ply = 1; ply <= 4; ply++) {
            String color = ply % 2 == 1 ? "white" : "black";
            jdbcTemplate.update("""
                    INSERT INTO moves (game_id, ply, color, san, uci, fen_before, fen_after)
                    VALUES (?, ?, ?, ?, 'a1a2', 'before', 'after')
                    """, gameId, ply, color, sans[ply - 1]);
        }
        return gameId;
    }

    private void insertMoveAnalysis(long gameId, int ply, int classifierVersion, double winLoss, String label) {
        jdbcTemplate.update("""
                INSERT INTO move_analyses (game_id, ply, config_id, classifier_version,
                                           win_before, win_after, win_loss, label)
                VALUES (?, ?, ?, ?, 60, ?, ?, ?)
                """, gameId, ply, configId, classifierVersion, 60 - winLoss, winLoss, label);
    }

    private long gameId(int n) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM games WHERE source_game_id = ?", Long.class, "summary-" + n);
    }
}
