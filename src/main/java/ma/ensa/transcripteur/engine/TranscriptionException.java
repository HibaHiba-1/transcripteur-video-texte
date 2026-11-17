package ma.ensa.transcripteur.engine;

/** Erreur de transcription : une seule exception à gérer pour l'interface, quel que soit le moteur. */
public class TranscriptionException extends Exception {

    public TranscriptionException(String message) {
        super(message);
    }

    public TranscriptionException(String message, Throwable cause) {
        super(message, cause);
    }
}