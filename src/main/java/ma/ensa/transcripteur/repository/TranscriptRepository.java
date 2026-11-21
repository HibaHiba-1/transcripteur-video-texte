package ma.ensa.transcripteur.repository;

import ma.ensa.transcripteur.model.Media;
import ma.ensa.transcripteur.model.SearchHit;
import ma.ensa.transcripteur.model.Segment;
import ma.ensa.transcripteur.model.Transcript;

import java.util.List;


public interface TranscriptRepository {
    long saveMedia(Media media);
    long save(Transcript transcript, List<Segment> segments);
    List<SearchHit> search(String query);
}
