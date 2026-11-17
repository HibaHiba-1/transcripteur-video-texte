package ma.ensa.transcripteur.audio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class FfmpegAudioExtractor implements AudioExtractor {

    private static final Logger log = LoggerFactory.getLogger(FfmpegAudioExtractor.class);

    /** Longueur maximale du nom de base du .wav  */
    private static final int MAX_BASE_NAME_LENGTH = 60;

    private final String ffmpegPath;  
    private final Path outputDir;
    private final boolean normalize;

    public FfmpegAudioExtractor(String ffmpegPath, Path outputDir, boolean normalize) {
        this.ffmpegPath = ffmpegPath;
        this.outputDir = outputDir;
        this.normalize = normalize;
    }

    public FfmpegAudioExtractor() {
        this(resolveFfmpegPath(),
             Path.of(System.getProperty("java.io.tmpdir"), "transcripteur-audio"),
             false);
    }

    /** Cherche le chemin de ffmpeg */
    static String resolveFfmpegPath() {
        String fromProperty = System.getProperty("ffmpeg.path");
        if (fromProperty != null && !fromProperty.isBlank()) return fromProperty;
        String fromEnv = System.getenv("FFMPEG_PATH");
        if (fromEnv != null && !fromEnv.isBlank()) return fromEnv;
        return "ffmpeg";
    }

    @Override
    public Path extract(Path video) {
        if (video == null || !Files.isRegularFile(video)) {
            throw new AudioExtractionException("Fichier vidéo introuvable : " + video);
        }
        try {
            Files.createDirectories(outputDir);
        } catch (IOException e) {
            throw new AudioExtractionException("Impossible de créer le dossier de sortie : " + outputDir, e);
        }

        Path audio = outputDir.resolve(buildOutputName(video));

        List<String> cmd = new ArrayList<>(List.of(
                ffmpegPath, "-y", "-i", video.toString(),
                "-vn", "-ac", "1", "-ar", "16000", "-c:a", "pcm_s16le"));
        if (normalize) {
            cmd.add("-af");
            cmd.add("loudnorm");
        }
        cmd.add(audio.toString());

        runProcess(cmd);

        try {
            if (!Files.exists(audio) || Files.size(audio) == 0) {
                throw new AudioExtractionException(
                        "ffmpeg n'a produit aucun audio (la vidéo a-t-elle une piste son ?) : " + video);
            }
        } catch (IOException e) {
            throw new AudioExtractionException("Impossible de lire le fichier audio produit", e);
        }
        log.info("Audio extrait : {}", audio);
        return audio;
    }

    /** Nom du .wav  */
    private static String buildOutputName(Path video) {
        String name = video.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        if (base.length() > MAX_BASE_NAME_LENGTH) {
            base = base.substring(0, MAX_BASE_NAME_LENGTH);
        }
        base = base.strip();
        if (base.isEmpty()) {
            base = "audio";
        }
        return base + "_" + System.currentTimeMillis() + ".wav";
    }

    
    static void runProcess(List<String> cmd) {
        log.debug("Commande : {}", cmd);
        Process process = null;
        Deque<String> lastLines = new ArrayDeque<>();
        try {
            process = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    log.trace(line);
                    lastLines.addLast(line);
                    if (lastLines.size() > 15) lastLines.removeFirst();
                }
            }
            int code = process.waitFor();
            if (code != 0) {
                throw new AudioExtractionException(
                        "ffmpeg a échoué (code " + code + ") :\n" + String.join("\n", lastLines));
            }
        } catch (IOException e) {
            throw new AudioExtractionException("Impossible de lancer ffmpeg (est-il installé / dans le PATH ?)", e);
        } catch (InterruptedException e) {
            if (process != null) process.destroyForcibly();   // annulation de la tâche
            Thread.currentThread().interrupt();
            throw new AudioExtractionException("Extraction annulée", e);
        }
    }
}