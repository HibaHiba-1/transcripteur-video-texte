package ma.ensa.transcripteur.export;

import ma.ensa.transcripteur.model.Segment;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

public final class SrtExporter implements SubtitleExporter {
    @Override
    public void export(List<Segment> segments, Path destination) throws IOException {
        ExportValidation.validate(segments, destination);

        try (BufferedWriter writer = Files.newBufferedWriter(destination, StandardCharsets.UTF_8)) {
            int number = 1;
            for (Segment segment : segments) {
                if (number > 1) {
                    writer.write('\n');
                }
                writer.write(Integer.toString(number));
                writer.write('\n');
                writer.write(formatTimestamp(segment.startMs()));
                writer.write(" --> ");
                writer.write(formatTimestamp(segment.endMs()));
                writer.write('\n');
                writer.write(segment.text());
                writer.write('\n');
                number++;
            }
        }
    }

    private static String formatTimestamp(long milliseconds) {
        long hours = milliseconds / 3_600_000;
        long minutes = milliseconds / 60_000 % 60;
        long seconds = milliseconds / 1_000 % 60;
        long fraction = milliseconds % 1_000;
        return String.format(Locale.ROOT, "%02d:%02d:%02d,%03d", hours, minutes, seconds, fraction);
    }
}
