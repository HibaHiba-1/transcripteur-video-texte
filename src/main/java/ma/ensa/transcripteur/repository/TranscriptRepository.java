package ma.ensa.transcripteur.repository;

import ma.ensa.transcripteur.model.Media;
import ma.ensa.transcripteur.model.SearchHit;
import ma.ensa.transcripteur.model.Segment;
import ma.ensa.transcripteur.model.Transcript;

import java.util.List;


public interface TranscriptRepository {
    long saveMedia(Media media);
    long save(Transcript transcript, List<Segment> segments);

    default List<SearchHit> search(String query) {
        return search(query, null, false);
    }

    /** Recherche plein texte avec filtre optionnel sur la langue et tri par pertinence (BM25). */
    List<SearchHit> search(String query, String language, boolean sortByRelevance);

    /** Retourne tous les segments d'une transcription, dans l'ordre chronologique. */
    List<Segment> findSegments(long transcriptId);
}
