package ma.ensa.transcripteur.model;

public record Media(long id, String sourceUrl, String path, long durationMs, String importedAt) {
}
