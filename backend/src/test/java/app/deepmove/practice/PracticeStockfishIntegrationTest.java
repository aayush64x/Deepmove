package app.deepmove.practice;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import app.deepmove.analysis.AnalysisConfigRepository;
import app.deepmove.engine.EngineSettings;
import app.deepmove.engine.StockfishFinder;
import app.deepmove.importer.ChessComClient;

import static org.hamcrest.Matchers.greaterThan;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Judges tries with the real Stockfish at depth 14. Skipped when no Stockfish binary is found.
// The position is the one after 1. e4 e5, where the player (White) played 2. Qh5.
@SpringBootTest(properties = "deepmove.engine.pool-size=1")
@AutoConfigureMockMvc
@DirtiesContext
class PracticeStockfishIntegrationTest {

    private static final String STOCKFISH = StockfishFinder.find();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AnalysisConfigRepository configRepository;

    @MockitoBean
    private ChessComClient chessComClient;

    private long gameId;

    @DynamicPropertySource
    static void useStockfish(DynamicPropertyRegistry registry) {
        registry.add("deepmove.engine.path", () -> STOCKFISH == null ? "stockfish-not-found" : STOCKFISH);
    }

    @BeforeAll
    static void requireStockfish() {
        assumeTrue(STOCKFISH != null, "Stockfish is not installed; skipping the practice engine test");
    }

    @BeforeEach
    void seedGame() {
        jdbcTemplate.update("DELETE FROM games");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('DeepmoveTester')");
        long userId = jdbcTemplate.queryForObject("SELECT id FROM users", Long.class);
        long configId = configRepository.findOrCreate("Practice integration engine",
                new EngineSettings("stockfish", 18, 10000, 1, 128, 1));
        PracticeFixtures fixtures = new PracticeFixtures(jdbcTemplate, userId, configId);

        gameId = fixtures.insertGame(1, true, "e4", "e5", "Qh5", "Nc6");
        // About +0.3 for White: a 52 % position.
        fixtures.insertMoveAnalysis(gameId, 3, PracticeFixtures.CURRENT_CLASSIFIER_VERSION, 52.0, 10.0, "mistake");
        fixtures.insertPositionEval(gameId, 2, "g1f3", "Nf3 Nc6 Bb5");
    }

    @Test
    void aSoundDevelopingMoveIsGood() throws Exception {
        check("b1c3")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("good"))
                .andExpect(jsonPath("$.yourSan").value("Nc3"));
    }

    @Test
    void givingAwayABishopIsAMiss() throws Exception {
        // 2. Ba6 loses the bishop to bxa6 or Nxa6.
        check("f1a6")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("miss"))
                .andExpect(jsonPath("$.yourSan").value("Ba6"))
                .andExpect(jsonPath("$.winLoss", greaterThan(20.0)));
    }

    private ResultActions check(String uci) throws Exception {
        return mockMvc.perform(post("/api/practice/check")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"gameId\": " + gameId + ", \"ply\": 3, \"uci\": \"" + uci + "\"}"));
    }
}
