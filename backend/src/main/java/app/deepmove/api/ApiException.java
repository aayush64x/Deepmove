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

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
