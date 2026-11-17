package ma.ensa.transcripteur.audio;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public class AudioSplitter {

    private final String ffmpegPath;

    public AudioSplitter(String ffmpegPath) { this.ffmpegPath = ffmpegPath; }

    public List<AudioChunk> split(Path wav, int chunkSeconds) {
        Path dir = wav.getParent().resolve(wav.getFileName().toString().replace(".wav", "") + "_chunks");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new AudioExtractionException("Impossible de créer " + dir, e);
        }
        FfmpegAudioExtractor.runProcess(List.of(
                ffmpegPath, "-y", "-i", wav.toString(),
                "-f", "segment", "-segment_time", String.valueOf(chunkSeconds),
                "-c", "copy", dir.resolve("chunk_%03d.wav").toString()));

        try (Stream<Path> files = Files.list(dir)) {
            List<Path> sorted = files.filter(p -> p.toString().endsWith(".wav")).sorted().toList();
            List<AudioChunk> chunks = new ArrayList<>();
            for (int i = 0; i < sorted.size(); i++) {
                chunks.add(new AudioChunk(sorted.get(i), i * chunkSeconds * 1000L));
            }
            return chunks;
        } catch (IOException e) {
            throw new AudioExtractionException("Impossible de lister les morceaux", e);
        }
    }
}
