package app.deepmove.openings;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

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

// GET /api/openings/tree and the games list filters on a small dataset written straight into the tables.
//
// Game  color  result  moves              family         analysis
//  A    white  win     e4 e5 Nf3 Nc6      Kings Pawn     yes: e4 and Nf3 were the engine's best
//  B    white  loss    e4 e5 Bc4          Kings Pawn     yes: e4 best, Bc4 not (engine wanted Nf3)
//  C    white  draw    e4 e5 Nf3          Kings Pawn     no
//  D    white  win     e4 c5              Sicilian       old classifier version only, so not analyzed
//  E    white  loss    d4                 Queens Pawn    no
//  F    black  win     e4 e5              Kings Pawn     no
//
// Player's win % lost in analyzed games: A e4 2.0, Nf3 4.0; B e4 2.0, Bc4 10.0.
// Every opponent move in them loses 30.0, which must never count.
@SpringBootTest
@AutoConfigureMockMvc
class OpeningsControllerTest {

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
    private int gameCount;

    @BeforeEach
    void seedGames() {
        jdbcTemplate.update("DELETE FROM games");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('DeepmoveTester')");
        userId = jdbcTemplate.queryForObject("SELECT id FROM users", Long.class);
        configId = configRepository.findOrCreate("Openings test engine",
                new EngineSettings("stockfish", 18, 10000, 1, 128, 2));

        long gameA = insertGame("white", "win", "Kings Pawn Opening", "e4 e5 Nf3 Nc6", "e2e4 e7e5 g1f3 b8c6");
        long gameB = insertGame("white", "loss", "Kings Pawn Opening", "e4 e5 Bc4", "e2e4 e7e5 f1c4");
        insertGame("white", "draw", "Kings Pawn Opening", "e4 e5 Nf3", "e2e4 e7e5 g1f3");
        long gameD = insertGame("white", "win", "Sicilian Defense", "e4 c5", "e2e4 c7c5");
        insertGame("white", "loss", "Queens Pawn Opening", "d4", "d2d4");
        insertGame("black", "win", "Kings Pawn Opening", "e4 e5", "e2e4 e7e5");

        analyze(gameA, CURRENT_CLASSIFIER_VERSION, List.of("e2e4", "e7e5", "g1f3", "b8c6"), 2.0, 30.0, 4.0, 30.0);
        analyze(gameB, CURRENT_CLASSIFIER_VERSION, List.of("e2e4", "e7e5", "g1f3"), 2.0, 30.0, 10.0);
        analyze(gameD, CURRENT_CLASSIFIER_VERSION - 1, List.of("e2e4", "e7e5"), 2.0, 30.0);
    }

    @Test
    void startPositionAsWhite() throws Exception {
        mockMvc.perform(get("/api/openings/tree").param("color", "white"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.color").value("white"))
                .andExpect(jsonPath("$.moves", hasSize(0)))
                .andExpect(jsonPath("$.fen").value(OpeningTreeService.START_FEN))
                .andExpect(jsonPath("$.games").value(5))
                .andExpect(jsonPath("$.playerToMove").value(true))
                .andExpect(jsonPath("$.nextMoves", hasSize(2)))
                .andExpect(jsonPath("$.nextMoves[0].san").value("e4"))
                .andExpect(jsonPath("$.nextMoves[0].games").value(4))
                .andExpect(jsonPath("$.nextMoves[0].wins").value(2))
                .andExpect(jsonPath("$.nextMoves[0].losses").value(1))
                .andExpect(jsonPath("$.nextMoves[0].draws").value(1))
                .andExpect(jsonPath("$.nextMoves[0].winRate").value(50.0))
                .andExpect(jsonPath("$.nextMoves[0].analyzedGames").value(2))
                .andExpect(jsonPath("$.nextMoves[0].averageWinLossPerMove").value(4.5))   // (2 + 4 + 2 + 10) / 4
                .andExpect(jsonPath("$.nextMoves[0].bestMoveRate").value(100.0))
                .andExpect(jsonPath("$.nextMoves[1].san").value("d4"))
                .andExpect(jsonPath("$.nextMoves[1].games").value(1))
                .andExpect(jsonPath("$.nextMoves[1].winRate").value(0.0))
                .andExpect(jsonPath("$.nextMoves[1].analyzedGames").value(0))
                .andExpect(jsonPath("$.nextMoves[1].averageWinLossPerMove").value(nullValue()))
                .andExpect(jsonPath("$.nextMoves[1].bestMoveRate").value(nullValue()));
    }

    @Test
    void opponentsMoveHasNoBestMoveRate() throws Exception {
        mockMvc.perform(get("/api/openings/tree").param("color", "white").param("moves", "e4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fen").value("fen after e4"))
                .andExpect(jsonPath("$.games").value(4))
                .andExpect(jsonPath("$.playerToMove").value(false))
                .andExpect(jsonPath("$.nextMoves[0].san").value("e5"))
                .andExpect(jsonPath("$.nextMoves[0].games").value(3))
                .andExpect(jsonPath("$.nextMoves[0].bestMoveRate").value(nullValue()))
                .andExpect(jsonPath("$.nextMoves[1].san").value("c5"))
                .andExpect(jsonPath("$.nextMoves[1].analyzedGames").value(0));
    }

    @Test
    void deeperInTheTree() throws Exception {
        mockMvc.perform(get("/api/openings/tree").param("color", "white").param("moves", "e4,e5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moves[1]").value("e5"))
                .andExpect(jsonPath("$.fen").value("fen after e4 e5"))
                .andExpect(jsonPath("$.games").value(3))
                .andExpect(jsonPath("$.playerToMove").value(true))
                .andExpect(jsonPath("$.nextMoves", hasSize(2)))
                .andExpect(jsonPath("$.nextMoves[0].san").value("Nf3"))
                .andExpect(jsonPath("$.nextMoves[0].games").value(2))
                .andExpect(jsonPath("$.nextMoves[0].wins").value(1))
                .andExpect(jsonPath("$.nextMoves[0].draws").value(1))
                .andExpect(jsonPath("$.nextMoves[0].analyzedGames").value(1))
                .andExpect(jsonPath("$.nextMoves[0].averageWinLossPerMove").value(3.0))  // (2 + 4) / 2
                .andExpect(jsonPath("$.nextMoves[0].bestMoveRate").value(100.0))
                .andExpect(jsonPath("$.nextMoves[1].san").value("Bc4"))
                .andExpect(jsonPath("$.nextMoves[1].losses").value(1))
                .andExpect(jsonPath("$.nextMoves[1].averageWinLossPerMove").value(6.0))  // (2 + 10) / 2
                .andExpect(jsonPath("$.nextMoves[1].bestMoveRate").value(0.0));
    }

    @Test
    void blackTreeOnlyHasBlackGames() throws Exception {
        mockMvc.perform(get("/api/openings/tree").param("color", "black"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.games").value(1))
                .andExpect(jsonPath("$.playerToMove").value(false))
                .andExpect(jsonPath("$.nextMoves", hasSize(1)))
                .andExpect(jsonPath("$.nextMoves[0].san").value("e4"))
                .andExpect(jsonPath("$.nextMoves[0].bestMoveRate").value(nullValue()));
    }

    @Test
    void positionNoGameReachedOrWhereEveryGameEnded() throws Exception {
        mockMvc.perform(get("/api/openings/tree").param("color", "white").param("moves", "h4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.games").value(0))
                .andExpect(jsonPath("$.fen").value(nullValue()))
                .andExpect(jsonPath("$.nextMoves", hasSize(0)));

        mockMvc.perform(get("/api/openings/tree").param("color", "white").param("moves", "e4,e5,Bc4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.games").value(1))
                .andExpect(jsonPath("$.nextMoves", hasSize(0)));
    }

    @Test
    void badColorOrTooManyMoves() throws Exception {
        mockMvc.perform(get("/api/openings/tree"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_color"));
        mockMvc.perform(get("/api/openings/tree").param("color", "green"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_color"));
        mockMvc.perform(get("/api/openings/tree").param("color", "white")
                        .param("moves", String.join(",", java.util.Collections.nCopies(21, "Nf3"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_moves"));
    }

    @Test
    void gamesListFilters() throws Exception {
        mockMvc.perform(get("/api/games").param("color", "white").param("moves", "e4,e5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalGames").value(3))
                .andExpect(jsonPath("$.games", hasSize(3)));
        mockMvc.perform(get("/api/games").param("color", "white").param("moves", "e4,e5,Nf3"))
                .andExpect(jsonPath("$.totalGames").value(2));
        // Without a color, the black game F also starts with e4 e5.
        mockMvc.perform(get("/api/games").param("moves", "e4,e5"))
                .andExpect(jsonPath("$.totalGames").value(4));
        mockMvc.perform(get("/api/games").param("openingFamily", "Kings Pawn Opening"))
                .andExpect(jsonPath("$.totalGames").value(4))
                .andExpect(jsonPath("$.games[0].openingFamily").value("Kings Pawn Opening"));
        mockMvc.perform(get("/api/games").param("color", "black").param("openingFamily", "Sicilian Defense"))
                .andExpect(jsonPath("$.totalGames").value(0))
                .andExpect(jsonPath("$.games", hasSize(0)));
        mockMvc.perform(get("/api/games").param("color", "").param("moves", ""))
                .andExpect(jsonPath("$.totalGames").value(6));
    }

    // `sans` and `ucis` are space separated. fen_after is a readable stand-in: "fen after e4 e5".
    private long insertGame(String color, String result, String family, String sans, String ucis) {
        gameCount++;
        String[] sanList = sans.split(" ");
        String[] uciList = ucis.split(" ");
        long gameId = jdbcTemplate.queryForObject("""
                INSERT INTO games (user_id, source, source_game_id, pgn, player_color, white_username,
                                   black_username, player_result, opening_name, opening_family,
                                   played_at, ply_count, initial_fen)
                VALUES (?, 'chesscom', ?, '', ?, 'white', 'black', ?, ?, ?, ?, ?, 'start')
                RETURNING id
                """, Long.class,
                userId, "openings-" + gameCount, color, result, family, family,
                Timestamp.from(Instant.parse("2026-11-10T15:00:00Z").plusSeconds(gameCount)), sanList.length);

        StringBuilder line = new StringBuilder("fen after");
        for (int i = 0; i < sanList.length; i++) {
            line.append(' ').append(sanList[i]);
            jdbcTemplate.update("""
                    INSERT INTO moves (game_id, ply, color, san, uci, fen_before, fen_after)
                    VALUES (?, ?, ?, ?, ?, 'before', ?)
                    """, gameId, i + 1, i % 2 == 0 ? "white" : "black", sanList[i], uciList[i], line.toString());
        }
        return gameId;
    }

    // `bestUcis[k]` is the engine's best move in position k (before ply k + 1); `winLosses[k]` is ply k + 1's.
    private void analyze(long gameId, int classifierVersion, List<String> bestUcis, double... winLosses) {
        jdbcTemplate.update("UPDATE games SET analysis_config_id = ?, analysis_status = 'analyzed' WHERE id = ?",
                configId, gameId);
        for (int position = 0; position < bestUcis.size(); position++) {
            jdbcTemplate.update("""
                    INSERT INTO position_evals (game_id, ply, config_id, cp, depth_reached, best_uci)
                    VALUES (?, ?, ?, 0, 18, ?)
                    """, gameId, position, configId, bestUcis.get(position));
        }
        for (int i = 0; i < winLosses.length; i++) {
            jdbcTemplate.update("""
                    INSERT INTO move_analyses (game_id, ply, config_id, classifier_version,
                                               win_before, win_after, win_loss, label)
                    VALUES (?, ?, ?, ?, 60, ?, ?, 'good')
                    """, gameId, i + 1, configId, classifierVersion, 60 - winLosses[i], winLosses[i]);
        }
    }
}
