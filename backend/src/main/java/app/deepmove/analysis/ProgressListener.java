package app.deepmove.analysis;

// Told by GameAnalyzer after each position, so the status endpoint can show how far a game is.
public interface ProgressListener {

    void update(int pliesDone, int pliesTotal);
}
