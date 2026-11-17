package ma.ensa.transcripteur.engine;

import ma.ensa.transcripteur.model.Segment;

import java.nio.file.Path;
import java.util.List;

/**
 * Un moteur de transcription : prend un fichier audio, renvoie des segments horodatés.
 * Implémentations : SpeechmaticsEngine (principal) et WhisperCppEngine (secours).
 */
public interface TranscriptionEngine {

    /**
     * @param audio fichier audio (WAV mono 16 kHz produit par ffmpeg)
     * @param lang  code de langue : "fr", "en", "ar"...
     * @return les phrases dans l'ordre, temps en millisecondes
     * @throws TranscriptionException si la transcription échoue (clé invalide, réseau, job rejeté...)
     */
    List<Segment> transcribe(Path audio, String lang) throws TranscriptionException;

    /** Nom du moteur, enregistré dans la base (colonne engine_name). */
    String name();
}