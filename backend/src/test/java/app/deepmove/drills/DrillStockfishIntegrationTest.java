package app.deepmove.drills;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import app.deepmove.engine.EngineSettings;
import app.deepmove.engine.Eval;
import app.deepmove.engine.PositionAnalysis;
import app.deepmove.engine.StockfishFinder;
import app.deepmove.engine.UciEngine;
import app.deepmove.importer.ChessComClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

// Drills against the real Stockfish. Skipped when no Stockfish binary is found.
@SpringBootTest(properties = "deepmove.engine.pool-size=1")
@AutoConfigureMockMvc
@DirtiesContext
class DrillStockfishIntegrationTest {

    private static final String STOCKFISH = StockfishFinder.find();
    // Moves allowed before the mating test gives up: the two rooks mate in 5 with best play.
    private static final int MAX_PLAYER_MOVES = 20;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DrillCatalog catalog;

    @MockitoBean
    private ChessComClient chessComClient;

    private final JsonMapper json = JsonMapper.builder().build();

    @DynamicPropertySource
    static void useStockfish(DynamicPropertyRegistry registry) {
        registry.add("deepmove.engine.path", () -> STOCKFISH == null ? "stockfish-not-found" : STOCKFISH);
    }

    @BeforeAll
    static void requireStockfish() {
        assumeTrue(STOCKFISH != null, "Stockfish is not installed; skipping the drill engine tests");
    }

    // The player's side is played by a second Stockfish through the API until the game ends.
    @Test
    void theTwoRooksDrillEndsInMateAgainstTheRealEngine() throws Exception {
        long sessionId = json.readTree(mockMvc.perform(post("/api/drills/two-rooks/sessions"))
                .andReturn().getResponse().getContentAsString()).get("sessionId").asLong();

        String fen = catalog.find("two-rooks").orElseThrow().fen();
        JsonNode answer = null;
        try (UciEngine player = startEngine()) {
            for (int i = 0; i < MAX_PLAYER_MOVES; i++) {
                String uci = player.analyse(fen, 14, 1000).bestUci();
                long started = System.currentTimeMillis();
                answer = json.readTree(mockMvc.perform(post("/api/drills/sessions/" + sessionId + "/moves")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"uci\": \"" + uci + "\"}"))
                        .andReturn().getResponse().getContentAsString());
                // The engine's reply comes back in about a second at most.
                assertThat(System.currentTimeMillis() - started).isLessThan(2000);
                assertThat(answer.get("goalSlipped").asBoolean()).isFalse();
                if (!answer.get("outcome").isNull()) {
                    break;
                }
                fen = answer.get("fen").asString();
            }
        }

        assertThat(answer.get("outcome").get("reason").asString()).isEqualTo("checkmate");
        assertThat(answer.get("outcome").get("winner").asString()).isEqualTo("white");
        assertThat(answer.get("outcome").get("result").asString()).isEqualTo("success");
        assertThat(answer.get("reply").isNull()).isTrue();
    }

    // Every drill's goal is right with best play: a win drill is winning for the player, a draw drill
    // is not lost (and not simply won either, or it would be a win drill).
    @Test
    void everyDrillsGoalMatchesStockfish() {
        List<String> wrong = new ArrayList<>();
        try (UciEngine engine = startEngine()) {
            for (Drill drill : catalog.all()) {
                PositionAnalysis analysis = engine.analyse(drill.fen(), 40, 1500);
                String verdict = verdict(analysis.eval(), drill.playerIsWhite());
                if (!verdict.equals(drill.goal())) {
                    wrong.add(drill.id() + " is a " + verdict + " (" + analysis.eval() + ")");
                }
            }
        }
        assertThat(wrong).isEmpty();
    }

    // "win" from a mate or +150 cp for the player, "loss" from the other side's mate or -150 cp, else "draw".
    private static String verdict(Eval eval, boolean playerIsWhite) {
        int sign = playerIsWhite ? 1 : -1;
        int score = eval.mate() != null ? Integer.signum(sign * eval.mate()) * 10_000 : sign * eval.cp();
        if (score >= 150) {
            return Drill.WIN;
        }
        return score <= -150 ? "loss" : Drill.DRAW;
    }

    private static UciEngine startEngine() {
        UciEngine engine = new UciEngine(new EngineSettings(STOCKFISH, 18, 10000, 1, 64, 1));
        engine.start();
        return engine;
    }
}
