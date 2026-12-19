package app.deepmove.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import app.deepmove.importer.ChessComClient;
import app.deepmove.importer.ChessComFixtures;
import app.deepmove.importer.GameImporter;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Fills the database with the two standard fixture games, then reads them through the API.
@SpringBootTest
@AutoConfigureMockMvc
class GameControllerTest {

    private static final String WHITE_WIN_UUID = "5f1c0a2e-d93b-11f1-9c11-6cfe544c0428";
    private static final String BLACK_WIN_UUID = "b2e85c16-db96-11f1-b044-6cfe544c0428";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private GameImporter gameImporter;

    @MockitoBean
    private ChessComClient chessComClient;

    @BeforeEach
    void importFixtureGames() {
        jdbcTemplate.update("DELETE FROM moves");
        jdbcTemplate.update("DELETE FROM games");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('DeepmoveTester')");
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM users", Long.class);

        gameImporter.importGame(userId, "DeepmoveTester", ChessComFixtures.gameWithUuid(WHITE_WIN_UUID));
        gameImporter.importGame(userId, "DeepmoveTester", ChessComFixtures.gameWithUuid(BLACK_WIN_UUID));
    }

    @Test
    void listShowsGamesNewestFirst() throws Exception {
        mockMvc.perform(get("/api/games"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(50))
                .andExpect(jsonPath("$.totalGames").value(2))
                .andExpect(jsonPath("$.games", hasSize(2)))
                // Newest: the win as black, played 2026-12-17.
                .andExpect(jsonPath("$.games[0].id").isNumber())
                .andExpect(jsonPath("$.games[0].playedAt").value("2026-12-17T18:42:10Z"))
                .andExpect(jsonPath("$.games[0].url").value("https://www.chess.com/game/live/130000000004"))
                .andExpect(jsonPath("$.games[0].playerColor").value("black"))
                .andExpect(jsonPath("$.games[0].playerUsername").value("DeepmoveTester"))
                .andExpect(jsonPath("$.games[0].playerRating").value(815))
                .andExpect(jsonPath("$.games[0].opponentUsername").value("pawnstormer"))
                .andExpect(jsonPath("$.games[0].opponentRating").value(821))
                .andExpect(jsonPath("$.games[0].result").value("win"))
                .andExpect(jsonPath("$.games[0].resultReason").value("resigned"))
                .andExpect(jsonPath("$.games[0].timeControl").value("600"))
                .andExpect(jsonPath("$.games[0].eco").value("D08"))
                .andExpect(jsonPath("$.games[0].openingName")
                        .value("Queens Gambit Declined Albin Countergambit Lasker Trap"))
                .andExpect(jsonPath("$.games[0].plyCount").value(24))
                .andExpect(jsonPath("$.games[0].analysisStatus").value("not_analyzed"))
                .andExpect(jsonPath("$.games[1].playerColor").value("white"))
                .andExpect(jsonPath("$.games[1].resultReason").value("checkmated"));
    }

    // Only the current player's games are listed: the player picked last on the setup page.
    @Test
    void listShowsOnlyTheCurrentPlayersGames() throws Exception {
        jdbcTemplate.update("""
                INSERT INTO users (chesscom_username, selected_at) VALUES ('OtherPlayer', now() + interval '1 minute')
                """);
        mockMvc.perform(get("/api/games"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalGames").value(0))
                .andExpect(jsonPath("$.games", hasSize(0)));

        jdbcTemplate.update("""
                UPDATE users SET selected_at = now() + interval '2 minutes' WHERE chesscom_username = 'DeepmoveTester'
                """);
        mockMvc.perform(get("/api/games"))
                .andExpect(jsonPath("$.totalGames").value(2));
    }

    @Test
    void listIsPaged() throws Exception {
        mockMvc.perform(get("/api/games").param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalGames").value(2))
                .andExpect(jsonPath("$.games", hasSize(1)))
                .andExpect(jsonPath("$.games[0].playerColor").value("white"));
    }

    @Test
    void detailHasMovesForReplay() throws Exception {
        Long gameId = jdbcTemplate.queryForObject(
                "SELECT id FROM games WHERE source_game_id = ?", Long.class, WHITE_WIN_UUID);

        mockMvc.perform(get("/api/games/" + gameId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(gameId))
                .andExpect(jsonPath("$.playerColor").value("white"))
                .andExpect(jsonPath("$.openingName").value("Philidor Defense 3.Bc4"))
                .andExpect(jsonPath("$.openingFamily").value("Philidor Defense"))
                .andExpect(jsonPath("$.initialFen")
                        .value("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"))
                .andExpect(jsonPath("$.plies", hasSize(13)))
                .andExpect(jsonPath("$.plies[0].ply").value(1))
                .andExpect(jsonPath("$.plies[0].color").value("white"))
                .andExpect(jsonPath("$.plies[0].san").value("e4"))
                .andExpect(jsonPath("$.plies[0].uci").value("e2e4"))
                .andExpect(jsonPath("$.plies[0].fenAfter")
                        .value("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"))
                .andExpect(jsonPath("$.plies[0].clockMs").value(598200))
                .andExpect(jsonPath("$.plies[12].san").value("Nd5#"));
    }

    @Test
    void unknownGameReturnsNotFound() throws Exception {
        mockMvc.perform(get("/api/games/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("game_not_found"))
                .andExpect(jsonPath("$.message").value("Game 999999 does not exist."));
    }
}
