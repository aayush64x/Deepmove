package app.deepmove.engine;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// One Stockfish process, spoken to with the UCI protocol over stdin/stdout.
//
// A small background thread copies every line the engine prints into a queue. The caller reads
// from that queue with a timeout, so a hung engine can never block a worker forever.
//
// Not thread-safe: one worker uses one engine at a time (EnginePool makes sure of that).
public class UciEngine implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(UciEngine.class);

    // How long we wait for "uciok" and "readyok".
    private static final long HANDSHAKE_TIMEOUT_MS = 10_000;
    // Extra time on top of the move time cap before we decide the engine is stuck.
    private static final long ANALYSIS_GRACE_MS = 5_000;
    // Put into the line queue when the engine's output ends (the process exited).
    private static final String END_OF_OUTPUT = "\u0000end-of-output";

    private final EngineSettings settings;

    private Process process;
    private Writer input;
    private BlockingQueue<String> outputLines;
    private String name;

    public UciEngine(EngineSettings settings) {
        this.settings = settings;
    }

    // Starts the process and does the UCI handshake. Throws EngineException if the binary is missing.
    public void start() {
        try {
            process = new ProcessBuilder(settings.path()).redirectErrorStream(true).start();
        } catch (IOException e) {
            throw new EngineException("Could not start " + settings.path(), e);
        }
        input = new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8);
        outputLines = new LinkedBlockingQueue<>();
        startOutputReader(process, outputLines);

        try {
            send("uci");
            long deadline = System.currentTimeMillis() + HANDSHAKE_TIMEOUT_MS;
            String line = readLine(deadline);
            while (!line.equals("uciok")) {
                String engineName = UciInfoParser.parseEngineName(line);
                if (engineName != null) {
                    name = engineName;
                }
                line = readLine(deadline);
            }
            if (name == null) {
                name = "Unknown engine";
            }

            send("setoption name Threads value " + settings.threads());
            send("setoption name Hash value " + settings.hashMb());
            send("setoption name MultiPV value " + EngineSettings.MULTIPV);
            waitUntilReady();
        } catch (EngineException e) {
            close();
            throw e;
        }
        log.info("Started engine {} ({})", name, settings.path());
    }

    public String getName() {
        return name;
    }

    // Tells the engine that the next positions belong to a new game, so it clears what it learned.
    public void newGame() {
        restartIfDead();
        try {
            send("ucinewgame");
            waitUntilReady();
        } catch (EngineException e) {
            restartQuietly();
            throw e;
        }
    }

    // Analyses one position. The result's eval is from WHITE's point of view.
    // On a timeout or a crashed process the engine is restarted and the error is thrown,
    // so the caller's job fails and is retried later.
    public PositionAnalysis analyse(String fen) {
        return analyse(fen, settings.depth());
    }

    // Same, at another depth than the configured one (practice checks use a quicker search).
    public PositionAnalysis analyse(String fen, int depth) {
        return analyse(fen, depth, settings.moveTimeCapMs());
    }

    // Same, with another time cap too (drill replies must come back quickly).
    public PositionAnalysis analyse(String fen, int depth, int moveTimeCapMs) {
        restartIfDead();
        try {
            return search(fen, depth, moveTimeCapMs);
        } catch (EngineException e) {
            restartQuietly();
            throw e;
        }
    }

    @Override
    public void close() {
        if (process == null) {
            return;
        }
        try {
            send("quit");
        } catch (EngineException e) {
            // The process is already gone; nothing to tell it.
        }
        try {
            if (!process.waitFor(1, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
        }
        process = null;
    }

    private PositionAnalysis search(String fen, int depth, int moveTimeCapMs) {
        send("position fen " + fen);
        // With both limits Stockfish stops at whichever comes first: depth is the goal,
        // the time cap protects us from positions that take very long.
        send("go depth " + depth + " movetime " + moveTimeCapMs);

        long deadline = System.currentTimeMillis() + moveTimeCapMs + ANALYSIS_GRACE_MS;
        UciInfo lastInfo = null;
        String line = readLine(deadline);
        while (!line.startsWith("bestmove")) {
            UciInfo info = UciInfoParser.parseInfo(line);
            if (info != null) {
                // Each new line is from a deeper (or equal) search, so the last one is the best we have.
                lastInfo = info;
            }
            line = readLine(deadline);
        }

        String bestUci = UciInfoParser.parseBestMove(line);
        if (lastInfo == null) {
            throw new EngineException("Engine gave no score for position " + fen);
        }

        List<String> pv = new ArrayList<>(lastInfo.pv());
        if (pv.isEmpty() && bestUci != null) {
            pv.add(bestUci);
        }
        boolean whiteToMove = isWhiteToMove(fen);
        Eval eval = Eval.fromSideToMove(lastInfo.cp(), lastInfo.mate(), whiteToMove);
        return new PositionAnalysis(eval, lastInfo.depth(), bestUci, pv);
    }

    // The second field of a FEN is the side to move: "w" or "b".
    static boolean isWhiteToMove(String fen) {
        String[] fields = fen.trim().split("\\s+");
        return fields.length < 2 || fields[1].equals("w");
    }

    private void waitUntilReady() {
        send("isready");
        long deadline = System.currentTimeMillis() + HANDSHAKE_TIMEOUT_MS;
        String line = readLine(deadline);
        while (!line.equals("readyok")) {
            line = readLine(deadline);
        }
    }

    private void send(String command) {
        if (process == null) {
            throw new EngineException("Engine is not running");
        }
        try {
            input.write(command + "\n");
            input.flush();
        } catch (IOException e) {
            throw new EngineException("Could not write to the engine", e);
        }
    }

    // Waits for the next line until `deadlineMillis`. Throws when the time is up or the engine exited.
    private String readLine(long deadlineMillis) {
        long waitMillis = deadlineMillis - System.currentTimeMillis();
        String line;
        try {
            line = outputLines.poll(Math.max(waitMillis, 0), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new EngineException("Interrupted while waiting for the engine", e);
        }
        if (line == null) {
            throw new EngineException("Engine did not answer in time");
        }
        if (line.equals(END_OF_OUTPUT)) {
            throw new EngineException("Engine process exited");
        }
        return line.trim();
    }

    private void restartIfDead() {
        if (process == null || !process.isAlive()) {
            log.warn("Engine process is not running; starting it again");
            close();
            start();
        }
    }

    // Used after an error: kill the process and start a fresh one for the next job.
    // If the restart fails too, the next call tries again (restartIfDead).
    private void restartQuietly() {
        if (process != null) {
            process.destroyForcibly();
            process = null;
        }
        try {
            start();
        } catch (EngineException e) {
            log.warn("Could not restart the engine: {}", e.getMessage());
        }
    }

    private static void startOutputReader(Process process, BlockingQueue<String> lines) {
        Thread reader = new Thread(() -> {
            try (BufferedReader output = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line = output.readLine();
                while (line != null) {
                    lines.add(line);
                    line = output.readLine();
                }
            } catch (IOException e) {
                // The stream closes when the process is killed; that is the normal way out.
            }
            lines.add(END_OF_OUTPUT);
        }, "uci-engine-reader");
        reader.setDaemon(true);
        reader.start();
    }
}
