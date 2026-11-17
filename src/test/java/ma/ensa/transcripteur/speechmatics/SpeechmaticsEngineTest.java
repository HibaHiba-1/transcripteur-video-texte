package ma.ensa.transcripteur.speechmatics;

import ma.ensa.transcripteur.engine.TranscriptionEngine;
import ma.ensa.transcripteur.engine.TranscriptionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SpeechmaticsEngineTest {

    @TempDir
    Path tempDir;

    @Test
    void leNomDuMoteurEstSpeechmatics() {
        TranscriptionEngine engine = new SpeechmaticsEngine("une-cle");
        assertEquals("speechmatics", engine.name());
    }

    @Test
    void uneErreurReseauDevientUneTranscriptionException() throws Exception {
        Path audio = Files.write(tempDir.resolve("audio.wav"), new byte[]{1, 2, 3});
        SpeechmaticsClient client =
                new SpeechmaticsClient("une-cle", "http://localhost:1/v2", Duration.ofMillis(50));
        TranscriptionEngine engine = new SpeechmaticsEngine(client);

        assertThrows(TranscriptionException.class, () -> engine.transcribe(audio, "fr"));
    }
}