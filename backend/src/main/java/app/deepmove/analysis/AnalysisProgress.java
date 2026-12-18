package app.deepmove.analysis;

// How far the analysis of one running game is. Kept in memory only (see AnalysisWorker).
// `pliesDone` counts the positions after ply 1..N that have an eval; the start position is not counted.
public record AnalysisProgress(long gameId, int pliesDone, int pliesTotal) {
}
