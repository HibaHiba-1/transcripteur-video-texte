package ma.ensa.transcripteur.whisper;

import ma.ensa.transcripteur.engine.TranscriptionEngine;
import ma.ensa.transcripteur.engine.TranscriptionException;
import ma.ensa.transcripteur.model.Segment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/** Moteur de secours : transcription locale avec whisper.cpp (whisper-cli). */
public class WhisperLocalEngine implements TranscriptionEngine {

    private static final Logger LOG = LoggerFactory.getLogger(WhisperLocalEngine.class);

    private final Path executable;
    private final Path model;
    private final Duration timeout;

    public WhisperLocalEngine(Path executable, Path model) {
        this(executable, model, Duration.ofMinutes(60));
    }

    public WhisperLocalEngine(Path executable, Path model, Duration timeout) {
        this.executable = executable;
        this.model = model;
        this.timeout = timeout;
    }

    /** Lit les chemins dans les variables d'environnement WHISPER_CLI et WHISPER_MODEL. */
    public static WhisperLocalEngine fromEnv() {
        String exe = System.getenv("WHISPER_CLI");
        String mdl = System.getenv("WHISPER_MODEL");
        if (exe == null || mdl == null) {
            throw new IllegalStateException("Définir les variables WHISPER_CLI et WHISPER_MODEL");
        }
        return new WhisperLocalEngine(Path.of(exe), Path.of(mdl));
    }

    @Override
    public List<Segment> transcribe(Path audio, String lang) throws TranscriptionException {
        checkExists(executable, "Exécutable whisper introuvable");
        checkExists(model, "Modèle whisper introuvable");
        checkExists(audio, "Fichier audio introuvable");

        Path tmpDir = null;
        try {
            tmpDir = Files.createTempDirectory("whisper-");
            Path outBase = tmpDir.resolve("result");

            List<String> cmd = List.of(
                    executable.toString(),
                    "-m", model.toString(),
                    "-f", audio.toString(),
                    "-l", lang,
                    "-oj",
                    "-of", outBase.toString());
            LOG.info("Lancement de whisper : {}", cmd);

            Process process = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            drainInBackground(process); // sans ça, le processus peut se bloquer

            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                throw new TranscriptionException("Whisper : délai dépassé (" + timeout.toMinutes() + " min)");
            }
            if (process.exitValue() != 0) {
                throw new TranscriptionException("Whisper a échoué (code " + process.exitValue() + ")");
            }
            return WhisperJsonParser.parse(tmpDir.resolve("result.json"));

        } catch (IOException e) {
            throw new TranscriptionException("Échec de la transcription Whisper : " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TranscriptionException("Transcription interrompue", e);
        } finally {
            deleteQuietly(tmpDir);
        }
    }

    @Override
    public String name() {
        return "whisper-local";
    }

    private static void checkExists(Path path, String message) throws TranscriptionException {
        if (path == null || !Files.exists(path)) {
            throw new TranscriptionException(message + " : " + path);
        }
    }

    private static void drainInBackground(Process process) {
        Thread.ofVirtual().start(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    LOG.debug("whisper> {}", line);
                }
            } catch (IOException ignored) {
                // le processus s'est terminé
            }
        });
    }

    private static void deleteQuietly(Path dir) {
        if (dir == null) {
            return;
        }
        try (Stream<Path> files = Files.walk(dir)) {
            files.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException ignored) {
            // nettoyage de fichiers temporaires : sans conséquence
        }
    }
}