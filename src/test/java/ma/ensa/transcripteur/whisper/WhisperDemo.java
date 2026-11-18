package ma.ensa.transcripteur.whisper;

import ma.ensa.transcripteur.model.Segment;

import java.nio.file.Path;
import java.util.List;

/** Essai manuel du moteur Whisper. Variables d'environnement : WHISPER_CLI, WHISPER_MODEL, WHISPER_AUDIO. */
public class WhisperDemo {

    public static void main(String[] args) throws Exception {
        String audio = System.getenv("WHISPER_AUDIO");
        if (audio == null) {
            throw new IllegalStateException("Définir la variable WHISPER_AUDIO (chemin du fichier WAV)");
        }
        String lang = args.length > 0 ? args[0] : "fr";

        WhisperLocalEngine engine = WhisperLocalEngine.fromEnv();
        long debut = System.currentTimeMillis();
        List<Segment> segments = engine.transcribe(Path.of(audio), lang);

        for (Segment s : segments) {
            System.out.printf("[%d - %d ms] %s%n", s.startMs(), s.endMs(), s.text());
        }
        System.out.println("Moteur : " + engine.name());
        System.out.println("Segments : " + segments.size());
        System.out.println("Durée : " + (System.currentTimeMillis() - debut) / 1000 + " s");
    }
}