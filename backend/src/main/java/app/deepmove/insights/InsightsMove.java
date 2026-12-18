package app.deepmove.insights;

// One analyzed move of the player: the position it was played from, and the classifier's verdict.
record InsightsMove(int ply, String fenBefore, double winLoss, String label) {
}
