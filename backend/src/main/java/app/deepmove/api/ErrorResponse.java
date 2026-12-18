package app.deepmove.api;

// Every API error has the same shape: a fixed code for programs, and a message the UI can show as is.
public record ErrorResponse(String error, String message) {
}
