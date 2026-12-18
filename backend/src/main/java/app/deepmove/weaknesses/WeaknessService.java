package app.deepmove.weaknesses;

import org.springframework.stereotype.Service;

// GET /api/weaknesses: the weakness profile from the stored findings.
@Service
public class WeaknessService {

    private final MotifRepository motifRepository;

    public WeaknessService(MotifRepository motifRepository) {
        this.motifRepository = motifRepository;
    }

    public WeaknessesResponse profile() {
        return WeaknessProfile.build(
                motifRepository.countAnalyzedGames(),
                motifRepository.findScannedGames(),
                motifRepository.findProfileFindings());
    }
}
