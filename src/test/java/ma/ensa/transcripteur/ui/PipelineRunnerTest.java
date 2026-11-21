package ma.ensa.transcripteur.ui;

import ma.ensa.transcripteur.audio.AudioExtractor;
import ma.ensa.transcripteur.importer.MediaImporter;
import ma.ensa.transcripteur.model.JobStatus;
import ma.ensa.transcripteur.model.Segment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PipelineRunnerTest {

    private final MediaImporter urlImporter = mock(MediaImporter.class);
    private final MediaImporter fileImporter = mock(MediaImporter.class);
    private final AudioExtractor extractor = mock(AudioExtractor.class);
    private final List<Segment> segments = List.of(new Segment(0, 1000, "bonjour"));
    private final Path audio = Path.of("audio.wav");

    private PipelineRunner runner() {
        return new PipelineRunner(urlImporter, fileImporter, extractor, () -> (a, lang) -> segments);
    }

    @Test
    void lienHttp_telechargeExtraitPuisTranscrit() throws Exception {
        Path video = Path.of("video.mp4");
        when(urlImporter.importMedia("https://youtu.be/abc")).thenReturn(video);
        when(extractor.extract(video)).thenReturn(audio);

        List<JobStatus> statuses = new ArrayList<>();
        List<Segment> result = runner().run("https://youtu.be/abc", "fr", statuses::add);

        assertThat(result).isEqualTo(segments);
        assertThat(statuses).containsExactly(JobStatus.TELECHARGEMENT, JobStatus.EXTRACTION,
                JobStatus.TRANSCRIPTION, JobStatus.TERMINE);
        verifyNoInteractions(fileImporter);
    }

    @Test
    void fichierVideo_passeParLImporteurLocal() throws Exception {
        Path video = Path.of("film.mp4");
        when(fileImporter.importMedia("film.mp4")).thenReturn(video);
        when(extractor.extract(video)).thenReturn(audio);

        List<JobStatus> statuses = new ArrayList<>();
        List<Segment> result = runner().run("film.mp4", "fr", statuses::add);

        assertThat(result).isEqualTo(segments);
        assertThat(statuses).containsExactly(JobStatus.EXTRACTION, JobStatus.TRANSCRIPTION, JobStatus.TERMINE);
        verifyNoInteractions(urlImporter);
    }

    @Test
    void fichierAudio_passeDirectementALExtraction(@TempDir Path dir) throws Exception {
        Path wav = Files.createFile(dir.resolve("voix.wav"));
        when(extractor.extract(any(Path.class))).thenReturn(audio);

        List<Segment> result = runner().run(wav.toString(), "fr", s -> { });

        assertThat(result).isEqualTo(segments);
        verifyNoInteractions(urlImporter, fileImporter);
    }

    @Test
    void sansMoteurConfigure_echoueAvantToutTelechargement() {
        PipelineRunner runner = new PipelineRunner(urlImporter, fileImporter, extractor,
                () -> { throw new IllegalStateException("Aucun moteur configuré"); });

        assertThatThrownBy(() -> runner.run("https://youtu.be/abc", "fr", s -> { }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("moteur");
        verifyNoInteractions(urlImporter, extractor);
    }
}