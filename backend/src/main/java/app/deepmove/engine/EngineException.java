package app.deepmove.engine;

// The engine could not be started, stopped answering, or answered something we cannot use.
public class EngineException extends RuntimeException {

    public EngineException(String message) {
        super(message);
    }

    public EngineException(String message, Throwable cause) {
        super(message, cause);
    }
}
