package ma.ensa.transcripteur.whisper;

import ma.ensa.transcripteur.engine.TranscriptionException;
import ma.ensa.transcripteur.model.Segment;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WhisperJsonParserTest {

    @Test
    void convertitLesOffsetsEnSegments() throws IOException {
        String json = """
                {"transcription":[
                  {"offsets":{"from":5580,"to":11440},
                   "text":" D'habitude, je regarde mon téléphone plusieurs fois par jour."}
                ]}""";

        List<Segment> segments = WhisperJsonParser.parse(json);

        assertThat(segments).containsExactly(new Segment(5580, 11440,
                "D'habitude, je regarde mon téléphone plusieurs fois par jour."));
    }

    @Test
    void ignoreLesSegmentsVides() throws IOException {
        String json = "{\"transcription\":[{\"offsets\":{\"from\":0,\"to\":10},\"text\":\"  \"}]}";
        assertThat(WhisperJsonParser.parse(json)).isEmpty();
    }

    @Test
    void refuseUnJsonSansTranscription() {
        assertThatThrownBy(() -> WhisperJsonParser.parse("{}")).isInstanceOf(IOException.class);
    }

    @Test
    void executableIntrouvableDonneUneTranscriptionException() {
        WhisperLocalEngine engine = new WhisperLocalEngine(Path.of("nexiste-pas.exe"), Path.of("m.bin"));
        assertThatThrownBy(() -> engine.transcribe(Path.of("a.wav"), "fr"))
                .isInstanceOf(TranscriptionException.class);
    }
}