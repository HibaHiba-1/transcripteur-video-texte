package ma.ensa.transcripteur.speechmatics;

import ma.ensa.transcripteur.engine.TranscriptionEngine;
import ma.ensa.transcripteur.model.Segment;

import java.nio.file.Path;
import java.util.List;

/**
 * À lancer à la main (ce n'est pas un test JUnit) : utilise la vraie API Speechmatics
 * et consomme un peu de crédit.
 * Usage : définir la variable d'environnement SM_KEY, puis lancer avec le chemin de l'audio.
 */
public class SpeechmaticsManualCheck {

    public static void main(String[] args) throws Exception {
        String key = System.getenv("SM_KEY");
        if (key == null || key.isBlank()) {
            System.err.println("Définissez d'abord la variable d'environnement SM_KEY.");
            return;
        }
        if (args.length == 0) {
            System.err.println("Usage : SpeechmaticsManualCheck <fichier-audio> [langue]");
            return;
        }

        Path audio = Path.of(args[0]);
        String lang = args.length > 1 ? args[1] : "fr";

        TranscriptionEngine engine = new SpeechmaticsEngine(key);
        List<Segment> segments = engine.transcribe(audio, lang);

        for (Segment s : segments) {
            System.out.printf("%6d -> %6d  %s%n", s.startMs(), s.endMs(), s.text());
        }
    }
}