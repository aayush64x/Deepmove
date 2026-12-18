package app.deepmove.game;

// How many of the player's own moves got each bad label. Opponent moves are not counted.
public record PlayerMistakes(int inaccuracies, int mistakes, int blunders) {
}
