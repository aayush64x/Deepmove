package app.deepmove.classification;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import app.deepmove.analysis.AnalysisRepository;
import app.deepmove.analysis.GameToAnalyze;
import app.deepmove.analysis.MoveToAnalyze;
import app.deepmove.analysis.StoredPositionEval;

// Turns stored position evals into move labels. Never runs the engine.
// Used at the end of every analysis, and by POST /api/analysis/reclassify after the rules or thresholds change.
@Service
public class Reclassifier {

    private final AnalysisRepository analysisRepository;
    private final ClassifierSettings settings;
    private final MoveClassifier classifier;

    public Reclassifier(AnalysisRepository analysisRepository, ClassifierSettings settings) {
        this.analysisRepository = analysisRepository;
        this.settings = settings;
        this.classifier = new MoveClassifier(settings);
    }

    // Relabels every analyzed game with the current settings. Returns the number of moves labelled.
    public int reclassifyAllAnalyzedGames() {
        int movesRelabelled = 0;
        for (long[] gameAndConfig : analysisRepository.findAnalyzedGames()) {
            long gameId = gameAndConfig[0];
            long configId = gameAndConfig[1];
            List<ClassifierPly> plies = buildClassifierPlies(analysisRepository.loadGame(gameId), configId);
            List<MoveClassification> classifications = classifier.classify(plies);
            analysisRepository.saveMoveAnalyses(gameId, configId, settings.version(), plies, classifications);
            movesRelabelled += classifications.size();
        }
        return movesRelabelled;
    }

    // Labels one freshly analysed game and marks it analyzed.
    public void classifyAndFinish(GameToAnalyze game, long configId) {
        List<ClassifierPly> plies = buildClassifierPlies(game, configId);
        List<MoveClassification> classifications = classifier.classify(plies);
        analysisRepository.saveMoveAnalysesAndMarkAnalyzed(
                game.gameId(), configId, settings.version(), plies, classifications);
    }

    // Move k is played from position k-1 and leads to position k.
    private List<ClassifierPly> buildClassifierPlies(GameToAnalyze game, long configId) {
        Map<Integer, StoredPositionEval> evalsByPly = new HashMap<>();
        for (StoredPositionEval positionEval : analysisRepository.findPositionEvals(game.gameId(), configId)) {
            evalsByPly.put(positionEval.ply(), positionEval);
        }

        List<ClassifierPly> plies = new ArrayList<>();
        for (MoveToAnalyze move : game.moves()) {
            StoredPositionEval before = evalsByPly.get(move.ply() - 1);
            StoredPositionEval after = evalsByPly.get(move.ply());
            if (before == null || after == null) {
                throw new IllegalStateException(
                        "Game " + game.gameId() + " has no eval around ply " + move.ply() + " for config " + configId);
            }
            plies.add(new ClassifierPly(
                    move.ply(),
                    move.color().equals("white"),
                    move.uci(),
                    before.bestUci(),
                    before.eval(),
                    after.eval()));
        }
        return plies;
    }
}
