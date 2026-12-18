package app.deepmove.summary;

// Wins, losses and draws over every imported game. (Not called "Record": that is a Java class name.)
public record WinLossRecord(int wins, int losses, int draws) {
}
