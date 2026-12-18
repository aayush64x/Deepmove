package app.deepmove.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import app.deepmove.importer.ChessComUnavailableException;

// Turns our exceptions into the error bodies described in the API contracts.
@RestControllerAdvice
public class ApiErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiErrorHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(ApiException e) {
        return ResponseEntity.status(e.getStatus())
                .body(new ErrorResponse(e.getCode(), e.getMessage()));
    }

    @ExceptionHandler(ChessComUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleChessComUnavailable(ChessComUnavailableException e) {
        // Log the cause: the user only sees a generic message.
        log.warn("Chess.com unavailable: {}", e.getMessage(), e.getCause());
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(new ErrorResponse("chesscom_unavailable", ChessComUnavailableException.USER_MESSAGE));
    }
}
