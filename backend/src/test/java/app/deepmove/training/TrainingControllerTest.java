package app.deepmove.training;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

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
import app.deepmove.practice.PracticeFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The review schedule and the Today plan on data written straight into the tables.
// Days are counted in the player's time zone (America/Chicago here), so the tries are stored at noon there.
//
// All games have the player as White; three practice positions:
//   game 1 (Nov 1): ply 3 Bc4 "mistake", missed yesterday         -> due today
//                   ply 7 d3 "blunder", never tried               -> new
//   game 2 (Nov 2): ply 3 Qh5 "mistake", found today              -> due in 2 days
// Drills: "queen-mate" won once, "rook-mate" lost twice, the others never played.
@SpringBootTest
@AutoConfigureMockMvc
class TrainingControllerTest {

    private static final ZoneId ZONE = ZoneId.of("America/Chicago");
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AnalysisConfigRepository configRepository;

    @MockitoBean
    private ChessComClient chessComClient;

    @MockitoBean
    private EnginePool enginePool;

    private final LocalDate today = LocalDate.now(ZONE);
    private long game1;
    private long game2;

    @BeforeEach
    void seed() {
        jdbcTemplate.update("DELETE FROM training_plan_items");
        jdbcTemplate.update("DELETE FROM drill_sessions");
        jdbcTemplate.update("DELETE FROM games");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("INSERT INTO users (chesscom_username, time_zone) VALUES ('DeepmoveTester', 'America/Chicago')");
        long userId = jdbcTemplate.queryForObject("SELECT id FROM users", Long.class);
        long configId = configRepository.findOrCreate("Training test engine",
                new EngineSettings("stockfish", 18, 10000, 1, 128, 2));
        PracticeFixtures fixtures = new PracticeFixtures(jdbcTemplate, userId, configId);
        int version = PracticeFixtures.CURRENT_CLASSIFIER_VERSION;

        game1 = fixtures.insertGame(1, true, "e4", "e5", "Bc4", "Nc6", "Qh5", "Nf6", "d3");
        fixtures.insertMoveAnalysis(game1, 3, version, 52.0, 11.0, "mistake");
        fixtures.insertMoveAnalysis(game1, 7, version, 99.0, 40.0, "blunder");
        fixtures.insertPositionEval(game1, 2, "g1f3", "Nf3 Nc6");
        fixtures.insertPositionEval(game1, 6, "c4f7", "Bxf7+ Ke7");

        game2 = fixtures.insertGame(2, true, "e4", "e5", "Qh5", "Nc6");
        fixtures.insertMoveAnalysis(game2, 3, version, 55.0, 15.0, "mistake");
        fixtures.insertPositionEval(game2, 2, "g1f3", "Nf3 Nc6");

        insertAttempt(game1, 3, "miss", today.minusDays(1));
        insertAttempt(game2, 3, "best", today);

        insertDrillSession("queen-mate", "success", today.minusDays(10));
        insertDrillSession("rook-mate", "failed", today.minusDays(10));
        insertDrillSession("rook-mate", "failed", today.minusDays(9));
    }

    @Test
    void practiceShowsDuePositionsFirstThenNewThenLater() throws Exception {
        mockMvc.perform(get("/api/practice/positions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].gameId").value(game1))
                .andExpect(jsonPath("$[0].ply").value(3))
                .andExpect(jsonPath("$[0].reviewStatus").value("due"))
                .andExpect(jsonPath("$[0].dueOn").value(today.toString()))
                .andExpect(jsonPath("$[1].gameId").value(game1))
                .andExpect(jsonPath("$[1].ply").value(7))
                .andExpect(jsonPath("$[1].reviewStatus").value("new"))
                .andExpect(jsonPath("$[1].dueOn").isEmpty())
                .andExpect(jsonPath("$[2].gameId").value(game2))
                .andExpect(jsonPath("$[2].reviewStatus").value("later"))
                .andExpect(jsonPath("$[2].dueOn").value(today.plusDays(2).toString()));
    }

    @Test
    void todayPlansDueAndNewPositionsADrillNotWonAndATheme() throws Exception {
        mockMvc.perform(get("/api/training/today"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value(today.toString()))
                .andExpect(jsonPath("$.practiceDue").value(1))
                .andExpect(jsonPath("$.items", hasSize(4)))
                .andExpect(jsonPath("$.items[0].kind").value("practice"))
                .andExpect(jsonPath("$.items[0].gameId").value(game1))
                .andExpect(jsonPath("$.items[0].ply").value(3))
                .andExpect(jsonPath("$.items[0].title").value("2. Bc4? vs opponent1"))
                .andExpect(jsonPath("$.items[0].reason")
                        .value("You missed this on " + today.minusDays(1).format(SHORT_DATE) + ". Try it again."))
                .andExpect(jsonPath("$.items[0].done").value(false))
                .andExpect(jsonPath("$.items[1].ply").value(7))
                .andExpect(jsonPath("$.items[1].title").value("4. d3?? vs opponent1"))
                .andExpect(jsonPath("$.items[1].reason")
                        .value("New blunder from your game vs opponent1 on Nov 1 (\u221240 win%)."))
                .andExpect(jsonPath("$.items[2].kind").value("drill"))
                .andExpect(jsonPath("$.items[2].drillId").value("rook-mate"))
                .andExpect(jsonPath("$.items[2].reason").value("Played 2 times, not won yet."))
                .andExpect(jsonPath("$.items[3].kind").value("theme"))
                .andExpect(jsonPath("$.items[3].theme").value(expectedTheme()));
    }

    @Test
    void thePlanIsKeptForTheDay() throws Exception {
        mockMvc.perform(get("/api/training/today"));
        long planned = jdbcTemplate.queryForObject("SELECT count(*) FROM training_plan_items", Long.class);
        // Practising the new position makes it "later"; the plan still shows it.
        insertAttempt(game1, 7, "best", today);

        mockMvc.perform(get("/api/training/today"))
                .andExpect(jsonPath("$.items", hasSize(4)))
                .andExpect(jsonPath("$.items[1].ply").value(7))
                .andExpect(jsonPath("$.items[1].done").value(true))
                .andExpect(jsonPath("$.items[0].done").value(false));
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM training_plan_items", Long.class))
                .isEqualTo(planned);
    }

    @Test
    void aDrillFinishedTodayIsDone() throws Exception {
        insertDrillSession("rook-mate", "failed", today);
        // The plan is made after the session, so rook-mate (3 losses) is still the drill to win.
        mockMvc.perform(get("/api/training/today"))
                .andExpect(jsonPath("$.items[2].drillId").value("rook-mate"))
                .andExpect(jsonPath("$.items[2].done").value(true));
    }

    @Test
    void aThemeIsMarkedDoneByHand() throws Exception {
        mockMvc.perform(get("/api/training/today"));
        long themeId = jdbcTemplate.queryForObject(
                "SELECT id FROM training_plan_items WHERE kind = 'theme'", Long.class);

        mockMvc.perform(post("/api/training/items/" + themeId + "/done"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[3].done").value(true));
        // Twice is fine.
        mockMvc.perform(post("/api/training/items/" + themeId + "/done"))
                .andExpect(status().isOk());
    }

    @Test
    void markingAnUnknownItemIs404() throws Exception {
        mockMvc.perform(post("/api/training/items/999999/done"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("training_item_not_found"));
    }

    @Test
    void theStreakCountsConsecutiveTrainingDays() throws Exception {
        // Yesterday (a practice miss) and today (a practice try): 2. Ten and nine days ago are cut off.
        mockMvc.perform(get("/api/training/today"))
                .andExpect(jsonPath("$.streakDays").value(2))
                .andExpect(jsonPath("$.trainedToday").value(true));
    }

    @Test
    void theStreakLastsUntilTheDayIsOver() throws Exception {
        jdbcTemplate.update("DELETE FROM practice_attempts WHERE created_at > ?",
                Timestamp.from(today.atStartOfDay(ZONE).toInstant()));

        mockMvc.perform(get("/api/training/today"))
                .andExpect(jsonPath("$.streakDays").value(1))
                .andExpect(jsonPath("$.trainedToday").value(false));
    }

    // The one blunder (d3, ply 7) is in the opening, so the candidates are opening and the core three.
    private String expectedTheme() {
        List<String> candidates = List.of("opening", "hangingPiece", "fork", "mateIn1");
        return candidates.get((int) (today.toEpochDay() % candidates.size()));
    }

    private void insertAttempt(long gameId, int ply, String result, LocalDate day) {
        jdbcTemplate.update("INSERT INTO practice_attempts (game_id, ply, uci, result, created_at) VALUES (?, ?, ?, ?, ?)",
                gameId, ply, "a2a3", result, noon(day));
    }

    private void insertDrillSession(String drillId, String result, LocalDate day) {
        jdbcTemplate.update("""
                INSERT INTO drill_sessions (user_id, drill_id, result, end_reason, started_at, finished_at)
                VALUES ((SELECT id FROM users), ?, ?, 'checkmate', ?, ?)
                """, drillId, result, noon(day), noon(day));
    }

    private static Timestamp noon(LocalDate day) {
        return Timestamp.from(day.atTime(12, 0).atZone(ZONE).toInstant());
    }
}
