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
import app.deepmove.weaknesses.MotifScanner;

// Turns stored position evals into move labels. Never runs the engine.
// Used at the end of every analysis, and by POST /api/analysis/reclassify after the rules or thresholds change.
// New labels mean new mistakes to look at, so the tactical motifs are scanned again right after.
@Service
public class Reclassifier {

    private final AnalysisRepository analysisRepository;
    private final ClassifierSettings settings;
    private final MoveClassifier classifier;
    private final MotifScanner motifScanner;

    public Reclassifier(AnalysisRepository analysisRepository, ClassifierSettings settings, MotifScanner motifScanner) {
        this.analysisRepository = analysisRepository;
        this.settings = settings;
        this.classifier = new MoveClassifier(settings);
        this.motifScanner = motifScanner;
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
        motifScanner.scanAll();
        return movesRelabelled;
    }

    // Labels one freshly analysed game and marks it analyzed.
    public void classifyAndFinish(GameToAnalyze game, long configId) {
        List<ClassifierPly> plies = buildClassifierPlies(game, configId);
        List<MoveClassification> classifications = classifier.classify(plies);
        analysisRepository.saveMoveAnalysesAndMarkAnalyzed(
                game.gameId(), configId, settings.version(), plies, classifications);
        motifScanner.scanAfterAnalysis(game.gameId(), configId);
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
