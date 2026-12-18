package app.deepmove.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import app.deepmove.importer.SyncMode;
import app.deepmove.importer.SyncService;
import app.deepmove.importer.SyncStatus;

@RestController
@RequestMapping("/api")
public class SyncController {

    private final SyncService syncService;

    public SyncController(SyncService syncService) {
        this.syncService = syncService;
    }

    // 202 Accepted: the import keeps running after the response is sent.
    // A missing body or mode means "latest20".
    @PostMapping("/sync")
    public ResponseEntity<SyncStatus> startSync(@RequestBody(required = false) SyncRequest request) {
        String mode = request == null || request.mode() == null ? "latest20" : request.mode();
        SyncStatus status = syncService.startImport(toSyncMode(mode));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(status);
    }

    private static SyncMode toSyncMode(String mode) {
        if (mode.equals("latest20")) {
            return SyncMode.LATEST_20;
        }
        if (mode.equals("incremental")) {
            return SyncMode.INCREMENTAL;
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_mode", "Unknown import mode: " + mode + ".");
    }

    @GetMapping("/sync/status")
    public SyncStatus getStatus() {
        return syncService.getStatus();
    }
}
