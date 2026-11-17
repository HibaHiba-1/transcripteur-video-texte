package ma.ensa.transcripteur.speechmatics;

import ma.ensa.transcripteur.engine.TranscriptionEngine;
import ma.ensa.transcripteur.engine.TranscriptionException;
import ma.ensa.transcripteur.model.Segment;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Moteur principal : transcription par l'API Speechmatics. */
public class SpeechmaticsEngine implements TranscriptionEngine {

    private final SpeechmaticsClient client;

    public SpeechmaticsEngine(String apiKey) {
        this(new SpeechmaticsClient(apiKey));
    }

    public SpeechmaticsEngine(SpeechmaticsClient client) {
        this.client = client;
    }

    @Override
    public List<Segment> transcribe(Path audio, String lang) throws TranscriptionException {
        try {
            return client.transcribe(audio, lang);
        } catch (IOException e) {
            throw new TranscriptionException("Échec de la transcription Speechmatics : " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // on rend le signal d'annulation à celui qui l'a envoyé
            throw new TranscriptionException("Transcription interrompue", e);
        }
    }

    @Override
    public String name() {
        return "speechmatics";
    }
}