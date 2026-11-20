package ma.ensa.transcripteur.model;

public record SearchHit(long transcriptId, long startMs, long endMs, String text) {
}
