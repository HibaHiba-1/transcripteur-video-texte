package ma.ensa.transcripteur.service;

import ma.ensa.transcripteur.engine.TranscriptionEngine;
import ma.ensa.transcripteur.engine.TranscriptionException;
import ma.ensa.transcripteur.model.Segment;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TranscriptionServiceTest {

    private final Path fakeAudio = Path.of("fake_audio.wav");
    private final String lang = "fr";

    /**
     * Moteur simulé (Fake/Stub) pour tester le service sans Mockito
     * et sans dépendre d'Internet ni de binaires externes.
     */
    static class FakeEngine implements TranscriptionEngine {
        private final String name;
        private final boolean shouldFail;
        private final List<Segment> segments;
        private int callCount = 0;

        FakeEngine(String name, boolean shouldFail, List<Segment> segments) {
            this.name = name;
            this.shouldFail = shouldFail;
            this.segments = segments;
        }

        @Override
        public List<Segment> transcribe(Path audio, String lang) throws TranscriptionException {
            callCount++;
            if (shouldFail) {
                throw new TranscriptionException("Erreur simulée sur " + name);
            }
            return segments;
        }

        @Override
        public String name() {
            return name;
        }

        public int getCallCount() {
            return callCount;
        }
    }

    @Test
    @DisplayName("Doit utiliser le primaire et ne JAMAIS appeler le secours si le primaire réussit")
    void shouldReturnPrimary_WhenPrimarySucceeds() throws Exception {
        // GIVEN
        List<Segment> expected = List.of(new Segment(0, 1000, "Bonjour"));
        FakeEngine primary = new FakeEngine("speechmatics", false, expected);
        FakeEngine fallback = new FakeEngine("whisper-local", false, List.of());

        TranscriptionService service = new TranscriptionService(primary, fallback);

        // WHEN
        var result = service.transcribe(fakeAudio, lang);

        // THEN
        assertThat(result.engineName()).isEqualTo("speechmatics");
        assertThat(result.segments()).isEqualTo(expected);
        assertThat(primary.getCallCount()).isEqualTo(1);
        assertThat(fallback.getCallCount()).isEqualTo(0); // Le fallback n'a pas été sollicité !
    }

    @Test
    @DisplayName("Doit basculer sur le secours si le primaire échoue")
    void shouldFallbackToSecondary_WhenPrimaryFails() throws Exception {
        // GIVEN
        List<Segment> fallbackSegments = List.of(new Segment(0, 1500, "Secours"));
        FakeEngine primary = new FakeEngine("speechmatics", true, List.of()); // échoue
        FakeEngine fallback = new FakeEngine("whisper-local", false, fallbackSegments); // réussit

        TranscriptionService service = new TranscriptionService(primary, fallback);

        // WHEN
        var result = service.transcribe(fakeAudio, lang);

        // THEN
        assertThat(result.engineName()).isEqualTo("whisper-local");
        assertThat(result.segments()).isEqualTo(fallbackSegments);
        assertThat(primary.getCallCount()).isEqualTo(1);
        assertThat(fallback.getCallCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Doit lever une TranscriptionException si les deux moteurs échouent")
    void shouldThrowException_WhenBothEnginesFail() {
        // GIVEN
        FakeEngine primary = new FakeEngine("speechmatics", true, List.of());
        FakeEngine fallback = new FakeEngine("whisper-local", true, List.of());

        TranscriptionService service = new TranscriptionService(primary, fallback);

        // WHEN & THEN
        assertThatThrownBy(() -> service.transcribe(fakeAudio, lang))
                .isInstanceOf(TranscriptionException.class)
                .hasMessageContaining("Échec total");

        assertThat(primary.getCallCount()).isEqualTo(1);
        assertThat(fallback.getCallCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Le constructeur doit refuser des moteurs nuls")
    void constructor_shouldRejectNullEngines() {
        FakeEngine fake = new FakeEngine("fake", false, List.of());

        assertThatThrownBy(() -> new TranscriptionService(null, fake))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("principal");

        assertThatThrownBy(() -> new TranscriptionService(fake, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("secours");
    }
}
