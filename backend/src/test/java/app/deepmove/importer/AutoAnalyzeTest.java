package app.deepmove.importer;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import app.deepmove.engine.EnginePool;
import app.deepmove.engine.EngineSettings;

import static app.deepmove.importer.SyncServiceTest.fullMonth;
import static app.deepmove.importer.SyncServiceTest.waitUntilFinished;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

// `deepmove.import.auto-analyze` is on by default: a sync queues the games it added.
// The engine pool is a mock that says Stockfish is there; the worker is off (pom.xml), so jobs stay queued.
// The case without Stockfish is covered by SyncServiceTest, where games stay not_analyzed.
@SpringBootTest
class AutoAnalyzeTest {

    @Autowired
    private SyncService syncService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private ChessComClient chessComClient;

    @MockitoBean
    private EnginePool enginePool;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM games");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('deepmovetester')");

        when(enginePool.ensureAvailable()).thenReturn(true);
        when(enginePool.isAvailable()).thenReturn(true);
        when(enginePool.getEngineName()).thenReturn("Stockfish Test");
        when(enginePool.getSettings()).thenReturn(new EngineSettings("stockfish", 18, 10000, 1, 128, 2));

        when(chessComClient.getArchiveUrls(anyString())).thenReturn(ChessComFixtures.archiveUrls());
        when(chessComClient.fetchMonth(ChessComFixtures.NEWEST_ARCHIVE, null, null))
                .thenReturn(fullMonth(ChessComFixtures.december2026Games()));
        when(chessComClient.fetchMonth(ChessComFixtures.OLDER_ARCHIVE, null, null)).thenReturn(fullMonth(List.of()));
    }

    @Test
    void addedGamesAreQueuedForAnalysis() throws Exception {
        syncService.startImport(SyncMode.LATEST_20);
        SyncStatus status = waitUntilFinished(syncService);

        assertThat(status.gamesAdded()).isEqualTo(2);
        List<String> gameStatuses = jdbcTemplate.queryForList("SELECT analysis_status FROM games", String.class);
        assertThat(gameStatuses).containsExactly("queued", "queued");
        Integer queuedJobs = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM analysis_jobs WHERE status = 'queued'", Integer.class);
        assertThat(queuedJobs).isEqualTo(2);
    }

    @Test
    void skippedGamesAreNotQueuedAgain() throws Exception {
        syncService.startImport(SyncMode.LATEST_20);
        waitUntilFinished(syncService);
        jdbcTemplate.update("DELETE FROM analysis_jobs");
        jdbcTemplate.update("UPDATE games SET analysis_status = 'not_analyzed'");

        syncService.startImport(SyncMode.LATEST_20);
        SyncStatus second = waitUntilFinished(syncService);

        assertThat(second.gamesAdded()).isEqualTo(0);
        Integer jobs = jdbcTemplate.queryForObject("SELECT count(*) FROM analysis_jobs", Integer.class);
        assertThat(jobs).isEqualTo(0);
    }
}
