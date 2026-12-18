package app.deepmove.engine;

import java.util.List;

// One "info" line with a score, as the engine printed it.
// The score is from the point of view of the SIDE TO MOVE (that is what UCI engines send).
// Exactly one of cp and mate is set. `pv` is the principal variation in UCI notation (may be empty).
public record UciInfo(int depth, Integer cp, Integer mate, List<String> pv) {
}
