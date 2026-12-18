package app.deepmove.importer;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import app.deepmove.api.ApiException;
import app.deepmove.player.PlayerProfile;
import app.deepmove.player.PlayerRepository;
import jakarta.annotation.PreDestroy;

// Imports the player's latest games from Chess.com on a background thread.
// Only one import runs at a time; its progress is kept in memory (it is lost on restart, which is fine).
@Service
public class SyncService {

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);

    // "latest20" mode: stop after this many matching games, whether they were new or not.
    private static final int LATEST_GAMES_LIMIT = 20;

    private final ChessComClient chessComClient;
    private final GameImporter gameImporter;
    private final PlayerRepository playerRepository;
    private final String wantedRules;
    private final String wantedTimeControl;

    // A single thread means imports can never overlap, even if the running check below had a bug.
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicReference<SyncStatus> status = new AtomicReference<>(SyncStatus.notStarted());

    public SyncService(
            ChessComClient chessComClient,
            GameImporter gameImporter,
            PlayerRepository playerRepository,
            @Value("${deepmove.import.rules}") String wantedRules,
            @Value("${deepmove.import.time-control}") String wantedTimeControl) {
        this.chessComClient = chessComClient;
        this.gameImporter = gameImporter;
        this.playerRepository = playerRepository;
        this.wantedRules = wantedRules;
        this.wantedTimeControl = wantedTimeControl;
    }

    public SyncStatus getStatus() {
        return status.get();
    }

    // Starts the import and returns at once. `synchronized` so two requests
    // arriving together cannot both pass the "already running" check.
    public synchronized SyncStatus startLatestGamesImport() {
        if (status.get().running()) {
            throw new ApiException(HttpStatus.CONFLICT, "sync_running", "An import is already running.");
        }

        PlayerProfile profile = playerRepository.findProfile();
        Long userId = playerRepository.findUserId();
        if (profile.chesscomUsername() == null || userId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "username_required",
                    "Set your Chess.com username first.");
        }

        SyncStatus started = SyncStatus.started(Instant.now());
        status.set(started);
        String username = profile.chesscomUsername();
        executor.submit(() -> runImport(userId, username));
        return started;
    }

    @PreDestroy
    void stopExecutor() {
        executor.shutdownNow();
    }

    // Runs on the background thread. Every outcome ends with running = false,
    // so a failed import never blocks the next one.
    private void runImport(long userId, String username) {
        try {
            importLatestGames(userId, username);
            playerRepository.markSynced(userId);
            status.set(status.get().finished(Instant.now(), null));
            log.info("Import finished: {} added, {} skipped",
                    status.get().gamesAdded(), status.get().gamesSkipped());
        } catch (ChessComUnavailableException e) {
            log.warn("Import failed: Chess.com unavailable", e);
            status.set(status.get().finished(Instant.now(), "Could not reach Chess.com. Try again."));
        } catch (RuntimeException e) {
            log.error("Import failed", e);
            status.set(status.get().finished(Instant.now(), "The import failed. See the backend log for details."));
        }
    }

    // Walks the monthly archives from the newest month back, and each month from its newest game back.
    private void importLatestGames(long userId, String username) {
        int matchingGamesSeen = 0;
        int added = 0;
        int skipped = 0;

        List<String> archiveUrls = chessComClient.getArchiveUrls(username);
        for (int archiveIndex = archiveUrls.size() - 1; archiveIndex >= 0; archiveIndex--) {
            List<ChessComGame> games = chessComClient.getMonthGames(archiveUrls.get(archiveIndex));

            for (int gameIndex = games.size() - 1; gameIndex >= 0; gameIndex--) {
                ChessComGame game = games.get(gameIndex);
                if (!isWantedGame(game)) {
                    continue;
                }

                matchingGamesSeen++;
                boolean wasAdded = gameImporter.importGame(userId, username, game);
                if (wasAdded) {
                    added++;
                } else {
                    skipped++;
                }
                status.set(status.get().withCounts(added, skipped));

                if (matchingGamesSeen >= LATEST_GAMES_LIMIT) {
                    return;
                }
            }
        }
    }

    // Only the configured kind of game is imported (standard chess, 10 minutes, in this slice).
    private boolean isWantedGame(ChessComGame game) {
        return wantedRules.equals(game.rules()) && wantedTimeControl.equals(game.timeControl());
    }
}
