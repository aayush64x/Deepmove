package app.deepmove.analysis;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import app.deepmove.importer.ChessComClient;
import app.deepmove.importer.ChessComFixtures;
import app.deepmove.importer.GameImporter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Analyses one real 13-ply game with the real Stockfish and the real background worker, at depth 8
// so it takes a few seconds. Skipped when no Stockfish binary is found on this machine.
//
// @DirtiesContext closes this Spring context afterwards, so its worker cannot pick up jobs that
// other test classes put in the queue.
@SpringBootTest(properties = {
        "deepmove.analysis.worker-enabled=true",
        "deepmove.engine.depth=8",
        "deepmove.engine.pool-size=1"
})
@AutoConfigureMockMvc
@DirtiesContext
class StockfishIntegrationTest {

    private static final String WHITE_WIN_UUID = "5f1c0a2e-d93b-11f1-9c11-6cfe544c0428";
    private static final long TIMEOUT_MS = 120_000;

    private static final String STOCKFISH = findStockfish();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private GameImporter gameImporter;

    @MockitoBean
    private ChessComClient chessComClient;

    @DynamicPropertySource
    static void useStockfish(DynamicPropertyRegistry registry) {
        registry.add("deepmove.engine.path", () -> STOCKFISH == null ? "stockfish-not-found" : STOCKFISH);
    }

    @BeforeAll
    static void requireStockfish() {
        assumeTrue(STOCKFISH != null, "Stockfish is not installed; skipping the engine integration test");
    }

    @BeforeEach
    void importGame() {
        jdbcTemplate.update("DELETE FROM games");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('DeepmoveTester')");
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM users", Long.class);
        gameImporter.importGame(userId, "DeepmoveTester", ChessComFixtures.gameWithUuid(WHITE_WIN_UUID));
    }

    @Test
    void analysesAGameEndToEnd() throws Exception {
        long gameId = jdbcTemplate.queryForObject(
                "SELECT id FROM games WHERE source_game_id = ?", Long.class, WHITE_WIN_UUID);

        mockMvc.perform(get("/api/analysis/status"))
                .andExpect(jsonPath("$.engineAvailable").value(true))
                .andExpect(jsonPath("$.engineName", startsWith("Stockfish")));

        long startedAt = System.currentTimeMillis();
        mockMvc.perform(post("/api/games/" + gameId + "/analysis"))
                .andExpect(status().isAccepted());
        waitUntilAnalyzed(gameId);
        long elapsedMs = System.currentTimeMillis() - startedAt;
        System.out.println("Analysed 14 positions at depth 8 in " + elapsedMs + " ms");

        Integer evalCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM position_evals WHERE game_id = ?", Integer.class, gameId);
        assertThat(evalCount).isEqualTo(14);

        mockMvc.perform(get("/api/games/" + gameId))
                .andExpect(jsonPath("$.analysisStatus").value("analyzed"))
                .andExpect(jsonPath("$.initialEval.cp").isNumber())
                .andExpect(jsonPath("$.plies[0].analysis.label").value(notNullValue()))
                .andExpect(jsonPath("$.plies[0].analysis.bestSan").value(notNullValue()))
                .andExpect(jsonPath("$.plies[0].analysis.bestLine[0]").value(notNullValue()))
                // The last move, Nd5#, is checkmate: no engine call, mate 0, and a perfect move.
                .andExpect(jsonPath("$.plies[12].analysis.evalAfter.mate").value(0))
                .andExpect(jsonPath("$.plies[12].analysis.evalAfter.cp").value(nullValue()))
                .andExpect(jsonPath("$.plies[12].analysis.winAfter").value(100.0))
                .andExpect(jsonPath("$.plies[12].analysis.label").value("best"));

        mockMvc.perform(get("/api/games"))
                .andExpect(jsonPath("$.games[0].playerMistakes").value(notNullValue()));

        // Same settings again: nothing to do.
        mockMvc.perform(post("/api/games/" + gameId + "/analysis"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.analysisStatus").value("analyzed"));
    }

    private void waitUntilAnalyzed(long gameId) throws InterruptedException {
        long deadline = System.currentTimeMillis() + TIMEOUT_MS;
        while (System.currentTimeMillis() < deadline) {
            String analysisStatus = jdbcTemplate.queryForObject(
                    "SELECT analysis_status FROM games WHERE id = ?", String.class, gameId);
            if (analysisStatus.equals("analyzed")) {
                return;
            }
            if (analysisStatus.equals("failed")) {
                throw new AssertionError("Analysis failed");
            }
            Thread.sleep(200);
        }
        throw new AssertionError("Analysis did not finish in " + TIMEOUT_MS + " ms");
    }

    // Looks for a `stockfish` executable on PATH and in the usual install folders
    // (Debian/Ubuntu put it in /usr/games, Homebrew in /opt/homebrew/bin or /usr/local/bin).
    private static String findStockfish() {
        List<String> folders = new ArrayList<>();
        String path = System.getenv("PATH");
        if (path != null) {
            for (String folder : path.split(File.pathSeparator)) {
                folders.add(folder);
            }
        }
        folders.add("/usr/games");
        folders.add("/opt/homebrew/bin");
        folders.add("/usr/local/bin");

        for (String folder : folders) {
            File candidate = new File(folder, "stockfish");
            if (candidate.isFile() && candidate.canExecute()) {
                return candidate.getAbsolutePath();
            }
        }
        return null;
    }
}
