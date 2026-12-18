package app.deepmove.importer;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static app.deepmove.importer.SyncServiceTest.copyWithUuid;
import static app.deepmove.importer.SyncServiceTest.fullMonth;
import static app.deepmove.importer.SyncServiceTest.waitUntilFinished;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// The "incremental" sync mode (docs/contracts/slice-3.md), with Chess.com replaced by a mock.
// The HTTP side of conditional requests (headers sent, 304 read) is tested in ChessComClientTest.
@SpringBootTest
class IncrementalSyncTest {

    private static final String JANUARY_ARCHIVE = "https://api.chess.com/pub/player/deepmovetester/games/2027/01";
    private static final String DECEMBER_ETAG = "\"december-v1\"";
    private static final String DECEMBER_LAST_MODIFIED = "Thu, 17 Dec 2026 18:45:00 GMT";
    private static final String WHITE_WIN_UUID = "5f1c0a2e-d93b-11f1-9c11-6cfe544c0428";

    @Autowired
    private SyncService syncService;

    @Autowired
    private SyncStateRepository syncStateRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private ChessComClient chessComClient;

    private long userId;

    @BeforeEach
    void setUp() {
        // Deleting the user also deletes its sync_state rows (ON DELETE CASCADE).
        jdbcTemplate.update("DELETE FROM games");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('deepmovetester')");
        userId = jdbcTemplate.queryForObject("SELECT id FROM users", Long.class);

        when(chessComClient.getArchiveUrls(anyString())).thenReturn(ChessComFixtures.archiveUrls());
        // Full downloads, as the first run (which works like latest20) asks for them.
        when(chessComClient.fetchMonth(ChessComFixtures.NEWEST_ARCHIVE, null, null))
                .thenReturn(new MonthFetchResult(false, ChessComFixtures.december2026Games(),
                        DECEMBER_ETAG, DECEMBER_LAST_MODIFIED));
        when(chessComClient.fetchMonth(ChessComFixtures.OLDER_ARCHIVE, null, null))
                .thenReturn(new MonthFetchResult(false, List.of(), "\"november-v1\"", null));
        // Asked again with the stored headers, December has not changed.
        when(chessComClient.fetchMonth(ChessComFixtures.NEWEST_ARCHIVE, DECEMBER_ETAG, DECEMBER_LAST_MODIFIED))
                .thenReturn(MonthFetchResult.notModifiedResult());
    }

    @Test
    void firstRunWorksLikeLatest20AndStoresTheHeaders() throws Exception {
        SyncStatus status = runIncrementalAndWait();

        assertThat(status.error()).isNull();
        assertThat(status.gamesAdded()).isEqualTo(2);
        // Only 2 matching games in December, so like latest20 it went on to November.
        verify(chessComClient).fetchMonth(ChessComFixtures.OLDER_ARCHIVE, null, null);

        var december = syncStateRepository.findByArchiveUrl(userId).get(ChessComFixtures.NEWEST_ARCHIVE);
        assertThat(december.etag()).isEqualTo(DECEMBER_ETAG);
        assertThat(december.lastModified()).isEqualTo(DECEMBER_LAST_MODIFIED);
        assertThat(syncStateRepository.findByArchiveUrl(userId)).hasSize(2);
    }

    @Test
    void secondRunWith304AddsNothingAndLeavesOlderMonthsAlone() throws Exception {
        runIncrementalAndWait();
        SyncStatus second = runIncrementalAndWait();

        assertThat(second.error()).isNull();
        assertThat(second.gamesAdded()).isEqualTo(0);
        assertThat(second.gamesSkipped()).isEqualTo(0);
        // The stored ETag and Last-Modified were sent back.
        verify(chessComClient).fetchMonth(ChessComFixtures.NEWEST_ARCHIVE, DECEMBER_ETAG, DECEMBER_LAST_MODIFIED);
        // November was fetched by the first run only.
        verify(chessComClient, times(1)).fetchMonth(eq(ChessComFixtures.OLDER_ARCHIVE), any(), any());
        // A 304 keeps the stored headers.
        var december = syncStateRepository.findByArchiveUrl(userId).get(ChessComFixtures.NEWEST_ARCHIVE);
        assertThat(december.etag()).isEqualTo(DECEMBER_ETAG);
    }

    @Test
    void newMonthIsImportedFullyWithoutTheTwentyGameLimit() throws Exception {
        syncStateRepository.saveFetched(userId, ChessComFixtures.NEWEST_ARCHIVE, DECEMBER_ETAG, DECEMBER_LAST_MODIFIED);
        List<String> archives = new ArrayList<>(ChessComFixtures.archiveUrls());
        archives.add(JANUARY_ARCHIVE);
        when(chessComClient.getArchiveUrls(anyString())).thenReturn(archives);

        ChessComGame template = ChessComFixtures.gameWithUuid(WHITE_WIN_UUID);
        List<ChessComGame> januaryGames = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            januaryGames.add(copyWithUuid(template, "january-" + i, template.endTime() + i));
        }
        when(chessComClient.fetchMonth(JANUARY_ARCHIVE, null, null))
                .thenReturn(new MonthFetchResult(false, januaryGames, "\"january-v1\"", null));

        SyncStatus status = runIncrementalAndWait();

        assertThat(status.error()).isNull();
        assertThat(status.gamesAdded()).isEqualTo(25);
        Integer gameCount = jdbcTemplate.queryForObject("SELECT count(*) FROM games", Integer.class);
        assertThat(gameCount).isEqualTo(25);
        verify(chessComClient, never()).fetchMonth(eq(ChessComFixtures.OLDER_ARCHIVE), any(), any());
        assertThat(syncStateRepository.findByArchiveUrl(userId).get(JANUARY_ARCHIVE).etag())
                .isEqualTo("\"january-v1\"");
    }

    @Test
    void changedMonthAddsOnlyTheNewGames() throws Exception {
        runIncrementalAndWait();
        ChessComGame template = ChessComFixtures.gameWithUuid(WHITE_WIN_UUID);
        List<ChessComGame> decemberLater = new ArrayList<>(ChessComFixtures.december2026Games());
        decemberLater.add(copyWithUuid(template, "december-new", template.endTime() + 86400));
        when(chessComClient.fetchMonth(ChessComFixtures.NEWEST_ARCHIVE, DECEMBER_ETAG, DECEMBER_LAST_MODIFIED))
                .thenReturn(new MonthFetchResult(false, decemberLater, "\"december-v2\"", null));

        SyncStatus second = runIncrementalAndWait();

        assertThat(second.gamesAdded()).isEqualTo(1);
        assertThat(second.gamesSkipped()).isEqualTo(2);
        var december = syncStateRepository.findByArchiveUrl(userId).get(ChessComFixtures.NEWEST_ARCHIVE);
        assertThat(december.etag()).isEqualTo("\"december-v2\"");
        assertThat(december.lastModified()).isNull();
    }

    private SyncStatus runIncrementalAndWait() throws InterruptedException {
        syncService.startImport(SyncMode.INCREMENTAL);
        return waitUntilFinished(syncService);
    }
}
