package app.deepmove.openings;

// One of the first 20 plies of a game. `winLoss` (mover's point of view) and `bestUciBefore` (the
// engine's best move in the position before this ply) come from the game's current analysis, or are
// null when there is none.
record OpeningPly(String color, String san, String uci, String fenAfter, Double winLoss, String bestUciBefore) {
}
