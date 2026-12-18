package app.deepmove.practice;

// Body of POST /api/practice/check. `uci` like "g1f3"; promotions end with the piece letter ("e7e8q").
public record PracticeCheckRequest(long gameId, int ply, String uci) {
}
