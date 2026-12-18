package app.deepmove.weaknesses;

// A motif found in one of the player's moves. `confidence` is Motifs.CONFIRMED or Motifs.POSSIBLE;
// `detail` is one sentence for the UI, e.g. "Bxd5 wins your knight on d5".
public record MotifFinding(int ply, String motif, String confidence, String detail) {
}
