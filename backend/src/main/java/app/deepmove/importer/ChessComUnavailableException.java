package app.deepmove.importer;

// Thrown when Chess.com cannot be reached or answers with an unexpected error.
public class ChessComUnavailableException extends RuntimeException {

    public ChessComUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
