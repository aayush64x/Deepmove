package app.deepmove.importer;

// What we stored about one monthly archive after its last fetch. Either header may be null
// when Chess.com did not send it.
public record SyncState(String archiveUrl, String etag, String lastModified) {
}
