-- Weakness tracking (docs/contracts/weaknesses.md).
-- Tactical motifs found in the player's mistakes and blunders. Kept per analysis config, classifier
-- version and detector version, so changing any of them never mixes old and new findings.
CREATE TABLE move_motifs (
    game_id            bigint NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    ply                int NOT NULL,
    config_id          bigint NOT NULL REFERENCES analysis_configs (id),
    classifier_version int NOT NULL,
    detector_version   int NOT NULL,
    motif              text NOT NULL,
    confidence         text NOT NULL,       -- 'confirmed' or 'possible'
    detail             text NOT NULL,       -- one sentence for the UI
    PRIMARY KEY (game_id, ply, config_id, classifier_version, detector_version, motif)
);

-- Which games were scanned, so a game with no findings is told apart from one never scanned.
CREATE TABLE motif_scans (
    game_id            bigint NOT NULL REFERENCES games (id) ON DELETE CASCADE,
    config_id          bigint NOT NULL REFERENCES analysis_configs (id),
    classifier_version int NOT NULL,
    detector_version   int NOT NULL,
    scanned_at         timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (game_id, config_id, classifier_version, detector_version)
);
