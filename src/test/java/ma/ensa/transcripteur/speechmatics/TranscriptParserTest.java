package ma.ensa.transcripteur.speechmatics;

import ma.ensa.transcripteur.model.Segment;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TranscriptParserTest {

    @Test
    void parseLeVraiJsonDeSpeechmatics() throws Exception {
        String json;
        try (InputStream in = getClass().getResourceAsStream("/transcript.json")) {
            json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }

        List<Segment> segments = new TranscriptParser().parse(json);

        List<Segment> attendu = List.of(
                new Segment(0, 1400, "Ensemble le français."),
                new Segment(2440, 7080, "Aujourd'hui, on va parler de livres audio et de la plateforme Audible."),
                new Segment(8240, 11160, "Alors, c'est quoi un livre audio?"),
                new Segment(12360, 15080, "Un livre audio, c'est un livre qu'on écoute."),
                new Segment(15880, 20480, "Quelqu'un lit le texte à voix haute et nous on écoute."),
                new Segment(21920, 29720, "C'est comme une histoire racontée, mais souvent avec une belle qualité de sons et parfois même plusieurs voix.")
        );

        assertEquals(attendu, segments);
    }
}