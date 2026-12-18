package app.deepmove.analysis;

import java.util.List;

// Body of GET /api/analysis/status.
public record AnalysisStatus(
        boolean engineAvailable,
        String engineName,
        long queued,
        long failed,
        List<AnalysisProgress> running) {
}
