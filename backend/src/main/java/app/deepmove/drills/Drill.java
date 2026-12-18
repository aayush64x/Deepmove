package app.deepmove.drills;

// One built-in drill position, as written in resources/drills/drills.json (docs/contracts/drills.md).
// `playerColor` ("white"/"black") is the side to move in `fen`; `goal` is "win" or "draw".
public record Drill(
        String id,
        String title,
        String category,
        String fen,
        String playerColor,
        String goal,
        String hint) {

    public static final String WIN = "win";
    public static final String DRAW = "draw";

    public boolean playerIsWhite() {
        return playerColor.equals("white");
    }
}
