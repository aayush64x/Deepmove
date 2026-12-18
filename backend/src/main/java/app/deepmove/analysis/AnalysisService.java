package app.deepmove.analysis;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.deepmove.api.ApiException;
import app.deepmove.classification.Reclassifier;
import app.deepmove.engine.EnginePool;

// What the analysis endpoints do (docs/contracts/slice-2.md). The real work happens in AnalysisWorker.
@Service
public class AnalysisService {

    private final EnginePool enginePool;
    private final AnalysisQueue queue;
    private final AnalysisRepository analysisRepository;
    private final AnalysisConfigRepository configRepository;
    private final AnalysisWorker worker;
    private final Reclassifier reclassifier;

    public AnalysisService(
            EnginePool enginePool,
            AnalysisQueue queue,
            AnalysisRepository analysisRepository,
            AnalysisConfigRepository configRepository,
            AnalysisWorker worker,
            Reclassifier reclassifier) {
        this.enginePool = enginePool;
        this.queue = queue;
        this.analysisRepository = analysisRepository;
        this.configRepository = configRepository;
        this.worker = worker;
        this.reclassifier = reclassifier;
    }

    // Returns the game's status after the request: "queued", or "analyzed" when the game already
    // has an analysis made with the current engine settings (nothing to do then).
    public String requestAnalysis(long gameId) {
        long configId = currentConfigId();
        if (!analysisRepository.gameExists(gameId)) {
            throw ApiException.gameNotFound(gameId);
        }
        if (analysisRepository.isAnalyzedWithConfig(gameId, configId)) {
            return "analyzed";
        }
        boolean queued = queue.enqueue(gameId, configId);
        if (!queued) {
            throw new ApiException(HttpStatus.CONFLICT, "analysis_pending",
                    "This game is already queued or being analyzed.");
        }
        return "queued";
    }

    // Queues every game that was never analysed or whose analysis failed. Returns how many were queued.
    @Transactional
    public int queueUnanalyzedGames() {
        return queueGames(analysisRepository.findGamesToQueue());
    }

    // Queues the given games (used right after an import). Games that already have an open job are
    // left alone. Returns how many were queued. Call isEngineAvailable() first: this needs the engine.
    @Transactional
    public int queueGames(List<Long> gameIds) {
        long configId = currentConfigId();
        int queuedCount = 0;
        for (long gameId : gameIds) {
            if (queue.enqueue(gameId, configId)) {
                queuedCount++;
            }
        }
        return queuedCount;
    }

    // Cancels all queued and running analysis. Works without the engine. Returns how many games were cancelled.
    public int cancelAll() {
        List<AnalysisQueue.CancelledJob> cancelled = queue.cancelAll();
        worker.stopJobs(cancelled.stream()
                .filter(AnalysisQueue.CancelledJob::wasRunning)
                .map(AnalysisQueue.CancelledJob::id)
                .toList());
        return cancelled.size();
    }

    // Tries to start Stockfish if it is not running yet, like the analysis endpoints do.
    public boolean isEngineAvailable() {
        return enginePool.ensureAvailable();
    }

    // Never fails, even without an engine: the UI uses it to show that the engine is missing.
    public AnalysisStatus getStatus() {
        List<AnalysisProgress> running = worker.getRunningGames();
        return new AnalysisStatus(
                enginePool.isAvailable(),
                enginePool.getEngineName(),
                queue.countQueued(),
                analysisRepository.countFailedGames(),
                running);
    }

    public int reclassifyAll() {
        // The contract asks for 503 on every analysis endpoint but status when the engine is missing,
        // even though relabelling itself never runs the engine.
        requireEngine();
        return reclassifier.reclassifyAllAnalyzedGames();
    }

    private long currentConfigId() {
        requireEngine();
        return configRepository.findOrCreate(enginePool.getEngineName(), enginePool.getSettings());
    }

    // Tries to start Stockfish again if it was missing, so installing it needs no backend restart.
    private void requireEngine() {
        if (!enginePool.ensureAvailable()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "engine_unavailable",
                    "Stockfish was not found. Install it with: brew install stockfish");
        }
    }
}
