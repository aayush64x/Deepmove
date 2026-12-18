package app.deepmove.importer;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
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

    // Short timeouts so a slow Chess.com does not leave the UI waiting for long.
    private static SimpleClientHttpRequestFactory requestFactoryWithTimeouts() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        return requestFactory;
    }
}
