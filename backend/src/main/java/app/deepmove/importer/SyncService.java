package app.deepmove.importer;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import app.deepmove.analysis.AnalysisService;
import app.deepmove.api.ApiException;
import app.deepmove.player.PlayerProfile;
import app.deepmove.player.PlayerRepository;
import jakarta.annotation.PreDestroy;

// Imports the player's games from Chess.com on a background thread (docs/contracts/slice-3.md).
// Only one import runs at a time; its progress is kept in memory (it is lost on restart, which is fine).
// Games added by an import are queued for analysis right away when `deepmove.import.auto-analyze` is on.
@Service
public class SyncService {

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);

    // "latest20" mode: stop after this many matching games, whether they were new or not.
    private static final int LATEST_GAMES_LIMIT = 20;

    private final ChessComClient chessComClient;
    private final GameImporter gameImporter;
    private final PlayerRepository playerRepository;
    private final SyncStateRepository syncStateRepository;
    private final AnalysisService analysisService;
    private final String wantedRules;
    private final String wantedTimeControl;
    private final boolean autoAnalyze;

    // A single thread means imports can never overlap, even if the running check below had a bug.
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicReference<SyncStatus> status = new AtomicReference<>(SyncStatus.notStarted());

    public SyncService(
            ChessComClient chessComClient,
            GameImporter gameImporter,
            PlayerRepository playerRepository,
            SyncStateRepository syncStateRepository,
            AnalysisService analysisService,
            @Value("${deepmove.import.rules}") String wantedRules,
            @Value("${deepmove.import.time-control}") String wantedTimeControl,
            @Value("${deepmove.import.auto-analyze}") boolean autoAnalyze) {
        this.chessComClient = chessComClient;
        this.gameImporter = gameImporter;
        this.playerRepository = playerRepository;
        this.syncStateRepository = syncStateRepository;
        this.analysisService = analysisService;
        this.wantedRules = wantedRules;
        this.wantedTimeControl = wantedTimeControl;
        this.autoAnalyze = autoAnalyze;
    }

    public SyncStatus getStatus() {
        return status.get();
    }

    // Starts the import and returns at once. `synchronized` so two requests
    // arriving together cannot both pass the "already running" check.
    public synchronized SyncStatus startImport(SyncMode mode) {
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
        executor.submit(() -> runImport(userId, username, mode));
        return started;
    }

    @PreDestroy
    void stopExecutor() {
        executor.shutdownNow();
    }

    // Runs on the background thread. Every outcome ends with running = false,
    // so a failed import never blocks the next one.
    private void runImport(long userId, String username, SyncMode mode) {
        // Filled in as games are added, so even a failed import queues what it did add.
        List<Long> addedGameIds = new ArrayList<>();
        String error = null;
        try {
            if (mode == SyncMode.INCREMENTAL) {
                importNewGames(userId, username, addedGameIds);
            } else {
                importLatestGames(userId, username, addedGameIds);
            }
            playerRepository.markSynced(userId);
            log.info("Import finished: {} added, {} skipped",
                    status.get().gamesAdded(), status.get().gamesSkipped());
        } catch (ChessComUnavailableException e) {
            log.warn("Import failed: Chess.com unavailable", e);
            error = ChessComUnavailableException.USER_MESSAGE;
        } catch (RuntimeException e) {
            log.error("Import failed", e);
            error = "The import failed. See the backend log for details.";
        }

        // Queued before the status says "finished", so whoever waits for the import sees the jobs.
        queueForAnalysis(addedGameIds);
        status.set(status.get().finished(Instant.now(), error));
    }

    // "latest20": walks the monthly archives from the newest month back, and each month from its
    // newest game back, until 20 matching games were seen.
    private void importLatestGames(long userId, String username, List<Long> addedGameIds) {
        int matchingGamesSeen = 0;

        List<String> archiveUrls = chessComClient.getArchiveUrls(username);
        for (int archiveIndex = archiveUrls.size() - 1; archiveIndex >= 0; archiveIndex--) {
            String archiveUrl = archiveUrls.get(archiveIndex);
            // Always a full download (no stored headers sent): this mode looks at older months too.
            MonthFetchResult month = chessComClient.fetchMonth(archiveUrl, null, null);
            List<ChessComGame> games = month.games();

            for (int gameIndex = games.size() - 1; gameIndex >= 0; gameIndex--) {
                ChessComGame game = games.get(gameIndex);
                if (!isWantedGame(game)) {
                    continue;
                }
                importAndCount(userId, username, game, addedGameIds);
                matchingGamesSeen++;
                if (matchingGamesSeen >= LATEST_GAMES_LIMIT) {
                    break;
                }
            }

            // Remembered so a later incremental sync knows where to start.
            syncStateRepository.saveFetched(userId, archiveUrl, month.etag(), month.lastModified());
            if (matchingGamesSeen >= LATEST_GAMES_LIMIT) {
                return;
            }
        }
    }

    // "incremental": fetches only the newest month we fetched before and any newer months, each one
    // only if Chess.com says it changed, and imports every matching game in them (no limit).
    // Older months cannot get new games, so they are never fetched again.
    private void importNewGames(long userId, String username, List<Long> addedGameIds) {
        List<String> archiveUrls = chessComClient.getArchiveUrls(username);
        Map<String, SyncState> statesByUrl = syncStateRepository.findByArchiveUrl(userId);

        int newestFetchedIndex = findNewestFetchedArchive(archiveUrls, statesByUrl);
        if (newestFetchedIndex < 0) {
            // Nothing fetched yet, so we do not know where to start: begin like "latest20".
            importLatestGames(userId, username, addedGameIds);
            return;
        }

        for (int archiveIndex = newestFetchedIndex; archiveIndex < archiveUrls.size(); archiveIndex++) {
            String archiveUrl = archiveUrls.get(archiveIndex);
            SyncState state = statesByUrl.get(archiveUrl);
            String etag = state == null ? null : state.etag();
            String lastModified = state == null ? null : state.lastModified();

            MonthFetchResult month = chessComClient.fetchMonth(archiveUrl, etag, lastModified);
            if (month.notModified()) {
                syncStateRepository.markChecked(userId, archiveUrl);
                continue;
            }

            for (ChessComGame game : month.games()) {
                if (isWantedGame(game)) {
                    importAndCount(userId, username, game, addedGameIds);
                }
            }
            // Saved only after the month's games are in, so a failed import fetches the month again.
            syncStateRepository.saveFetched(userId, archiveUrl, month.etag(), month.lastModified());
        }
    }

    // Index in `archiveUrls` (oldest first) of the newest archive we have a sync_state row for,
    // or -1 when there is none.
    private static int findNewestFetchedArchive(List<String> archiveUrls, Map<String, SyncState> statesByUrl) {
        for (int archiveIndex = archiveUrls.size() - 1; archiveIndex >= 0; archiveIndex--) {
            if (statesByUrl.containsKey(archiveUrls.get(archiveIndex))) {
                return archiveIndex;
            }
        }
        return -1;
    }

    private void importAndCount(long userId, String username, ChessComGame game, List<Long> addedGameIds) {
        Optional<Long> addedGameId = gameImporter.importGame(userId, username, game);
        SyncStatus current = status.get();
        if (addedGameId.isPresent()) {
            addedGameIds.add(addedGameId.get());
            status.set(current.withCounts(current.gamesAdded() + 1, current.gamesSkipped()));
        } else {
            status.set(current.withCounts(current.gamesAdded(), current.gamesSkipped() + 1));
        }
    }

    // Without Stockfish the games simply stay "not_analyzed"; the user can queue them later.
    // A problem here must not turn a good import into a failed one, so errors are only logged.
    private void queueForAnalysis(List<Long> addedGameIds) {
        if (!autoAnalyze || addedGameIds.isEmpty()) {
            return;
        }
        try {
            if (!analysisService.isEngineAvailable()) {
                log.info("Stockfish is not available: {} new games were not queued for analysis",
                        addedGameIds.size());
                return;
            }
            int queuedCount = analysisService.queueGames(addedGameIds);
            log.info("Queued {} new games for analysis", queuedCount);
        } catch (RuntimeException e) {
            log.error("Could not queue the new games for analysis", e);
        }
    }

    // Only the configured kind of game is imported (standard chess, 10 minutes, in this slice).
    private boolean isWantedGame(ChessComGame game) {
        return wantedRules.equals(game.rules()) && wantedTimeControl.equals(game.timeControl());
    }
}
