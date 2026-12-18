package app.deepmove.analysis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import app.deepmove.engine.EnginePool;
import app.deepmove.engine.UciEngine;
import jakarta.annotation.PreDestroy;

// Every second: while an engine is free and a job is queued, start that job on its own thread.
// Progress of running jobs is kept in memory for GET /api/analysis/status (lost on restart, which is fine:
// the jobs themselves are in the database and are queued again at startup).
@Component
public class AnalysisWorker {

    private static final Logger log = LoggerFactory.getLogger(AnalysisWorker.class);

    private final AnalysisQueue queue;
    private final AnalysisConfigRepository configRepository;
    private final GameAnalyzer gameAnalyzer;
    private final EnginePool enginePool;
    // Tests turn the worker off so queued jobs stay where the test put them.
    private final boolean enabled;

    // One thread per engine: a job only starts when it has an engine, so this is always enough.
    private final ExecutorService executor;
    private final Map<Long, AnalysisProgress> runningGames = new ConcurrentHashMap<>();

    public AnalysisWorker(
            AnalysisQueue queue,
            AnalysisConfigRepository configRepository,
            GameAnalyzer gameAnalyzer,
            EnginePool enginePool,
            @Value("${deepmove.analysis.worker-enabled:true}") boolean enabled,
            @Value("${deepmove.engine.pool-size}") int poolSize) {
        this.queue = queue;
        this.configRepository = configRepository;
        this.gameAnalyzer = gameAnalyzer;
        this.enginePool = enginePool;
        this.enabled = enabled;
        this.executor = Executors.newFixedThreadPool(Math.max(poolSize, 1));
    }

    @EventListener(ApplicationReadyEvent.class)
    public void resetStaleJobsAtStartup() {
        if (!enabled) {
            return;
        }
        int reset = queue.resetStaleJobs();
        if (reset > 0) {
            log.info("Queued {} analysis jobs again that were cut off by the last shutdown", reset);
        }
    }

    @Scheduled(fixedDelay = 1000)
    public void startQueuedJobs() {
        if (!enabled || !enginePool.isAvailable()) {
            return;
        }
        long configId = configRepository.findOrCreate(enginePool.getEngineName(), enginePool.getSettings());

        while (true) {
            UciEngine engine = enginePool.tryBorrow();
            if (engine == null) {
                return;
            }
            Optional<AnalysisJob> job = queue.claimNext(configId);
            if (job.isEmpty()) {
                enginePool.release(engine);
                return;
            }
            executor.submit(() -> runJob(job.get(), configId, engine));
        }
    }

    // Games being analysed right now, sorted by game id.
    public List<AnalysisProgress> getRunningGames() {
        List<AnalysisProgress> running = new ArrayList<>(runningGames.values());
        running.sort(Comparator.comparingLong(AnalysisProgress::gameId));
        return running;
    }

    @PreDestroy
    void stopExecutor() {
        executor.shutdownNow();
    }

    // Runs on an executor thread. Every outcome gives the engine back and clears the progress entry.
    private void runJob(AnalysisJob job, long configId, UciEngine engine) {
        long gameId = job.gameId();
        try {
            runningGames.put(gameId, new AnalysisProgress(gameId, 0, 0));
            long startedAt = System.currentTimeMillis();

            gameAnalyzer.analyze(gameId, configId, engine, (pliesDone, pliesTotal) ->
                    runningGames.put(gameId, new AnalysisProgress(gameId, pliesDone, pliesTotal)));

            queue.markDone(job);
            log.info("Analyzed game {} in {} ms", gameId, System.currentTimeMillis() - startedAt);
        } catch (Exception e) {
            log.warn("Analysis of game {} failed", gameId, e);
            queue.markFailed(job, e.getMessage());
        } finally {
            runningGames.remove(gameId);
            enginePool.release(engine);
        }
    }
}
