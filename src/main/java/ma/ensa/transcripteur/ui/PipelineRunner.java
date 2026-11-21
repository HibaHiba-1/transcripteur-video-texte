package ma.ensa.transcripteur.ui;

import ma.ensa.transcripteur.audio.AudioExtractor;
import ma.ensa.transcripteur.audio.FfmpegAudioExtractor;
import ma.ensa.transcripteur.engine.TranscriptionException;
import ma.ensa.transcripteur.importer.LocalFileImporter;
import ma.ensa.transcripteur.importer.MediaImporter;
import ma.ensa.transcripteur.importer.YtDlpImporter;
import ma.ensa.transcripteur.model.JobStatus;
import ma.ensa.transcripteur.model.Segment;
import ma.ensa.transcripteur.service.TranscriptionService;
import ma.ensa.transcripteur.speechmatics.SpeechmaticsEngine;
import ma.ensa.transcripteur.whisper.WhisperLocalEngine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Vrai pipeline : import (lien ou fichier) -> extraction audio -> transcription.
 * Remplace FakeTranscriptionRunner derrière le bouton « Transcrire ».
 */
public class PipelineRunner implements TranscriptionRunner {

    /** Ce dont le pipeline a besoin pour transcrire un audio (TranscriptionService, Whisper ou Speechmatics). */
    @FunctionalInterface
    public interface AudioTranscriber {
        List<Segment> transcribe(Path audio, String lang) throws TranscriptionException;
    }

    private static final Set<String> AUDIO_EXTENSIONS = Set.of("wav", "mp3", "m4a", "aac", "flac", "ogg");

    private final MediaImporter urlImporter;
    private final MediaImporter fileImporter;
    private final AudioExtractor audioExtractor;
    private final Supplier<AudioTranscriber> transcriberSupplier;

    public PipelineRunner(MediaImporter urlImporter, MediaImporter fileImporter,
                          AudioExtractor audioExtractor, Supplier<AudioTranscriber> transcriberSupplier) {
        this.urlImporter = urlImporter;
        this.fileImporter = fileImporter;
        this.audioExtractor = audioExtractor;
        this.transcriberSupplier = transcriberSupplier;
    }

    /** Pipeline réel avec les classes des autres rôles ; les moteurs sont choisis au lancement d'une transcription. */
    public static PipelineRunner createDefault() {
        return new PipelineRunner(new YtDlpImporter(), new LocalFileImporter(),
                new FfmpegAudioExtractor(), PipelineRunner::transcriberFromEnvironment);
    }

    @Override
    public List<Segment> run(String source, String lang, Consumer<JobStatus> status) throws Exception {
        // On vérifie la configuration des moteurs d'abord, pour ne pas télécharger une vidéo pour rien.
        AudioTranscriber transcriber = transcriberSupplier.get();

        Path media;
        if (isUrl(source)) {
            status.accept(JobStatus.TELECHARGEMENT);
            media = urlImporter.importMedia(source.trim());
        } else {
            media = locateLocalMedia(source);
        }

        status.accept(JobStatus.EXTRACTION);
        Path audio = audioExtractor.extract(media);

        status.accept(JobStatus.TRANSCRIPTION);
        List<Segment> segments = transcriber.transcribe(audio, lang);

        status.accept(JobStatus.TERMINE);
        return segments;
    }

    private static boolean isUrl(String source) {
        String s = source.trim().toLowerCase(Locale.ROOT);
        return s.startsWith("http://") || s.startsWith("https://");
    }

    private Path locateLocalMedia(String source) throws IOException {
        String cleaned = source.trim();
        // « Copier en tant que chemin » de Windows ajoute des guillemets
        if (cleaned.length() > 1 && cleaned.startsWith("\"") && cleaned.endsWith("\"")) {
            cleaned = cleaned.substring(1, cleaned.length() - 1);
        }
        Path path;
        try {
            path = Path.of(cleaned).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            throw new IOException("Chemin invalide : " + cleaned, e);
        }
        // LocalFileImporter ne connaît que les vidéos : un fichier audio passe directement à ffmpeg
        if (AUDIO_EXTENSIONS.contains(extensionOf(path))) {
            if (!Files.isRegularFile(path)) {
                throw new IOException("Fichier introuvable : " + path);
            }
            return path;
        }
        return fileImporter.importMedia(cleaned);
    }

    private static String extensionOf(Path path) {
        String name = path.getFileName() == null ? "" : path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** SM_KEY + Whisper : Speechmatics puis secours Whisper. Un seul des deux : ce moteur seul. */
    private static AudioTranscriber transcriberFromEnvironment() {
        String key = System.getenv("SM_KEY");
        boolean hasSpeechmatics = notBlank(key);
        boolean hasWhisper = notBlank(System.getenv("WHISPER_CLI")) && notBlank(System.getenv("WHISPER_MODEL"));

        if (hasSpeechmatics && hasWhisper) {
            TranscriptionService service =
                    new TranscriptionService(new SpeechmaticsEngine(key), WhisperLocalEngine.fromEnv());
            return service::transcribeSimple;
        }
        if (hasWhisper) {
            return WhisperLocalEngine.fromEnv()::transcribe;
        }
        if (hasSpeechmatics) {
            return new SpeechmaticsEngine(key)::transcribe;
        }
        throw new IllegalStateException(
                "Aucun moteur de transcription configuré : définir WHISPER_CLI et WHISPER_MODEL "
                + "(et SM_KEY pour utiliser Speechmatics).");
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}