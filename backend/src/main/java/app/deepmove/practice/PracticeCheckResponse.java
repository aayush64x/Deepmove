package app.deepmove.practice;

import java.util.List;

// Answer of POST /api/practice/check. `result` is "best", "good" or "miss".
public record PracticeCheckResponse(
        String result,
        String yourSan,
        String bestSan,
        String bestUci,
        List<String> bestLine,
        double winLoss) {
}
