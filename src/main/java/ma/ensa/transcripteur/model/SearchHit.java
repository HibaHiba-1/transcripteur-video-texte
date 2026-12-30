package ma.ensa.transcripteur.model;

/**
 * Résultat d'une recherche plein texte, avec les métadonnées nécessaires
 * pour afficher le contexte et rouvrir le média d'origine.
 */
public record SearchHit(
        long transcriptId,
        long segmentId,
        String mediaSource,
        String sourceUrl,
        String localPath,
        String language,
        long startMs,
        long endMs,
        String text) {

    /** Constructeur simplifié conservé pour la compatibilité. */
    public SearchHit(String mediaSource, long startMs, long endMs, String text) {
        this(0, 0, mediaSource, null, null, null, startMs, endMs, text);
    }
}