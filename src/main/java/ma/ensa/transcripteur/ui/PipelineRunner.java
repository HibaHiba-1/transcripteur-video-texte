package ma.ensa.transcripteur.ui;

import ma.ensa.transcripteur.audio.AudioExtractor;
import ma.ensa.transcripteur.audio.FfmpegAudioExtractor;
import ma.ensa.transcripteur.engine.TranscriptionEngine;
import ma.ensa.transcripteur.engine.TranscriptionException;
import ma.ensa.transcripteur.importer.LocalFileImporter;
import ma.ensa.transcripteur.importer.MediaImporter;
import ma.ensa.transcripteur.importer.YtDlpImporter;
import ma.ensa.transcripteur.model.JobStatus;
import ma.ensa.transcripteur.model.Media;
import ma.ensa.transcripteur.model.Segment;
import ma.ensa.transcripteur.model.Transcript;
import ma.ensa.transcripteur.repository.TranscriptRepository;
import ma.ensa.transcripteur.service.TranscriptionService;
import ma.ensa.transcripteur.service.TranscriptionService.TranscriptionResult;
import ma.ensa.transcripteur.speechmatics.SpeechmaticsEngine;
import ma.ensa.transcripteur.whisper.WhisperLocalEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Vrai pipeline : import (lien ou fichier) -> extraction audio -> transcription -> enregistrement en base.
 * Remplace FakeTranscriptionRunner derrière le bouton « Transcrire ».
 */
public class PipelineRunner implements TranscriptionRunner {

    private static final Logger log = LoggerFactory.getLogger(PipelineRunner.class);

    /** Ce dont le pipeline a besoin pour transcrire un audio : les segments et le nom du moteur qui a répondu. */
    @FunctionalInterface
    public interface AudioTranscriber {
        TranscriptionResult transcribe(Path audio, String lang) throws TranscriptionException;
    }

    private static final Set<String> AUDIO_EXTENSIONS = Set.of("wav", "mp3", "m4a", "aac", "flac", "ogg");

    private final MediaImporter urlImporter;
    private final MediaImporter fileImporter;
    private final AudioExtractor audioExtractor;
    private final Supplier<AudioTranscriber> transcriberSupplier;
    private final TranscriptRepository repository;

    public PipelineRunner(MediaImporter urlImporter, MediaImporter fileImporter,
                          AudioExtractor audioExtractor, Supplier<AudioTranscriber> transcriberSupplier,
                          TranscriptRepository repository) {
        this.urlImporter = urlImporter;
        this.fileImporter = fileImporter;
        this.audioExtractor = audioExtractor;
        this.transcriberSupplier = transcriberSupplier;
        this.repository = Objects.requireNonNull(repository, "Le dépôt de transcriptions est requis");
    }

    /** Pipeline réel avec les classes des autres rôles ; les moteurs sont choisis au lancement d'une transcription. */
    public static PipelineRunner createDefault(TranscriptRepository repository) {
        return new PipelineRunner(new YtDlpImporter(), new LocalFileImporter(),
                new FfmpegAudioExtractor(), PipelineRunner::transcriberFromEnvironment, repository);
    }

    @Override
    public List<Segment> run(String source, String lang, Consumer<JobStatus> status) throws Exception {
        // On vérifie la configuration des moteurs d'abord, pour ne pas télécharger une vidéo pour rien.
        AudioTranscriber transcriber = transcriberSupplier.get();

        boolean fromUrl = isUrl(source);
        Path media;
        if (fromUrl) {
            status.accept(JobStatus.TELECHARGEMENT);
            media = urlImporter.importMedia(source.trim());
        } else {
            media = locateLocalMedia(source);
        }

        status.accept(JobStatus.EXTRACTION);
        Path audio = audioExtractor.extract(media);

        status.accept(JobStatus.TRANSCRIPTION);
        TranscriptionResult result = transcriber.transcribe(audio, lang);

        saveQuietly(fromUrl ? source.trim() : null, media, lang, result);

        status.accept(JobStatus.TERMINE);
        return result.segments();
    }

    /** Un échec d'enregistrement ne doit pas faire perdre le texte déjà obtenu : on le signale dans les logs. */
    private void saveQuietly(String sourceUrl, Path media, String lang, TranscriptionResult result) {
        try {
            // Durée approximative : fin du dernier segment
            long durationMs = result.segments().stream().mapToLong(Segment::endMs).max().orElse(0);
            long mediaId = repository.saveMedia(
                    new Media(0, sourceUrl, media.toString(), durationMs, Instant.now().toString()));
            long transcriptId = repository.save(
                    new Transcript(0, mediaId, lang, result.engineName(), JobStatus.TERMINE), result.segments());
            log.info("Transcription enregistrée en base (id {}, moteur {})", transcriptId, result.engineName());
        } catch (RuntimeException e) {
            log.warn("Transcription terminée mais non enregistrée en base : {}", e.getMessage(), e);
        }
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
            return service::transcribe;
        }
        if (hasWhisper) {
            return single(WhisperLocalEngine.fromEnv());
        }
        if (hasSpeechmatics) {
            return single(new SpeechmaticsEngine(key));
        }
        throw new IllegalStateException(
                "Aucun moteur de transcription configuré : définir WHISPER_CLI et WHISPER_MODEL "
                + "(et SM_KEY pour utiliser Speechmatics).");
    }

    private static AudioTranscriber single(TranscriptionEngine engine) {
        return (audio, lang) -> new TranscriptionResult(engine.transcribe(audio, lang), engine.name());
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}