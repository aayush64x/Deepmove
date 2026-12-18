package app.deepmove.importer;

// Thrown when Chess.com cannot be reached or answers with an unexpected error.
public class ChessComUnavailableException extends RuntimeException {

    // What the user sees; the details stay in the backend log.
    public static final String USER_MESSAGE = "Could not reach Chess.com. Try again.";

    public ChessComUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
