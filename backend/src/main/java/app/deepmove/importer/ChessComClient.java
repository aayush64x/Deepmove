package app.deepmove.importer;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

// Talks to the public Chess.com API (https://www.chess.com/news/view/published-data-api).
@Component
public class ChessComClient {

    private final RestClient restClient;

    @Autowired
    public ChessComClient(
            @Value("${deepmove.chesscom.base-url}") String baseUrl,
            @Value("${deepmove.chesscom.user-agent}") String userAgent) {
        this(RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .requestFactory(requestFactoryWithTimeouts())
                .build());
    }

    // Lets tests pass in a RestClient bound to a mock server.
    ChessComClient(RestClient restClient) {
        this.restClient = restClient;
    }

    // Returns empty when Chess.com has no player with this name.
    public Optional<ChessComPlayer> findPlayer(String username) {
        // Chess.com player URLs use lowercase names.
        String lowercaseUsername = username.toLowerCase(Locale.ROOT);
        try {
            ChessComPlayer player = restClient.get()
                    .uri("/player/{username}", lowercaseUsername)
                    .retrieve()
                    .body(ChessComPlayer.class);
            if (player == null || player.username() == null) {
                throw new ChessComUnavailableException("Chess.com sent an empty player response", null);
            }
            return Optional.of(player);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            throw new ChessComUnavailableException("Chess.com request failed for " + lowercaseUsername, e);
        }
    }

    // Returns the URLs of the player's monthly game archives, oldest month first.
    public List<String> getArchiveUrls(String username) {
        String lowercaseUsername = username.toLowerCase(Locale.ROOT);
        try {
            ChessComArchives archives = restClient.get()
                    .uri("/player/{username}/games/archives", lowercaseUsername)
                    .retrieve()
                    .body(ChessComArchives.class);
            if (archives == null || archives.archives() == null) {
                return new ArrayList<>();
            }
            return archives.archives();
        } catch (RestClientException e) {
            throw new ChessComUnavailableException("Chess.com archive list failed for " + lowercaseUsername, e);
        }
    }

    // Fetches the games of one month, in the order they were played.
    // `archiveUrl` is one of the full URLs returned by getArchiveUrls.
    //
    // `etag` and `lastModified` are the headers Chess.com sent the last time we fetched this month
    // (null when unknown). When given they are sent back as If-None-Match / If-Modified-Since, and
    // Chess.com answers 304 Not Modified if the month has not changed since.
    public MonthFetchResult fetchMonth(String archiveUrl, String etag, String lastModified) {
        try {
            ResponseEntity<ChessComMonth> response = restClient.get()
                    .uri(URI.create(archiveUrl))
                    .headers(headers -> addConditionalHeaders(headers, etag, lastModified))
                    .retrieve()
                    .toEntity(ChessComMonth.class);

            if (response.getStatusCode().value() == HttpStatus.NOT_MODIFIED.value()) {
                return MonthFetchResult.notModifiedResult();
            }

            List<ChessComGame> games = new ArrayList<>();
            ChessComMonth month = response.getBody();
            if (month != null && month.games() != null) {
                games = month.games();
            }
            HttpHeaders responseHeaders = response.getHeaders();
            return new MonthFetchResult(false, games,
                    responseHeaders.getFirst(HttpHeaders.ETAG),
                    responseHeaders.getFirst(HttpHeaders.LAST_MODIFIED));
        } catch (RestClientException e) {
            throw new ChessComUnavailableException("Chess.com archive failed: " + archiveUrl, e);
        }
    }

    // The header values are sent back exactly as Chess.com sent them.
    private static void addConditionalHeaders(HttpHeaders headers, String etag, String lastModified) {
        if (etag != null) {
            headers.set(HttpHeaders.IF_NONE_MATCH, etag);
        }
        if (lastModified != null) {
            headers.set(HttpHeaders.IF_MODIFIED_SINCE, lastModified);
        }
    }

    // Short timeouts so a slow Chess.com does not leave the UI waiting for long.
    private static SimpleClientHttpRequestFactory requestFactoryWithTimeouts() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        return requestFactory;
    }
}
