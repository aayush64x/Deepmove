package app.deepmove.api;

import org.springframework.http.HttpStatus;

// An error we expect and want to show to the user, with the HTTP status and code from the API contract.
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    // Used by every endpoint that takes a game id.
    public static ApiException gameNotFound(long gameId) {
        return new ApiException(HttpStatus.NOT_FOUND, "game_not_found", "Game " + gameId + " does not exist.");
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
