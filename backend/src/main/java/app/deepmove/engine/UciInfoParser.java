package app.deepmove.engine;

import java.util.ArrayList;
import java.util.List;

// Reads the lines a UCI engine prints. No process here, so it is easy to test with recorded output.
public final class UciInfoParser {

    private UciInfoParser() {
    }

    // Returns the score of an "info ... score ..." line, or null for every other line.
    //
    // Lines we skip on purpose:
    // - "info string ..." and info lines without a score (currmove, nodes, ...).
    // - scores marked "lowerbound" or "upperbound": the engine is still searching that depth
    //   and the number is only a bound, not an evaluation.
    // - lines for a second or later "multipv": we only want the best line.
    public static UciInfo parseInfo(String line) {
        if (line == null || !line.startsWith("info ")) {
            return null;
        }
        String[] tokens = line.trim().split("\\s+");

        int depth = 0;
        Integer cp = null;
        Integer mate = null;
        List<String> pv = new ArrayList<>();

        int index = 1;
        while (index < tokens.length) {
            String token = tokens[index];
            switch (token) {
                case "string":
                    // The rest of the line is free text.
                    return null;
                case "depth":
                    depth = Integer.parseInt(tokens[index + 1]);
                    index += 2;
                    break;
                case "multipv":
                    if (Integer.parseInt(tokens[index + 1]) != 1) {
                        return null;
                    }
                    index += 2;
                    break;
                case "score":
                    String kind = tokens[index + 1];
                    int value = Integer.parseInt(tokens[index + 2]);
                    if (kind.equals("cp")) {
                        cp = value;
                    } else if (kind.equals("mate")) {
                        mate = value;
                    }
                    index += 3;
                    break;
                case "lowerbound":
                case "upperbound":
                    return null;
                case "pv":
                    // "pv" is always last: everything after it is the move list.
                    for (int moveIndex = index + 1; moveIndex < tokens.length; moveIndex++) {
                        pv.add(tokens[moveIndex]);
                    }
                    index = tokens.length;
                    break;
                default:
                    index++;
            }
        }

        if (cp == null && mate == null) {
            return null;
        }
        return new UciInfo(depth, cp, mate, pv);
    }

    // "bestmove e2e4 ponder e7e5" -> "e2e4". "bestmove (none)" (no legal move) -> null.
    public static String parseBestMove(String line) {
        String[] tokens = line.trim().split("\\s+");
        if (tokens.length < 2 || tokens[1].equals("(none)")) {
            return null;
        }
        return tokens[1];
    }

    // "id name Stockfish 17.1" -> "Stockfish 17.1". Returns null for other lines.
    public static String parseEngineName(String line) {
        String prefix = "id name ";
        if (line == null || !line.startsWith(prefix)) {
            return null;
        }
        return line.substring(prefix.length()).trim();
    }
}
