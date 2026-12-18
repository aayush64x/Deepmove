package app.deepmove.game;

import java.util.List;

// Optional filters of the games list (docs/contracts/openings.md); null or empty means "any".
// `moves` are the game's first moves in SAN.
public record GameFilter(String color, List<String> moves, String openingFamily) {
}
