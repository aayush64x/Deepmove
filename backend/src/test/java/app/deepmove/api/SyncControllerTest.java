package app.deepmove.api;

import java.util.List;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import app.deepmove.importer.ChessComClient;
import app.deepmove.importer.SyncService;
import app.deepmove.importer.SyncStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SyncControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SyncService syncService;

    @MockitoBean
    private ChessComClient chessComClient;

    @BeforeEach
    void emptyTables() {
        jdbcTemplate.update("DELETE FROM moves");
        jdbcTemplate.update("DELETE FROM games");
        jdbcTemplate.update("DELETE FROM users");
    }

    @Test
    void syncWithoutUsernameIsRejected() throws Exception {
        mockMvc.perform(startSync())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("username_required"))
                .andExpect(jsonPath("$.message").value("Set your Chess.com username first."));
    }

    @Test
    void syncStartsAndStatusShowsTheResult() throws Exception {
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('DeepmoveTester')");
        when(chessComClient.getArchiveUrls(anyString())).thenReturn(List.of());

        mockMvc.perform(startSync())
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.running").value(true))
                .andExpect(jsonPath("$.gamesAdded").value(0));
        waitUntilFinished();

        mockMvc.perform(get("/api/sync/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.running").value(false))
                .andExpect(jsonPath("$.gamesAdded").value(0))
                .andExpect(jsonPath("$.gamesSkipped").value(0))
                .andExpect(jsonPath("$.startedAt").isString())
                .andExpect(jsonPath("$.finishedAt").isString());
    }

    @Test
    void incrementalModeIsAccepted() throws Exception {
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('DeepmoveTester')");
        when(chessComClient.getArchiveUrls(anyString())).thenReturn(List.of());

        mockMvc.perform(post("/api/sync").contentType(MediaType.APPLICATION_JSON).content("{\"mode\": \"incremental\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.running").value(true));
        waitUntilFinished();
    }

    @Test
    void unknownModeIsRejected() throws Exception {
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('DeepmoveTester')");

        mockMvc.perform(post("/api/sync").contentType(MediaType.APPLICATION_JSON).content("{\"mode\": \"everything\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_mode"));
    }

    @Test
    void secondSyncWhileRunningIsRejected() throws Exception {
        jdbcTemplate.update("INSERT INTO users (chesscom_username) VALUES ('DeepmoveTester')");
        // Keep the first import busy until the test lets it go.
        CountDownLatch release = new CountDownLatch(1);
        when(chessComClient.getArchiveUrls(anyString())).thenAnswer(invocation -> {
            release.await();
            return List.of();
        });

        try {
            mockMvc.perform(startSync()).andExpect(status().isAccepted());
            mockMvc.perform(startSync())
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error").value("sync_running"))
                    .andExpect(jsonPath("$.message").value("An import is already running."));
        } finally {
            release.countDown();
            waitUntilFinished();
        }
    }

    private void waitUntilFinished() throws InterruptedException {
        for (int attempt = 0; attempt < 200; attempt++) {
            SyncStatus status = syncService.getStatus();
            if (!status.running()) {
                assertThat(status.finishedAt()).isNotNull();
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Import did not finish within 10 seconds");
    }

    private static RequestBuilder startSync() {
        return post("/api/sync").contentType(MediaType.APPLICATION_JSON).content("{\"mode\": \"latest20\"}");
    }
}
