package ma.ensa.transcripteur.model;

/**
 * Un morceau de texte transcrit : une phrase avec son début et sa fin.
 * Les temps sont en millisecondes.
 */
public record Segment(long startMs, long endMs, String text) {
}