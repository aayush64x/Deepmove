package app.deepmove.importer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

// Checks the HTTP handling without the network: MockRestServiceServer answers instead of Chess.com.
class ChessComClientTest {

    private MockRestServiceServer server;
    private ChessComClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.chess.com/pub");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new ChessComClient(builder.build());
    }

    @Test
    void findsPlayerUsingLowercaseNameInUrl() {
        server.expect(requestTo("https://api.chess.com/pub/player/hikaru"))
                .andRespond(withSuccess("{\"username\": \"Hikaru\", \"player_id\": 15448422}",
                        MediaType.APPLICATION_JSON));

        Optional<ChessComPlayer> player = client.findPlayer("HiKaRu");

        assertThat(player).contains(new ChessComPlayer("Hikaru"));
        server.verify();
    }

    @Test
    void returnsEmptyWhenChessComAnswers404() {
        server.expect(requestTo("https://api.chess.com/pub/player/nobody123"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(client.findPlayer("nobody123")).isEmpty();
    }

    @Test
    void throwsUnavailableOnServerError() {
        server.expect(requestTo("https://api.chess.com/pub/player/hikaru"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> client.findPlayer("hikaru"))
                .isInstanceOf(ChessComUnavailableException.class);
    }

    @Test
    void readsArchiveUrls() throws IOException {
        server.expect(requestTo("https://api.chess.com/pub/player/deepmovetester/games/archives"))
                .andRespond(withSuccess(fixture("/chesscom/archives.json"), MediaType.APPLICATION_JSON));

        List<String> urls = client.getArchiveUrls("DeepmoveTester");

        assertThat(urls).containsExactly(ChessComFixtures.OLDER_ARCHIVE, ChessComFixtures.NEWEST_ARCHIVE);
    }

    @Test
    void readsMonthGamesIgnoringUnknownFields() throws IOException {
        server.expect(requestTo(ChessComFixtures.NEWEST_ARCHIVE))
                .andRespond(withSuccess(fixture("/chesscom/month-2026-12.json"), MediaType.APPLICATION_JSON));

        MonthFetchResult result = client.fetchMonth(ChessComFixtures.NEWEST_ARCHIVE, null, null);

        assertThat(result.notModified()).isFalse();
        List<ChessComGame> games = result.games();

        assertThat(games).hasSize(4);
        ChessComGame first = games.get(0);
        assertThat(first.uuid()).isEqualTo("5f1c0a2e-d93b-11f1-9c11-6cfe544c0428");
        assertThat(first.timeControl()).isEqualTo("600");
        assertThat(first.timeClass()).isEqualTo("rapid");
        assertThat(first.rules()).isEqualTo("chess");
        assertThat(first.endTime()).isEqualTo(1797273221L);
        assertThat(first.rated()).isTrue();
        assertThat(first.white()).isEqualTo(new ChessComGamePlayer("DeepmoveTester", 812, "win"));
        assertThat(first.black().result()).isEqualTo("checkmated");
        assertThat(first.pgn()).contains("[ECOUrl ");
    }

    @Test
    void monthServerErrorThrowsUnavailable() {
        server.expect(requestTo(ChessComFixtures.NEWEST_ARCHIVE))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        assertThatThrownBy(() -> client.fetchMonth(ChessComFixtures.NEWEST_ARCHIVE, null, null))
                .isInstanceOf(ChessComUnavailableException.class);
    }

    @Test
    void monthFetchWithoutStoredHeadersSendsNoConditionalHeaders() throws IOException {
        server.expect(requestTo(ChessComFixtures.NEWEST_ARCHIVE))
                .andExpect(headerDoesNotExist(HttpHeaders.IF_NONE_MATCH))
                .andExpect(headerDoesNotExist(HttpHeaders.IF_MODIFIED_SINCE))
                .andRespond(withSuccess(fixture("/chesscom/month-2026-12.json"), MediaType.APPLICATION_JSON));

        client.fetchMonth(ChessComFixtures.NEWEST_ARCHIVE, null, null);

        server.verify();
    }

    @Test
    void monthFetchReturnsTheNewHeaders() throws IOException {
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.set(HttpHeaders.ETAG, "\"abc123\"");
        responseHeaders.set(HttpHeaders.LAST_MODIFIED, "Thu, 17 Dec 2026 18:45:00 GMT");
        server.expect(requestTo(ChessComFixtures.NEWEST_ARCHIVE))
                .andRespond(withSuccess(fixture("/chesscom/month-2026-12.json"), MediaType.APPLICATION_JSON)
                        .headers(responseHeaders));

        MonthFetchResult result = client.fetchMonth(ChessComFixtures.NEWEST_ARCHIVE, null, null);

        assertThat(result.notModified()).isFalse();
        assertThat(result.games()).hasSize(4);
        assertThat(result.etag()).isEqualTo("\"abc123\"");
        assertThat(result.lastModified()).isEqualTo("Thu, 17 Dec 2026 18:45:00 GMT");
    }

    @Test
    void monthFetchSendsStoredHeadersAndUnderstands304() {
        server.expect(requestTo(ChessComFixtures.NEWEST_ARCHIVE))
                .andExpect(header(HttpHeaders.IF_NONE_MATCH, "\"abc123\""))
                .andExpect(header(HttpHeaders.IF_MODIFIED_SINCE, "Thu, 17 Dec 2026 18:45:00 GMT"))
                .andRespond(withStatus(HttpStatus.NOT_MODIFIED));

        MonthFetchResult result = client.fetchMonth(
                ChessComFixtures.NEWEST_ARCHIVE, "\"abc123\"", "Thu, 17 Dec 2026 18:45:00 GMT");

        assertThat(result.notModified()).isTrue();
        assertThat(result.games()).isEmpty();
        server.verify();
    }

    private static String fixture(String path) throws IOException {
        return new String(ChessComClientTest.class.getResourceAsStream(path).readAllBytes(), StandardCharsets.UTF_8);
    }
}
