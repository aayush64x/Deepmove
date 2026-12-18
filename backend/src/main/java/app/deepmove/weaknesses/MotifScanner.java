package app.deepmove.weaknesses;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

// Runs the motif detector over analyzed games and stores what it finds. Never runs the engine.
// Called after every analysis and reclassify, at startup for games not scanned yet, and by
// POST /api/weaknesses/scan.
@Service
public class MotifScanner {

    private static final Logger log = LoggerFactory.getLogger(MotifScanner.class);

    private final MotifRepository motifRepository;

    public MotifScanner(MotifRepository motifRepository) {
        this.motifRepository = motifRepository;
    }

    // Rescans every analyzed game.
    public ScanResponse scanAll() {
        return scanGames(motifRepository.findGamesToScan(false));
    }

    // After an analysis finishes. A detector problem must not fail the analysis itself: the game
    // then stays unscanned and is picked up at the next startup.
    public void scanAfterAnalysis(long gameId, long configId) {
        try {
            scanGame(gameId, configId);
        } catch (RuntimeException e) {
            log.warn("Could not scan game {} for tactical motifs", gameId, e);
        }
    }

    // Games analyzed before weakness tracking existed, or before the detector changed.
    @EventListener(ApplicationReadyEvent.class)
    public void scanUnscannedGames() {
        try {
            ScanResponse result = scanGames(motifRepository.findGamesToScan(true));
            if (result.gamesScanned() > 0) {
                log.info("Scanned {} games for tactical motifs: {} findings", result.gamesScanned(), result.findings());
            }
        } catch (RuntimeException e) {
            log.warn("Could not scan games for tactical motifs", e);
        }
    }

    private ScanResponse scanGames(List<long[]> gamesAndConfigs) {
        int findings = 0;
        for (long[] gameAndConfig : gamesAndConfigs) {
            findings += scanGame(gameAndConfig[0], gameAndConfig[1]);
        }
        return new ScanResponse(gamesAndConfigs.size(), findings);
    }

    // Returns the number of findings.
    private int scanGame(long gameId, long configId) {
        List<MotifFinding> findings = motifRepository.findMistakes(gameId, configId).stream()
                .flatMap(mistake -> MotifDetector.detect(mistake).stream())
                .toList();
        motifRepository.replaceFindings(gameId, configId, findings);
        return findings.size();
    }
}
