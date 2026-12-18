package app.deepmove.analysis;

// A claimed row of `analysis_jobs`. `attempts` already counts the current attempt.
public record AnalysisJob(long id, long gameId, int attempts) {
}
