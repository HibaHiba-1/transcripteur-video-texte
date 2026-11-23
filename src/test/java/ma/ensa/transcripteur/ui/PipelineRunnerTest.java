package ma.ensa.transcripteur.ui;

import ma.ensa.transcripteur.audio.AudioExtractor;
import ma.ensa.transcripteur.engine.TranscriptionException;
import ma.ensa.transcripteur.importer.MediaImporter;
import ma.ensa.transcripteur.model.JobStatus;
import ma.ensa.transcripteur.model.Media;
import ma.ensa.transcripteur.model.Segment;
import ma.ensa.transcripteur.model.Transcript;
import ma.ensa.transcripteur.repository.Database;
import ma.ensa.transcripteur.repository.RepositoryException;
import ma.ensa.transcripteur.repository.SqliteTranscriptRepository;
import ma.ensa.transcripteur.repository.TranscriptRepository;
import ma.ensa.transcripteur.service.TranscriptionService.TranscriptionResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PipelineRunnerTest {

    private final MediaImporter urlImporter = mock(MediaImporter.class);
    private final MediaImporter fileImporter = mock(MediaImporter.class);
    private final AudioExtractor extractor = mock(AudioExtractor.class);
    private final TranscriptRepository repository = mock(TranscriptRepository.class);
    private final List<Segment> segments = List.of(new Segment(0, 1000, "bonjour"));
    private final TranscriptionResult result = new TranscriptionResult(segments, "whisper-local");
    private final Path audio = Path.of("audio.wav");

    private PipelineRunner runner() {
        return new PipelineRunner(urlImporter, fileImporter, extractor, () -> (a, lang) -> result, repository);
    }

    @Test
    void lienHttp_telechargeExtraitTranscritPuisEnregistre() throws Exception {
        Path video = Path.of("video.mp4");
        when(urlImporter.importMedia("https://youtu.be/abc")).thenReturn(video);
        when(extractor.extract(video)).thenReturn(audio);
        when(repository.saveMedia(any(Media.class))).thenReturn(7L);

        List<JobStatus> statuses = new ArrayList<>();
        List<Segment> obtenus = runner().run("https://youtu.be/abc", "fr", statuses::add);

        assertThat(obtenus).isEqualTo(segments);
        assertThat(statuses).containsExactly(JobStatus.TELECHARGEMENT, JobStatus.EXTRACTION,
                JobStatus.TRANSCRIPTION, JobStatus.TERMINE);
        verifyNoInteractions(fileImporter);

        ArgumentCaptor<Media> media = ArgumentCaptor.forClass(Media.class);
        verify(repository).saveMedia(media.capture());
        assertThat(media.getValue().sourceUrl()).isEqualTo("https://youtu.be/abc");

        ArgumentCaptor<Transcript> transcript = ArgumentCaptor.forClass(Transcript.class);
        verify(repository).save(transcript.capture(), eq(segments));
        assertThat(transcript.getValue().mediaId()).isEqualTo(7L);
        assertThat(transcript.getValue().engineName()).isEqualTo("whisper-local");
        assertThat(transcript.getValue().language()).isEqualTo("fr");
        assertThat(transcript.getValue().status()).isEqualTo(JobStatus.TERMINE);
    }

    @Test
    void fichierVideo_passeParLImporteurLocal() throws Exception {
        Path video = Path.of("film.mp4");
        when(fileImporter.importMedia("film.mp4")).thenReturn(video);
        when(extractor.extract(video)).thenReturn(audio);

        List<JobStatus> statuses = new ArrayList<>();
        List<Segment> obtenus = runner().run("film.mp4", "fr", statuses::add);

        assertThat(obtenus).isEqualTo(segments);
        assertThat(statuses).containsExactly(JobStatus.EXTRACTION, JobStatus.TRANSCRIPTION, JobStatus.TERMINE);
        verifyNoInteractions(urlImporter);

        ArgumentCaptor<Media> media = ArgumentCaptor.forClass(Media.class);
        verify(repository).saveMedia(media.capture());
        assertThat(media.getValue().sourceUrl()).isNull();
    }

    @Test
    void fichierAudio_passeDirectementALExtraction(@TempDir Path dir) throws Exception {
        Path wav = Files.createFile(dir.resolve("voix.wav"));
        when(extractor.extract(any(Path.class))).thenReturn(audio);

        List<Segment> obtenus = runner().run(wav.toString(), "fr", s -> { });

        assertThat(obtenus).isEqualTo(segments);
        verifyNoInteractions(urlImporter, fileImporter);
    }

    @Test
    void sansMoteurConfigure_echoueAvantToutTelechargement() {
        PipelineRunner runner = new PipelineRunner(urlImporter, fileImporter, extractor,
                () -> { throw new IllegalStateException("Aucun moteur configuré"); }, repository);

        assertThatThrownBy(() -> runner.run("https://youtu.be/abc", "fr", s -> { }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("moteur");
        verifyNoInteractions(urlImporter, extractor, repository);
    }

    @Test
    void transcriptionEnEchec_rienNEstEnregistre(@TempDir Path dir) throws Exception {
        Path wav = Files.createFile(dir.resolve("voix.wav"));
        when(extractor.extract(any(Path.class))).thenReturn(audio);
        PipelineRunner runner = new PipelineRunner(urlImporter, fileImporter, extractor,
                () -> (a, lang) -> { throw new TranscriptionException("échec"); }, repository);

        assertThatThrownBy(() -> runner.run(wav.toString(), "fr", s -> { }))
                .isInstanceOf(TranscriptionException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void echecDeLEnregistrement_neFaitPasPerdreLeTexte(@TempDir Path dir) throws Exception {
        Path wav = Files.createFile(dir.resolve("voix.wav"));
        when(extractor.extract(any(Path.class))).thenReturn(audio);
        when(repository.saveMedia(any(Media.class)))
                .thenThrow(new RepositoryException("panne", new RuntimeException("disque plein")));

        List<Segment> obtenus = runner().run(wav.toString(), "fr", s -> { });

        assertThat(obtenus).isEqualTo(segments);
    }

    @Test
    void transcriptionEnregistreeEstRetrouveeParLaRecherche(@TempDir Path dir) throws Exception {
        Database db = new Database("jdbc:sqlite:" + dir.resolve("test.db").toString().replace('\\', '/'));
        db.initSchema();
        SqliteTranscriptRepository vraiDepot = new SqliteTranscriptRepository(db);
        Path wav = Files.createFile(dir.resolve("voix.wav"));
        when(extractor.extract(any(Path.class))).thenReturn(audio);

        new PipelineRunner(urlImporter, fileImporter, extractor, () -> (a, lang) -> result, vraiDepot)
                .run(wav.toString(), "fr", s -> { });

        assertThat(vraiDepot.search("bonjour")).hasSize(1);
    }
}