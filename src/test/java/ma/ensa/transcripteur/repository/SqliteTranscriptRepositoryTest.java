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
    void rechercheUnMotEtRendSonInstantEtSesMetadonnees() {
        List<SearchHit> hits = repo.search("livre");

        assertThat(hits).hasSize(1);
        SearchHit hit = hits.getFirst();
        assertThat(hit.transcriptId()).isEqualTo(transcriptId);
        assertThat(hit.segmentId()).isPositive();
        assertThat(hit.mediaSource()).isEqualTo("https://exemple");
        assertThat(hit.sourceUrl()).isEqualTo("https://exemple");
        assertThat(hit.localPath()).isEqualTo("video.mp4");
        assertThat(hit.language()).isEqualTo("fr");
        assertThat(hit.startMs()).isZero();
        assertThat(hit.endMs()).isEqualTo(5000);
        assertThat(hit.text()).isEqualTo("Un livre audio, c'est un livre qu'on écoute.");
    }

    @Test
    void rechercheParPrefixeFonctionneDesTroisLettres() {
        assertThat(repo.search("telephon")).hasSize(1);
        assertThat(repo.search("écout")).hasSize(1);
    }

    @Test
    void filtreParLangueEtTriParPertinence() {
        long enMediaId = repo.saveMedia(new Media(0, "https://exemple-en", "video-en.mp4", 10000, "2026-11-22"));
        repo.save(
                new Transcript(0, enMediaId, "en", "whisper", JobStatus.TERMINE),
                List.of(new Segment(0, 2000, "A book and a book.")));

        assertThat(repo.search("livre", "en", true)).isEmpty();
        assertThat(repo.search("livre", "fr", true)).hasSize(1);

        long secondFrMediaId = repo.saveMedia(new Media(0, "https://a-first", "a.mp4", 10000, "2026-11-22"));
        repo.save(
                new Transcript(0, secondFrMediaId, "fr", "whisper", JobStatus.TERMINE),
                List.of(new Segment(0, 2000, "Voici une longue phrase qui parle d'un sujet quelconque avec un seul livre dedans.")));

        // Le segment plus dense et contenant "livre" deux fois doit remonter avant "https://a-first"
        List<SearchHit> pertinent = repo.search("livre", null, true);
        assertThat(pertinent).hasSize(2);
        assertThat(pertinent.getFirst().mediaSource()).isEqualTo("https://exemple");
    }

    @Test
    void chargeTousLesSegmentsDansLOrdreChronologique() {
        List<Segment> segments = repo.findSegments(transcriptId);

        assertThat(segments).containsExactly(
                new Segment(0, 5000, "Un livre audio, c'est un livre qu'on écoute."),
                new Segment(5000, 9000, "Je regarde mon téléphone."));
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

    @Test
    void rechercheUtiliseLaDerniereTranscriptionDuMemeMediaEtDeMemeLangue() {
        long mediaId = repo.saveMedia(
            new Media(0, "https://exemple", "video-v2.mp4", 30000, "2026-11-22"));

        long latestId = repo.save(
            new Transcript(0, mediaId, "fr", "whisper", JobStatus.TERMINE),
            List.of(new Segment(250, 1100, "Une voiture rouge.")));

        assertThat(repo.search("livre")).isEmpty();

        assertThat(repo.search("voiture"))
            .singleElement()
            .satisfies(hit -> {
                assertThat(hit.transcriptId()).isEqualTo(latestId);
                assertThat(hit.mediaSource()).isEqualTo("https://exemple");
                assertThat(hit.localPath()).isEqualTo("video-v2.mp4");
                assertThat(hit.startMs()).isEqualTo(250);
                assertThat(hit.endMs()).isEqualTo(1100);
                assertThat(hit.text()).isEqualTo("Une voiture rouge.");
            });
    }
}
