package ma.ensa.transcripteur.whisper;

import ma.ensa.transcripteur.engine.TranscriptionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WhisperLocalEngineTest {

    @TempDir
    Path dir;

    @Test
    void nomDuMoteur() {
        WhisperLocalEngine engine = new WhisperLocalEngine(Path.of("a"), Path.of("b"));
        assertThat(engine.name()).isEqualTo("whisper-local");
    }

    @Test
    void executableIntrouvable() {
        WhisperLocalEngine engine = new WhisperLocalEngine(
                dir.resolve("absent.exe"), dir.resolve("modele.bin"));

        assertThatThrownBy(() -> engine.transcribe(dir.resolve("a.wav"), "fr"))
                .isInstanceOf(TranscriptionException.class)
                .hasMessageContaining("Exécutable");
    }

    @Test
    void modeleIntrouvable() throws IOException {
        Path exe = Files.createFile(dir.resolve("whisper-cli.exe"));
        WhisperLocalEngine engine = new WhisperLocalEngine(exe, dir.resolve("absent.bin"));

        assertThatThrownBy(() -> engine.transcribe(dir.resolve("a.wav"), "fr"))
                .isInstanceOf(TranscriptionException.class)
                .hasMessageContaining("Modèle");
    }

    @Test
    void audioIntrouvable() throws IOException {
        Path exe = Files.createFile(dir.resolve("whisper-cli.exe"));
        Path model = Files.createFile(dir.resolve("modele.bin"));
        WhisperLocalEngine engine = new WhisperLocalEngine(exe, model);

        assertThatThrownBy(() -> engine.transcribe(dir.resolve("absent.wav"), "fr"))
                .isInstanceOf(TranscriptionException.class)
                .hasMessageContaining("audio");
    }
}