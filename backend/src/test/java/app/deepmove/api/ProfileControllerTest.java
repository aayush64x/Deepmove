package app.deepmove.api;

import java.util.Optional;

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
import app.deepmove.importer.ChessComPlayer;
import app.deepmove.importer.ChessComUnavailableException;

import static org.hamcrest.Matchers.nullValue;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Runs against the local Postgres. Chess.com is replaced by a Mockito mock.
@SpringBootTest
@AutoConfigureMockMvc
class ProfileControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private ChessComClient chessComClient;

    @BeforeEach
    void emptyUsersTable() {
        jdbcTemplate.update("DELETE FROM users");
    }

    @Test
    void getBeforeAnySaveReturnsNulls() throws Exception {
        mockMvc.perform(get("/api/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chesscomUsername").value(nullValue()))
                .andExpect(jsonPath("$.lastSyncedAt").value(nullValue()));
    }

    @Test
    void saveStoresTheSpellingFromChessCom() throws Exception {
        when(chessComClient.findPlayer("hikaru")).thenReturn(Optional.of(new ChessComPlayer("Hikaru")));

        mockMvc.perform(putUsername("  hikaru  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chesscomUsername").value("Hikaru"))
                .andExpect(jsonPath("$.lastSyncedAt").value(nullValue()));

        mockMvc.perform(get("/api/profile"))
                .andExpect(jsonPath("$.chesscomUsername").value("Hikaru"));
    }

    @Test
    void getBeforeAnySaveReturnsTheDefaultSettings() throws Exception {
        mockMvc.perform(get("/api/profile"))
                .andExpect(jsonPath("$.timeClasses[0]").value("rapid"))
                .andExpect(jsonPath("$.ratingGoal").value(nullValue()))
                .andExpect(jsonPath("$.timeZone").value("UTC"));
    }

    @Test
    void saveStoresTheSettings() throws Exception {
        when(chessComClient.findPlayer("hikaru")).thenReturn(Optional.of(new ChessComPlayer("Hikaru")));

        mockMvc.perform(putProfile("""
                {"chesscomUsername": "hikaru", "timeClasses": ["rapid", "blitz", "blitz"],
                 "ratingGoal": 1200, "timeZone": "Europe/Paris"}
                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timeClasses.length()").value(2))
                .andExpect(jsonPath("$.timeClasses[0]").value("blitz"))
                .andExpect(jsonPath("$.timeClasses[1]").value("rapid"))
                .andExpect(jsonPath("$.ratingGoal").value(1200))
                .andExpect(jsonPath("$.timeZone").value("Europe/Paris"));
    }

    @Test
    void anUnknownTimeZoneFallsBackToUtc() throws Exception {
        when(chessComClient.findPlayer("hikaru")).thenReturn(Optional.of(new ChessComPlayer("Hikaru")));

        mockMvc.perform(putProfile("{\"chesscomUsername\": \"hikaru\", \"timeZone\": \"Mars/Base\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timeZone").value("UTC"));
    }

    @Test
    void badSettingsAreRejected() throws Exception {
        mockMvc.perform(putProfile("{\"chesscomUsername\": \"hikaru\", \"timeClasses\": [\"chess960\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_time_classes"));
        mockMvc.perform(putProfile("{\"chesscomUsername\": \"hikaru\", \"timeClasses\": []}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_time_classes"));
        mockMvc.perform(putProfile("{\"chesscomUsername\": \"hikaru\", \"ratingGoal\": 5000}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_rating_goal"));
        verifyNoInteractions(chessComClient);
    }

    // Each username is its own player: switching keeps the old player's row (and games), and
    // switching back picks that row again instead of adding a new one.
    @Test
    void switchingUsernameKeepsEachPlayer() throws Exception {
        when(chessComClient.findPlayer("hikaru")).thenReturn(Optional.of(new ChessComPlayer("Hikaru")));
        when(chessComClient.findPlayer("magnuscarlsen")).thenReturn(Optional.of(new ChessComPlayer("MagnusCarlsen")));

        mockMvc.perform(putUsername("hikaru")).andExpect(status().isOk());
        mockMvc.perform(putUsername("magnuscarlsen")).andExpect(status().isOk());
        mockMvc.perform(get("/api/profile"))
                .andExpect(jsonPath("$.chesscomUsername").value("MagnusCarlsen"));

        mockMvc.perform(putUsername("hikaru")).andExpect(status().isOk());
        mockMvc.perform(get("/api/profile"))
                .andExpect(jsonPath("$.chesscomUsername").value("Hikaru"));
        Integer rowCount = jdbcTemplate.queryForObject("SELECT count(*) FROM users", Integer.class);
        assertThat(rowCount).isEqualTo(2);
    }

    @Test
    void blankUsernameIsRejected() throws Exception {
        mockMvc.perform(putUsername("   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("username_required"))
                .andExpect(jsonPath("$.message").value("Enter your Chess.com username."));

        verifyNoInteractions(chessComClient);
    }

    @Test
    void unknownUsernameReturnsNotFound() throws Exception {
        when(chessComClient.findPlayer("Nobody123")).thenReturn(Optional.empty());

        mockMvc.perform(putUsername("Nobody123"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("username_not_found"))
                .andExpect(jsonPath("$.message").value("No Chess.com player named Nobody123."));
    }

    @Test
    void chessComFailureReturnsBadGateway() throws Exception {
        when(chessComClient.findPlayer(anyString()))
                .thenThrow(new ChessComUnavailableException("test failure", null));

        mockMvc.perform(putUsername("hikaru"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error").value("chesscom_unavailable"))
                .andExpect(jsonPath("$.message").value("Could not reach Chess.com. Try again."));
    }

    private static RequestBuilder putUsername(String username) {
        return putProfile("{\"chesscomUsername\": \"" + username + "\"}");
    }

    private static RequestBuilder putProfile(String json) {
        return put("/api/profile").contentType(MediaType.APPLICATION_JSON).content(json);
    }
}
