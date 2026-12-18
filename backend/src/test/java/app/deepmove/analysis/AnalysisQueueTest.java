package app.deepmove.analysis;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import app.deepmove.engine.EnginePool;
import app.deepmove.engine.EngineSettings;
import app.deepmove.engine.UciEngine;
import app.deepmove.importer.ChessComClient;
import app.deepmove.importer.ChessComFixtures;
import app.deepmove.importer.GameImporter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

// Runs against the local Postgres. The engine pool is a mock, so nothing here starts Stockfish.
@SpringBootTest
class AnalysisQueueTest {

    private static final String WHITE_WIN_UUID = "5f1c0a2e-d93b-11f1-9c11-6cfe544c0428";
    private static final String BLACK_WIN_UUID = "b2e85c16-db96-11f1-b044-6cfe544c0428";

    @Autowired
    private AnalysisQueue queue;

    @Autowired
    private AnalysisConfigRepository configRepository;

    @Autowired
    private GameImporter gameImporter;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private AnalysisService analysisService;

    @Autowired
    private AnalysisWorker worker;

    // Stands in for Stockfish in the cancel test: it only reports progress.
    @MockitoBean
    private GameAnalyzer gameAnalyzer;

    @MockitoBean
    private ChessComClient chessComClient;

    @MockitoBean
    private EnginePool enginePool;

    private long configId;
    private long firstGameId;
    private long secondGameId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM games");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('DeepmoveTester')");
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM users", Long.class);
        gameImporter.importGame(userId, "DeepmoveTester", ChessComFixtures.gameWithUuid(WHITE_WIN_UUID));
        gameImporter.importGame(userId, "DeepmoveTester", ChessComFixtures.gameWithUuid(BLACK_WIN_UUID));
        firstGameId = gameId(WHITE_WIN_UUID);
        secondGameId = gameId(BLACK_WIN_UUID);

        configId = configRepository.findOrCreate("Queue test engine",
                new EngineSettings("stockfish", 18, 10000, 1, 128, 2));
    }

    @Test
    void enqueueMarksTheGameQueuedOnlyOnce() {
        assertThat(queue.enqueue(firstGameId, configId)).isTrue();
        assertThat(gameStatus(firstGameId)).isEqualTo("queued");

        // A second open job for the same game is refused by the partial unique index.
        assertThat(queue.enqueue(firstGameId, configId)).isFalse();
        assertThat(jobCount(firstGameId)).isEqualTo(1);
        assertThat(queue.countQueued()).isEqualTo(1);
    }

    @Test
    void claimTakesTheOldestJobAndMarksItRunning() {
        queue.enqueue(firstGameId, configId);
        queue.enqueue(secondGameId, configId);

        AnalysisJob job = queue.claimNext(configId).orElseThrow();

        assertThat(job.gameId()).isEqualTo(firstGameId);
        assertThat(job.attempts()).isEqualTo(1);
        assertThat(jobStatus(job.id())).isEqualTo("running");
        assertThat(gameStatus(firstGameId)).isEqualTo("analyzing");
        // A running job still counts as open: the game cannot be queued twice.
        assertThat(queue.enqueue(firstGameId, configId)).isFalse();
    }

    @Test
    void claimReturnsEmptyWhenNothingIsQueued() {
        assertThat(queue.claimNext(configId)).isEmpty();
    }

    @Test
    void claimSkipsAJobLockedByAnotherWorker() throws Exception {
        queue.enqueue(firstGameId, configId);
        queue.enqueue(secondGameId, configId);
        long firstJobId = jdbcTemplate.queryForObject(
                "SELECT id FROM analysis_jobs WHERE game_id = ?", Long.class, firstGameId);

        // Another "worker" holds a row lock on the first job inside an open transaction.
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread otherWorker = new Thread(() -> transactionTemplate.executeWithoutResult(status -> {
            jdbcTemplate.queryForList("SELECT id FROM analysis_jobs WHERE id = ? FOR UPDATE", firstJobId);
            locked.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));
        otherWorker.start();
        assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

        Optional<AnalysisJob> claimed = queue.claimNext(configId);

        release.countDown();
        otherWorker.join();
        assertThat(claimed).isPresent();
        assertThat(claimed.get().gameId()).isEqualTo(secondGameId);
        assertThat(jobStatus(firstJobId)).isEqualTo("queued");
    }

    @Test
    void failedJobIsRetriedUntilMaxAttempts() {
        queue.enqueue(firstGameId, configId);

        for (int attempt = 1; attempt < AnalysisQueue.MAX_ATTEMPTS; attempt++) {
            AnalysisJob job = queue.claimNext(configId).orElseThrow();
            assertThat(job.attempts()).isEqualTo(attempt);
            queue.markFailed(job, "Engine did not answer in time");
            assertThat(jobStatus(job.id())).isEqualTo("queued");
            assertThat(gameStatus(firstGameId)).isEqualTo("queued");
        }

        AnalysisJob lastTry = queue.claimNext(configId).orElseThrow();
        assertThat(lastTry.attempts()).isEqualTo(AnalysisQueue.MAX_ATTEMPTS);
        queue.markFailed(lastTry, "Engine did not answer in time");

        assertThat(jobStatus(lastTry.id())).isEqualTo("failed");
        assertThat(gameStatus(firstGameId)).isEqualTo("failed");
        assertThat(queue.claimNext(configId)).isEmpty();
        String lastError = jdbcTemplate.queryForObject(
                "SELECT last_error FROM analysis_jobs WHERE id = ?", String.class, lastTry.id());
        assertThat(lastError).isEqualTo("Engine did not answer in time");
        // A failed game can be queued again.
        assertThat(queue.enqueue(firstGameId, configId)).isTrue();
    }

    @Test
    void markDoneClosesTheJob() {
        queue.enqueue(firstGameId, configId);
        AnalysisJob job = queue.claimNext(configId).orElseThrow();

        queue.markDone(job);

        assertThat(jobStatus(job.id())).isEqualTo("done");
        assertThat(queue.enqueue(firstGameId, configId)).isTrue();
    }

    @Test
    void staleRunningJobsAreQueuedAgainAtStartup() {
        queue.enqueue(firstGameId, configId);
        queue.enqueue(secondGameId, configId);
        AnalysisJob interrupted = queue.claimNext(configId).orElseThrow();
        AnalysisJob outOfAttempts = queue.claimNext(configId).orElseThrow();
        jdbcTemplate.update("UPDATE analysis_jobs SET attempts = ? WHERE id = ?",
                AnalysisQueue.MAX_ATTEMPTS, outOfAttempts.id());

        int reset = queue.resetStaleJobs();

        assertThat(reset).isEqualTo(1);
        assertThat(jobStatus(interrupted.id())).isEqualTo("queued");
        assertThat(gameStatus(interrupted.gameId())).isEqualTo("queued");
        assertThat(jobStatus(outOfAttempts.id())).isEqualTo("failed");
        assertThat(gameStatus(outOfAttempts.gameId())).isEqualTo("failed");
    }

    @Test
    void cancelAllCancelsQueuedAndRunningJobs() {
        queue.enqueue(firstGameId, configId);
        queue.enqueue(secondGameId, configId);
        AnalysisJob running = queue.claimNext(configId).orElseThrow();

        List<AnalysisQueue.CancelledJob> cancelled = queue.cancelAll();

        assertThat(cancelled).hasSize(2);
        assertThat(cancelled).filteredOn(AnalysisQueue.CancelledJob::wasRunning)
                .extracting(AnalysisQueue.CancelledJob::id)
                .containsExactly(running.id());
        assertThat(gameStatus(firstGameId)).isEqualTo("not_analyzed");
        assertThat(gameStatus(secondGameId)).isEqualTo("not_analyzed");
        assertThat(queue.countQueued()).isZero();
        assertThat(queue.claimNext(configId)).isEmpty();
        // A cancelled game can be queued again.
        assertThat(queue.enqueue(firstGameId, configId)).isTrue();
    }

    @Test
    void cancelAllLeavesAnalyzedGamesAlone() {
        queue.enqueue(firstGameId, configId);
        queue.markDone(queue.claimNext(configId).orElseThrow());
        jdbcTemplate.update("UPDATE games SET analysis_status = 'analyzed' WHERE id = ?", firstGameId);

        assertThat(queue.cancelAll()).isEmpty();

        assertThat(gameStatus(firstGameId)).isEqualTo("analyzed");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM analysis_jobs WHERE game_id = ?", String.class, firstGameId)).isEqualTo("done");
    }

    @Test
    void aCancelledJobIsNeverQueuedAgainOrMarkedDone() {
        queue.enqueue(firstGameId, configId);
        AnalysisJob job = queue.claimNext(configId).orElseThrow();
        queue.cancelAll();

        // The worker finishing or failing after the cancel changes nothing.
        queue.markFailed(job, "Engine did not answer in time");
        queue.markDone(job);

        assertThat(jobStatus(job.id())).isEqualTo("cancelled");
        assertThat(gameStatus(firstGameId)).isEqualTo("not_analyzed");
        assertThat(queue.countQueued()).isZero();
    }

    @Test
    void cancelStopsARunningJobAfterItsCurrentPosition() {
        queue.enqueue(firstGameId, configId);
        AnalysisJob job = queue.claimNext(configId).orElseThrow();
        UciEngine engine = mock(UciEngine.class);
        List<Integer> positionsAnalyzed = new ArrayList<>();
        doAnswer(invocation -> {
            ProgressListener progress = invocation.getArgument(3);
            for (int ply = 0; ply < 10; ply++) {
                positionsAnalyzed.add(ply);
                progress.update(ply, 10);
                if (ply == 2) {
                    assertThat(analysisService.cancelAll()).isEqualTo(1);
                }
            }
            return null;
        }).when(gameAnalyzer).analyze(anyLong(), anyLong(), any(), any());

        worker.runJob(job, configId, engine);

        // Position 3 was being analyzed when the cancel came; nothing after it.
        assertThat(positionsAnalyzed).containsExactly(0, 1, 2, 3);
        assertThat(jobStatus(job.id())).isEqualTo("cancelled");
        assertThat(gameStatus(firstGameId)).isEqualTo("not_analyzed");
        assertThat(worker.getRunningGames()).isEmpty();
        verify(enginePool).release(engine);
    }

    private long gameId(String uuid) {
        return jdbcTemplate.queryForObject("SELECT id FROM games WHERE source_game_id = ?", Long.class, uuid);
    }

    private String gameStatus(long gameId) {
        return jdbcTemplate.queryForObject("SELECT analysis_status FROM games WHERE id = ?", String.class, gameId);
    }

    private String jobStatus(long jobId) {
        return jdbcTemplate.queryForObject("SELECT status FROM analysis_jobs WHERE id = ?", String.class, jobId);
    }

    private int jobCount(long gameId) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM analysis_jobs WHERE game_id = ?", Integer.class, gameId);
    }
}
