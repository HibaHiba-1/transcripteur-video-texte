package ma.ensa.transcripteur.repository;

import ma.ensa.transcripteur.model.JobStatus;
import ma.ensa.transcripteur.model.Media;
import ma.ensa.transcripteur.model.SearchHit;
import ma.ensa.transcripteur.model.Segment;
import ma.ensa.transcripteur.model.Transcript;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SqliteTranscriptRepositoryTest {
    @TempDir
    Path dossier;

    private SqliteTranscriptRepository repo;
    private long transcriptId;

    @BeforeEach
    void preparer() {
        Database db = new Database("jdbc:sqlite:" + dossier.resolve("test.db"));
        db.initSchema();
        repo = new SqliteTranscriptRepository(db);

        long mediaId = repo.saveMedia(new Media(0, "https://exemple", "video.mp4", 30000, "2026-11-21"));
        transcriptId = repo.save(
                new Transcript(0, mediaId, "fr", "speechmatics", JobStatus.TERMINE),
                List.of(new Segment(0, 5000, "Un livre audio, c'est un livre qu'on écoute."),
                        new Segment(5000, 9000, "Je regarde mon téléphone.")));
    }

    @Test
    void rechercheUnMotEtRendSonInstant() {
        List<SearchHit> hits = repo.search("livre");

        assertThat(hits).containsExactly(
                new SearchHit(transcriptId, 0, 5000, "Un livre audio, c'est un livre qu'on écoute."));
    }

    @Test
    void rechercheIgnoreLesAccents() {
        assertThat(repo.search("telephone")).hasSize(1);
        assertThat(repo.search("téléphone")).hasSize(1);
    }

    @Test
    void motAbsentDonneUneListeVide() {
        assertThat(repo.search("voiture")).isEmpty();
    }

    @Test
    void rechercheVideDonneUneListeVide() {
        assertThat(repo.search("   ")).isEmpty();
    }

    @Test
    void rechercheAvecUneApostropheNePlantePas() {
        assertThat(repo.search("c'est")).hasSize(1);
    }

    @Test
    void transcriptSansMediaExistantEstRefuse() {
        assertThatThrownBy(() -> repo.save(
                new Transcript(0, 999, "fr", "speechmatics", JobStatus.TERMINE),
                List.of(new Segment(0, 1000, "Bonjour."))))
                .isInstanceOf(RepositoryException.class);
    }
}
