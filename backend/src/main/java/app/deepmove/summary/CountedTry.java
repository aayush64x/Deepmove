package app.deepmove.summary;

import java.time.Instant;

// A practice try that counts for accuracy: the first try of a day on a position.
public record CountedTry(Instant triedAt, boolean correct) {
}
