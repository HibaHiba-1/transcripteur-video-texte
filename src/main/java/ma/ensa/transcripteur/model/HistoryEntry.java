package ma.ensa.transcripteur.model;

/** Résumé d'une entrée de l'historique : une transcription avec ses infos de base. */
public record HistoryEntry(
        long transcriptId,
        long mediaId,
        String mediaSource,
        String localPath,
        String language,
        String engineName,
        String status,
        String importedAt,
        long durationMs,
        int segmentCount
) {}
