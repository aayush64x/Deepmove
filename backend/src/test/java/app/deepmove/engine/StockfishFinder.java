package app.deepmove.engine;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

// For the tests that run the real Stockfish: they are skipped when this returns null.
public final class StockfishFinder {

    private StockfishFinder() {
    }

    // Looks for a `stockfish` executable on PATH and in the usual install folders
    // (Debian/Ubuntu put it in /usr/games, Homebrew in /opt/homebrew/bin or /usr/local/bin).
    public static String find() {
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
