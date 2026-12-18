package app.deepmove.engine;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

// Keeps `pool-size` Stockfish processes and lends them out one at a time.
//
// If Stockfish cannot be started (not installed, wrong path) the app still runs:
// the pool is "unavailable" and analysis endpoints answer 503. They call ensureAvailable(),
// which tries again, so installing Stockfish works without restarting the backend.
@Component
public class EnginePool {

    private static final Logger log = LoggerFactory.getLogger(EnginePool.class);

    private final EngineSettings settings;

    // Engines that are not lent out right now.
    private final BlockingQueue<UciEngine> idleEngines = new LinkedBlockingQueue<>();
    // Every engine we started, lent out or not, so we can stop them all on shutdown.
    private final List<UciEngine> allEngines = new ArrayList<>();

    private volatile boolean available = false;
    private volatile String engineName = null;

    public EnginePool(EngineSettings settings) {
        this.settings = settings;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void startAtStartup() {
        ensureAvailable();
    }

    // Starts the engines if they are not running yet. Returns whether the engine can be used.
    public synchronized boolean ensureAvailable() {
        if (available) {
            return true;
        }
        List<UciEngine> started = new ArrayList<>();
        try {
            int engineCount = Math.max(settings.poolSize(), 1);
            for (int i = 0; i < engineCount; i++) {
                UciEngine engine = new UciEngine(settings);
                engine.start();
                started.add(engine);
            }
        } catch (EngineException e) {
            log.warn("Stockfish is not available ({}). Analysis is disabled until it can be started.",
                    e.getMessage());
            for (UciEngine engine : started) {
                engine.close();
            }
            return false;
        }

        allEngines.addAll(started);
        idleEngines.addAll(started);
        engineName = started.get(0).getName();
        available = true;
        return true;
    }

    public boolean isAvailable() {
        return available;
    }

    // e.g. "Stockfish 17.1", or null while the engine is unavailable.
    public String getEngineName() {
        return engineName;
    }

    public EngineSettings getSettings() {
        return settings;
    }

    // Returns a free engine, or null when all of them are busy (or none are running).
    // Every engine you get must be given back with release().
    public UciEngine tryBorrow() {
        return idleEngines.poll();
    }

    // Like tryBorrow(), but waits up to `timeout` for an engine to be released. Null if none was.
    public UciEngine borrow(Duration timeout) {
        try {
            return idleEngines.poll(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    public void release(UciEngine engine) {
        idleEngines.add(engine);
    }

    @PreDestroy
    public synchronized void stopAll() {
        for (UciEngine engine : allEngines) {
            engine.close();
        }
        allEngines.clear();
        idleEngines.clear();
        available = false;
    }
}
