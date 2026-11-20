package ma.ensa.transcripteur.service;

import ma.ensa.transcripteur.engine.TranscriptionEngine;
import ma.ensa.transcripteur.engine.TranscriptionException;
import ma.ensa.transcripteur.model.Segment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Service orchestrant la transcription avec une stratégie de résilience (Fallback).
 * Tente d'abord le moteur principal (Speechmatics).
 * En cas d'échec, bascule automatiquement sur le moteur de secours local (Whisper).
 */
public class TranscriptionService {

    private static final Logger log = LoggerFactory.getLogger(TranscriptionService.class);

    private final TranscriptionEngine primaryEngine;
    private final TranscriptionEngine fallbackEngine;

    /**
     * Résultat complet retourné par le service : la liste des segments transcrits
     * et le nom du moteur qui a réussi la transcription.
     */
    public record TranscriptionResult(List<Segment> segments, String engineName) {}

    public TranscriptionService(TranscriptionEngine primaryEngine, TranscriptionEngine fallbackEngine) {
        this.primaryEngine = Objects.requireNonNull(primaryEngine, "Le moteur principal est requis");
        this.fallbackEngine = Objects.requireNonNull(fallbackEngine, "Le moteur de secours est requis");
    }

    /**
     * Transcrit le fichier audio avec bascule automatique en cas d'erreur.
     *
     * @param audio Chemin vers le fichier WAV mono 16 kHz
     * @param lang  Code de la langue ("fr", "en", etc.)
     * @return TranscriptionResult contenant les segments et le moteur utilisé
     * @throws TranscriptionException si les DEUX moteurs échouent
     */
    public TranscriptionResult transcribe(Path audio, String lang) throws TranscriptionException {
        // Étape 1 : Essayer le moteur principal (Cloud / Speechmatics)
        try {
            log.info("Tentative de transcription via le moteur principal [{}]...", primaryEngine.name());
            List<Segment> segments = primaryEngine.transcribe(audio, lang);
            log.info("Succès avec le moteur principal [{}].", primaryEngine.name());
            return new TranscriptionResult(segments, primaryEngine.name());

        } catch (TranscriptionException e) {
            // Le primaire a échoué (quota, réseau, clé invalide...)
            log.warn("Échec du moteur principal [{}] : {}. Bascule sur le moteur de secours [{}]...",
                    primaryEngine.name(), e.getMessage(), fallbackEngine.name());
        }

        // Étape 2 : Secours (Local / Whisper)
        try {
            List<Segment> segments = fallbackEngine.transcribe(audio, lang);
            log.info("Succès avec le moteur de secours [{}].", fallbackEngine.name());
            return new TranscriptionResult(segments, fallbackEngine.name());

        } catch (TranscriptionException e) {
            log.error("Échec critique : le moteur de secours [{}] a également échoué.", fallbackEngine.name());
            throw new TranscriptionException(
                    "Échec total de transcription. Moteurs testés : " 
                    + primaryEngine.name() + " et " + fallbackEngine.name(), e);
        }
    }

    /** Raccourci retournant uniquement la liste des segments */
    public List<Segment> transcribeSimple(Path audio, String lang) throws TranscriptionException {
        return transcribe(audio, lang).segments();
    }

    public TranscriptionEngine getPrimaryEngine() {
        return primaryEngine;
    }

    public TranscriptionEngine getFallbackEngine() {
        return fallbackEngine;
    }
}
