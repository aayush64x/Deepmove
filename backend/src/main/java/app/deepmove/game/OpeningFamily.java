package app.deepmove.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// The broad opening a Chess.com opening name belongs to (docs/contracts/openings.md):
// "Caro Kann Defense Advance Variation" and "Caro Kann Defense 2.Nf3 d5 3.d3" are both "Caro Kann Defense".
public final class OpeningFamily {

    // A family name ends with the first of these words.
    private static final Set<String> FAMILY_ENDINGS =
            Set.of("Opening", "Defense", "Defence", "Game", "Gambit", "Attack", "System");

    private OpeningFamily() {
    }

    // Null when there is no opening name.
    public static String of(String openingName) {
        if (openingName == null || openingName.isBlank()) {
            return null;
        }
        String[] words = openingName.trim().split("\\s+");

        // 1. Up to and including the first family word.
        List<String> family = new ArrayList<>();
        for (String word : words) {
            family.add(word);
            if (FAMILY_ENDINGS.contains(word)) {
                return String.join(" ", family);
            }
        }

        // 2. Otherwise up to the first word with a digit in it (the start of the moves).
        family.clear();
        for (String word : words) {
            if (word.matches(".*\\d.*")) {
                break;
            }
            family.add(word);
        }

        // 3. Otherwise (the name starts with a move) the whole name.
        return family.isEmpty() ? String.join(" ", words) : String.join(" ", family);
    }
}
