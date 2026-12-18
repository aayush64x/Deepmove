package app.deepmove.importer;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Runs real imports into the local Postgres, with Chess.com replaced by the recorded fixtures.
@SpringBootTest
class SyncServiceTest {

    private static final String WHITE_WIN_UUID = "5f1c0a2e-d93b-11f1-9c11-6cfe544c0428";
    private static final String BLACK_WIN_UUID = "b2e85c16-db96-11f1-b044-6cfe544c0428";

    @Autowired
    private SyncService syncService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private ChessComClient chessComClient;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM moves");
        jdbcTemplate.update("DELETE FROM games");
        jdbcTemplate.update("DELETE FROM users");
        // Lowercase on purpose: the fixtures spell it "DeepmoveTester".
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('deepmovetester')");

        when(chessComClient.getArchiveUrls(anyString())).thenReturn(ChessComFixtures.archiveUrls());
        when(chessComClient.fetchMonth(ChessComFixtures.NEWEST_ARCHIVE, null, null))
                .thenReturn(fullMonth(ChessComFixtures.december2026Games()));
        when(chessComClient.fetchMonth(ChessComFixtures.OLDER_ARCHIVE, null, null)).thenReturn(fullMonth(List.of()));
    }

    @Test
    void importsOnlyStandardTenMinuteGames() throws Exception {
        SyncStatus status = runImportAndWait();

        assertThat(status.error()).isNull();
        assertThat(status.gamesAdded()).isEqualTo(2);
        assertThat(status.gamesSkipped()).isEqualTo(0);
        assertThat(status.startedAt()).isNotNull();
        assertThat(status.finishedAt()).isNotNull();

        List<String> importedIds = jdbcTemplate.queryForList(
                "SELECT source_game_id FROM games ORDER BY played_at", String.class);
        assertThat(importedIds).containsExactly(WHITE_WIN_UUID, BLACK_WIN_UUID);

        Integer moveCount = jdbcTemplate.queryForObject("SELECT count(*) FROM moves", Integer.class);
        assertThat(moveCount).isEqualTo(13 + 24);

        Object lastSyncedAt = jdbcTemplate.queryForObject("SELECT last_synced_at FROM users", Object.class);
        assertThat(lastSyncedAt).isNotNull();
    }

    @Test
    void storesGameFromThePlayersSide() throws Exception {
        runImportAndWait();

        var whiteGame = jdbcTemplate.queryForMap("SELECT * FROM games WHERE source_game_id = ?", WHITE_WIN_UUID);
        assertThat(whiteGame.get("player_color")).isEqualTo("white");
        assertThat(whiteGame.get("player_result")).isEqualTo("win");
        assertThat(whiteGame.get("result_reason")).isEqualTo("checkmated");
        assertThat(whiteGame.get("eco")).isEqualTo("C41");
        assertThat(whiteGame.get("opening_name")).isEqualTo("Philidor Defense 3.Bc4");
        assertThat(whiteGame.get("opening_family")).isEqualTo("Philidor Defense");
        assertThat(whiteGame.get("ply_count")).isEqualTo(13);

        var blackGame = jdbcTemplate.queryForMap("SELECT * FROM games WHERE source_game_id = ?", BLACK_WIN_UUID);
        assertThat(blackGame.get("player_color")).isEqualTo("black");
        assertThat(blackGame.get("player_result")).isEqualTo("win");
        assertThat(blackGame.get("result_reason")).isEqualTo("resigned");
        assertThat(blackGame.get("analysis_status")).isEqualTo("not_analyzed");
    }

    @Test
    void runningTwiceAddsNothingTheSecondTime() throws Exception {
        runImportAndWait();
        SyncStatus second = runImportAndWait();

        assertThat(second.gamesAdded()).isEqualTo(0);
        assertThat(second.gamesSkipped()).isEqualTo(2);
        Integer gameCount = jdbcTemplate.queryForObject("SELECT count(*) FROM games", Integer.class);
        assertThat(gameCount).isEqualTo(2);
    }

    @Test
    void stopsAfterTwentyMatchingGames() throws Exception {
        // 25 copies of a standard 600 game, oldest first like a real archive.
        ChessComGame template = ChessComFixtures.gameWithUuid(WHITE_WIN_UUID);
        List<ChessComGame> games = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            games.add(copyWithUuid(template, "copy-" + i, template.endTime() + i));
        }
        when(chessComClient.fetchMonth(ChessComFixtures.NEWEST_ARCHIVE, null, null)).thenReturn(fullMonth(games));

        SyncStatus status = runImportAndWait();

        assertThat(status.gamesAdded()).isEqualTo(20);
        List<String> importedIds = jdbcTemplate.queryForList("SELECT source_game_id FROM games", String.class);
        // The 5 oldest copies are never reached.
        assertThat(importedIds).doesNotContain("copy-0", "copy-1", "copy-2", "copy-3", "copy-4");
        verify(chessComClient, never()).fetchMonth(eq(ChessComFixtures.OLDER_ARCHIVE), any(), any());
    }

    @Test
    void gameWithBrokenPgnIsSkipped() throws Exception {
        ChessComGame good = ChessComFixtures.gameWithUuid(WHITE_WIN_UUID);
        ChessComGame broken = new ChessComGame(good.url(), "1. e4 e5 2. Ke3 Ke6 3. Qh8 *", good.timeControl(),
                good.endTime() + 60, good.rated(), "broken-game", good.timeClass(), good.rules(),
                good.white(), good.black());
        when(chessComClient.fetchMonth(ChessComFixtures.NEWEST_ARCHIVE, null, null))
                .thenReturn(fullMonth(List.of(good, broken)));

        SyncStatus status = runImportAndWait();

        assertThat(status.error()).isNull();
        assertThat(status.gamesAdded()).isEqualTo(1);
        assertThat(status.gamesSkipped()).isEqualTo(1);
    }

    @Test
    void chessComFailureIsReportedInStatus() throws Exception {
        when(chessComClient.getArchiveUrls(anyString()))
                .thenThrow(new ChessComUnavailableException("test failure", null));

        SyncStatus status = runImportAndWait();

        assertThat(status.running()).isFalse();
        assertThat(status.error()).isEqualTo("Could not reach Chess.com. Try again.");
        Object lastSyncedAt = jdbcTemplate.queryForObject("SELECT last_synced_at FROM users", Object.class);
        assertThat(lastSyncedAt).isNull();
    }

    private SyncStatus runImportAndWait() throws InterruptedException {
        syncService.startImport(SyncMode.LATEST_20);
        return waitUntilFinished(syncService);
    }

    // The import runs on a background thread, so poll until it is done.
    static SyncStatus waitUntilFinished(SyncService syncService) throws InterruptedException {
        for (int attempt = 0; attempt < 200; attempt++) {
            SyncStatus status = syncService.getStatus();
            if (!status.running()) {
                return status;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Import did not finish within 10 seconds");
    }

    // A 200 answer without ETag or Last-Modified headers.
    static MonthFetchResult fullMonth(List<ChessComGame> games) {
        return new MonthFetchResult(false, games, null, null);
    }

    static ChessComGame copyWithUuid(ChessComGame game, String uuid, long endTime) {
        return new ChessComGame(game.url(), game.pgn(), game.timeControl(), endTime, game.rated(), uuid,
                game.timeClass(), game.rules(), game.white(), game.black());
    }
}
