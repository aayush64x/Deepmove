package app.deepmove.practice;

// What a check needs to know about one practice position. `winBefore` is the stored win % of the
// position before, from the player's point of view (the number the game review shows).
// `pvSan` is the stored principal variation in SAN, separated by spaces; it starts with the best move.
record PracticeTarget(String fenBefore, boolean playerIsWhite, double winBefore, String bestUci, String pvSan) {
}
