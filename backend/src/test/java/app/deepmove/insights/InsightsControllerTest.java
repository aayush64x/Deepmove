package app.deepmove.insights;

import java.sql.Timestamp;
import java.time.Instant;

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

// GET /api/insights on a small dataset written straight into the tables.
//
// Game  color  result  reason      opening          played (player's zone, America/Chicago)  analyzed
//  1    white  win     checkmated  Caro Kann        Tue 09:00 morning          yes, with a blunder
//  2    white  loss    resigned    Caro Kann        Tue 14:00 afternoon        yes
//  3    black  loss    timeout     London           Tue 19:00 evening          yes
//  4    black  draw    stalemate   London           Wed 03:00 night            no
//  5    white  win     resigned    Rare Gambit      Tue 20:00 evening          yes
//  6    black  loss    resigned    (none)           Wed 10:00 morning          no
//  7    white  loss    resigned    Caro Kann        Thu 16:00 afternoon        old classifier version only
//  8    black  win     (none)      Another Rare     Fri 06:00 morning          no
//
// Every analyzed game has three player moves:
//   opening    (move 1):            2.0 "good"
//   middlegame (move 16, full board): 12.0 "mistake"
//   endgame    (move 31, rooks only): game 1: 30.0 "blunder", the others 4.0 "inaccuracy"
// and an opponent move after each one, a 50-point blunder that must never count.
@SpringBootTest
@AutoConfigureMockMvc
class InsightsControllerTest {

    private static final int CURRENT_CLASSIFIER_VERSION = 1;   // deepmove.classifier.version in application.yml
    private static final String FULL_BOARD = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
    private static final String ROOKS_ONLY = "r3k3/8/8/8/8/8/8/R3K3 w - - 0 1";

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
        jdbcTemplate.update("INSERT INTO users (chesscom_username, time_zone) VALUES ('DeepmoveTester', 'America/Chicago')");
        userId = jdbcTemplate.queryForObject("SELECT id FROM users", Long.class);
        configId = configRepository.findOrCreate("Insights test engine",
                new EngineSettings("stockfish", 18, 10000, 1, 128, 2));
    }

    @Test
    void emptyDatabaseGivesFixedRowsWithZerosAndNulls() throws Exception {
        mockMvc.perform(get("/api/insights"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gamesTotal").value(0))
                .andExpect(jsonPath("$.gamesAnalyzed").value(0))
                .andExpect(jsonPath("$.timeZone").value("America/Chicago"))
                .andExpect(jsonPath("$.byColor", hasSize(2)))
                .andExpect(jsonPath("$.byColor[0].color").value("white"))
                .andExpect(jsonPath("$.byColor[0].games").value(0))
                .andExpect(jsonPath("$.byColor[0].winRate").value(nullValue()))
                .andExpect(jsonPath("$.byColor[0].blundersPerGame").value(nullValue()))
                .andExpect(jsonPath("$.byOpening", hasSize(0)))
                .andExpect(jsonPath("$.byPhase", hasSize(3)))
                .andExpect(jsonPath("$.byPhase[0].moves").value(0))
                .andExpect(jsonPath("$.byPhase[0].averageWinLossPerMove").value(nullValue()))
                .andExpect(jsonPath("$.byTimeOfDay", hasSize(4)))
                .andExpect(jsonPath("$.byResultReason.wins", hasSize(0)))
                .andExpect(jsonPath("$.byResultReason.losses", hasSize(0)))
                .andExpect(jsonPath("$.byResultReason.draws", hasSize(0)));
    }

    @Test
    void insightsOfTheSeededGames() throws Exception {
        seedGames();

        mockMvc.perform(get("/api/insights"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gamesTotal").value(8))
                .andExpect(jsonPath("$.gamesAnalyzed").value(4))

                // White: games 1, 2, 5, 7. Game 7 counts for results but not for mistakes.
                .andExpect(jsonPath("$.byColor[0].color").value("white"))
                .andExpect(jsonPath("$.byColor[0].games").value(4))
                .andExpect(jsonPath("$.byColor[0].wins").value(2))
                .andExpect(jsonPath("$.byColor[0].losses").value(2))
                .andExpect(jsonPath("$.byColor[0].draws").value(0))
                .andExpect(jsonPath("$.byColor[0].winRate").value(50.0))
                .andExpect(jsonPath("$.byColor[0].analyzedGames").value(3))
                .andExpect(jsonPath("$.byColor[0].blundersPerGame").value(0.3))     // 1 / 3
                // Black: games 3, 4, 6, 8.
                .andExpect(jsonPath("$.byColor[1].color").value("black"))
                .andExpect(jsonPath("$.byColor[1].games").value(4))
                .andExpect(jsonPath("$.byColor[1].wins").value(1))
                .andExpect(jsonPath("$.byColor[1].losses").value(2))
                .andExpect(jsonPath("$.byColor[1].draws").value(1))
                .andExpect(jsonPath("$.byColor[1].winRate").value(25.0))
                .andExpect(jsonPath("$.byColor[1].analyzedGames").value(1))
                .andExpect(jsonPath("$.byColor[1].blundersPerGame").value(0.0))

                // Most played first; "Other" (rare and unnamed openings) last even with more games.
                .andExpect(jsonPath("$.byOpening", hasSize(3)))
                .andExpect(jsonPath("$.byOpening[0].opening").value("Caro Kann"))
                .andExpect(jsonPath("$.byOpening[0].games").value(3))
                .andExpect(jsonPath("$.byOpening[0].wins").value(1))
                .andExpect(jsonPath("$.byOpening[0].losses").value(2))
                .andExpect(jsonPath("$.byOpening[0].winRate").value(33.3))
                .andExpect(jsonPath("$.byOpening[0].analyzedGames").value(2))
                .andExpect(jsonPath("$.byOpening[0].averageWinLossPerMove").value(10.3))  // (44 + 18) / 6
                .andExpect(jsonPath("$.byOpening[1].opening").value("London"))
                .andExpect(jsonPath("$.byOpening[1].games").value(2))
                .andExpect(jsonPath("$.byOpening[1].draws").value(1))
                .andExpect(jsonPath("$.byOpening[1].winRate").value(0.0))
                .andExpect(jsonPath("$.byOpening[1].averageWinLossPerMove").value(6.0))   // 18 / 3
                .andExpect(jsonPath("$.byOpening[2].opening").value("Other"))
                .andExpect(jsonPath("$.byOpening[2].games").value(3))                     // games 5, 6, 8
                .andExpect(jsonPath("$.byOpening[2].wins").value(2))
                .andExpect(jsonPath("$.byOpening[2].winRate").value(66.7))
                .andExpect(jsonPath("$.byOpening[2].analyzedGames").value(1))

                // Only the four analyzed games' player moves; opponent and old-version moves left out.
                .andExpect(jsonPath("$.byPhase[0].phase").value("opening"))
                .andExpect(jsonPath("$.byPhase[0].moves").value(4))
                .andExpect(jsonPath("$.byPhase[0].averageWinLossPerMove").value(2.0))
                .andExpect(jsonPath("$.byPhase[0].blunders").value(0))
                .andExpect(jsonPath("$.byPhase[0].mistakes").value(0))
                .andExpect(jsonPath("$.byPhase[1].phase").value("middlegame"))
                .andExpect(jsonPath("$.byPhase[1].moves").value(4))
                .andExpect(jsonPath("$.byPhase[1].averageWinLossPerMove").value(12.0))
                .andExpect(jsonPath("$.byPhase[1].mistakes").value(4))
                .andExpect(jsonPath("$.byPhase[2].phase").value("endgame"))
                .andExpect(jsonPath("$.byPhase[2].moves").value(4))
                .andExpect(jsonPath("$.byPhase[2].averageWinLossPerMove").value(10.5))   // (30 + 3 * 4) / 4
                .andExpect(jsonPath("$.byPhase[2].blunders").value(1))
                .andExpect(jsonPath("$.byPhase[2].mistakes").value(0))

                // Morning: games 1, 6, 8 (game 8 ends at 6:00 sharp).
                .andExpect(jsonPath("$.byTimeOfDay[0].period").value("morning"))
                .andExpect(jsonPath("$.byTimeOfDay[0].games").value(3))
                .andExpect(jsonPath("$.byTimeOfDay[0].wins").value(2))
                .andExpect(jsonPath("$.byTimeOfDay[0].winRate").value(66.7))
                .andExpect(jsonPath("$.byTimeOfDay[0].analyzedGames").value(1))
                .andExpect(jsonPath("$.byTimeOfDay[0].blundersPerGame").value(1.0))
                .andExpect(jsonPath("$.byTimeOfDay[1].period").value("afternoon"))
                .andExpect(jsonPath("$.byTimeOfDay[1].games").value(2))
                .andExpect(jsonPath("$.byTimeOfDay[1].winRate").value(0.0))
                .andExpect(jsonPath("$.byTimeOfDay[2].period").value("evening"))
                .andExpect(jsonPath("$.byTimeOfDay[2].games").value(2))
                .andExpect(jsonPath("$.byTimeOfDay[2].winRate").value(50.0))
                .andExpect(jsonPath("$.byTimeOfDay[2].analyzedGames").value(2))
                .andExpect(jsonPath("$.byTimeOfDay[3].period").value("night"))
                .andExpect(jsonPath("$.byTimeOfDay[3].games").value(1))
                .andExpect(jsonPath("$.byTimeOfDay[3].draws").value(1))
                .andExpect(jsonPath("$.byTimeOfDay[3].analyzedGames").value(0))
                .andExpect(jsonPath("$.byTimeOfDay[3].blundersPerGame").value(nullValue()))

                // Most games first, then by reason; a missing reason is "unknown".
                .andExpect(jsonPath("$.byResultReason.wins", hasSize(3)))
                .andExpect(jsonPath("$.byResultReason.wins[0].reason").value("checkmated"))
                .andExpect(jsonPath("$.byResultReason.wins[1].reason").value("resigned"))
                .andExpect(jsonPath("$.byResultReason.wins[2].reason").value("unknown"))
                .andExpect(jsonPath("$.byResultReason.losses", hasSize(2)))
                .andExpect(jsonPath("$.byResultReason.losses[0].reason").value("resigned"))
                .andExpect(jsonPath("$.byResultReason.losses[0].games").value(3))
                .andExpect(jsonPath("$.byResultReason.losses[1].reason").value("timeout"))
                .andExpect(jsonPath("$.byResultReason.losses[1].games").value(1))
                .andExpect(jsonPath("$.byResultReason.draws[0].reason").value("stalemate"));
    }

    private void seedGames() {
        long game1 = insertGame(1, "white", "win", "checkmated", "Caro Kann", "2026-11-10T15:00:00Z");
        long game2 = insertGame(2, "white", "loss", "resigned", "Caro Kann", "2026-11-10T20:00:00Z");
        long game3 = insertGame(3, "black", "loss", "timeout", "London", "2026-11-11T01:00:00Z");
        insertGame(4, "black", "draw", "stalemate", "London", "2026-11-11T09:00:00Z");
        long game5 = insertGame(5, "white", "win", "resigned", "Rare Gambit", "2026-11-11T02:00:00Z");
        insertGame(6, "black", "loss", "resigned", null, "2026-11-11T16:00:00Z");
        long game7 = insertGame(7, "white", "loss", "resigned", "Caro Kann", "2026-11-12T22:00:00Z");
        insertGame(8, "black", "win", null, "Another Rare", "2026-11-13T12:00:00Z");

        analyze(game1, "white", 30.0, "blunder");
        analyze(game2, "white", 4.0, "inaccuracy");
        analyze(game3, "black", 4.0, "inaccuracy");
        analyze(game5, "white", 4.0, "inaccuracy");

        // Game 7 only has labels of an older classifier version.
        markAnalyzed(game7);
        insertMove(game7, 31, "white", FULL_BOARD);
        insertMoveAnalysis(game7, 31, CURRENT_CLASSIFIER_VERSION - 1, 60.0, "blunder");
    }

    private void analyze(long gameId, String playerColor, double endgameWinLoss, String endgameLabel) {
        markAnalyzed(gameId);
        int offset = playerColor.equals("white") ? 0 : 1;   // the player's plies are odd as White, even as Black
        String opponentColor = playerColor.equals("white") ? "black" : "white";
        playerAndOpponentMove(gameId, 1 + offset, playerColor, opponentColor, FULL_BOARD, 2.0, "good");
        playerAndOpponentMove(gameId, 31 + offset, playerColor, opponentColor, FULL_BOARD, 12.0, "mistake");
        playerAndOpponentMove(gameId, 61 + offset, playerColor, opponentColor, ROOKS_ONLY, endgameWinLoss, endgameLabel);
    }

    private void playerAndOpponentMove(long gameId, int ply, String playerColor, String opponentColor,
                                       String fenBefore, double winLoss, String label) {
        insertMove(gameId, ply, playerColor, fenBefore);
        insertMoveAnalysis(gameId, ply, CURRENT_CLASSIFIER_VERSION, winLoss, label);
        insertMove(gameId, ply + 1, opponentColor, fenBefore);
        insertMoveAnalysis(gameId, ply + 1, CURRENT_CLASSIFIER_VERSION, 50.0, "blunder");
    }

    private void markAnalyzed(long gameId) {
        jdbcTemplate.update("UPDATE games SET analysis_config_id = ?, analysis_status = 'analyzed' WHERE id = ?",
                configId, gameId);
    }

    private long insertGame(int n, String color, String result, String reason, String opening, String playedAt) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO games (user_id, source, source_game_id, pgn, player_color, white_username,
                                   black_username, player_result, result_reason, opening_family,
                                   played_at, ply_count, initial_fen)
                VALUES (?, 'chesscom', ?, '', ?, 'white', 'black', ?, ?, ?, ?, 70, 'start')
                RETURNING id
                """, Long.class,
                userId, "insights-" + n, color, result, reason, opening, Timestamp.from(Instant.parse(playedAt)));
    }

    private void insertMove(long gameId, int ply, String color, String fenBefore) {
        jdbcTemplate.update("""
                INSERT INTO moves (game_id, ply, color, san, uci, fen_before, fen_after)
                VALUES (?, ?, ?, 'e4', 'e2e4', ?, 'after')
                """, gameId, ply, color, fenBefore);
    }

    private void insertMoveAnalysis(long gameId, int ply, int classifierVersion, double winLoss, String label) {
        jdbcTemplate.update("""
                INSERT INTO move_analyses (game_id, ply, config_id, classifier_version,
                                           win_before, win_after, win_loss, label)
                VALUES (?, ?, ?, ?, 60, ?, ?, ?)
                """, gameId, ply, configId, classifierVersion, 60 - winLoss, winLoss, label);
    }
}
