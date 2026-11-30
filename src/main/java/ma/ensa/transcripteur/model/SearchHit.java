package ma.ensa.transcripteur.model;

public record SearchHit(String mediaSource, long startMs, long endMs, String text) {
}