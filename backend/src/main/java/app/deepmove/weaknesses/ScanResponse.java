package app.deepmove.weaknesses;

// POST /api/weaknesses/scan.
public record ScanResponse(int gamesScanned, int findings) {
}
