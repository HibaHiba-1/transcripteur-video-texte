package ma.ensa.transcripteur.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.*;

class FfmpegAudioExtractorTest {

    @TempDir Path tmp;

    private Path resource(String name) throws URISyntaxException {
        return Path.of(getClass().getResource("/" + name).toURI());
    }

    @Test
    void extraitUnWavNonVide() throws Exception {
        var extractor = new FfmpegAudioExtractor("ffmpeg", tmp, false);
        Path wav = extractor.extract(resource("test_avec_audio.mp4"));
        assertThat(wav).exists();
        assertThat(Files.size(wav)).isGreaterThan(0);
    }

    @Test
    void fichierInexistant() {
        var extractor = new FfmpegAudioExtractor("ffmpeg", tmp, false);
        assertThatThrownBy(() -> extractor.extract(tmp.resolve("nexiste.mp4")))
                .isInstanceOf(AudioExtractionException.class);
    }

    @Test
    void videoSansAudio() throws Exception {
        var extractor = new FfmpegAudioExtractor("ffmpeg", tmp, false);
        assertThatThrownBy(() -> extractor.extract(resource("test_sans_audio.mp4")))
                .isInstanceOf(AudioExtractionException.class);
    }

    @Test
    void ffmpegIntrouvable() throws Exception {
        var extractor = new FfmpegAudioExtractor("ffmpeg-inexistant", tmp, false);
        assertThatThrownBy(() -> extractor.extract(resource("test_avec_audio.mp4")))
                .isInstanceOf(AudioExtractionException.class);
    }

       @Test
   void extraitAvecNormalisation() throws Exception {
       var extractor = new FfmpegAudioExtractor(FfmpegAudioExtractor.resolveFfmpegPath(), tmp, true);
       Path wav = extractor.extract(resource("test_avec_audio.mp4"));
       assertThat(wav).exists();
       assertThat(Files.size(wav)).isGreaterThan(0);
   }
}