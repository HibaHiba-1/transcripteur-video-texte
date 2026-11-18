package ma.ensa.transcripteur.export;

import ma.ensa.transcripteur.model.Segment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TxtExporterTest {
    private final SubtitleExporter exporter = new TxtExporter();

    @TempDir
    Path tempDir;

    @Test
    void exportsSegmentsInListOrderWithUnicode() throws IOException {
        Path destination = tempDir.resolve("transcription.txt");
        List<Segment> segments = List.of(
                new Segment(2000, 3000, "  Café ☕  "),
                new Segment(0, 1000, "مرحبا — 你好"));

        exporter.export(segments, destination);

        assertEquals("  Café ☕  \nمرحبا — 你好\n", Files.readString(destination));
    }

    @Test
    void exportsEmptyListAsEmptyFile() throws IOException {
        Path destination = tempDir.resolve("empty.txt");

        exporter.export(List.of(), destination);

        assertEquals("", Files.readString(destination));
    }

    @Test
    void rejectsNullList() {
        Path destination = tempDir.resolve("null-list.txt");

        assertThrows(NullPointerException.class, () -> exporter.export(null, destination));
        assertFalse(Files.exists(destination));
    }

    @Test
    void rejectsNullDestination() {
        assertThrows(NullPointerException.class, () -> exporter.export(List.of(), null));
    }

    @Test
    void rejectsNullSegmentBeforeCreatingFile() {
        Path destination = tempDir.resolve("null-segment.txt");
        List<Segment> segments = Arrays.asList(new Segment(0, 1, "Valide"), null);

        assertThrows(NullPointerException.class, () -> exporter.export(segments, destination));
        assertFalse(Files.exists(destination));
    }

    @ParameterizedTest
    @CsvSource({"-1, 10", "0, -1", "20, 10"})
    void rejectsInvalidTimestampsWithoutOverwritingFile(long startMs, long endMs) throws IOException {
        Path destination = tempDir.resolve("invalid-time.txt");
        Files.writeString(destination, "Contenu existant");
        List<Segment> segments = List.of(new Segment(startMs, endMs, "Invalide"));

        assertThrows(IllegalArgumentException.class, () -> exporter.export(segments, destination));
        assertEquals("Contenu existant", Files.readString(destination));
    }

    @Test
    void replacesExistingFile() throws IOException {
        Path destination = tempDir.resolve("existing.txt");
        Files.writeString(destination, "Ancien contenu ".repeat(10));

        exporter.export(List.of(new Segment(0, 0, "Nouveau")), destination);

        assertEquals("Nouveau\n", Files.readString(destination));
    }

    @Test
    void reportsIoFailureWhenParentDirectoryIsMissing() {
        Path destination = tempDir.resolve("missing").resolve("transcription.txt");
        List<Segment> segments = List.of(new Segment(0, 1000, "Texte"));

        assertThrows(IOException.class, () -> exporter.export(segments, destination));
    }
}
