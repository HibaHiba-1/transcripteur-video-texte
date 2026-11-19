package ma.ensa.transcripteur.export;

import ma.ensa.transcripteur.model.Segment;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class TxtExporter implements SubtitleExporter {
    @Override
    public void export(List<Segment> segments, Path destination) throws IOException {
        ExportValidation.validate(segments, destination);

        try (BufferedWriter writer = Files.newBufferedWriter(destination, StandardCharsets.UTF_8)) {
            for (Segment segment : segments) {
                writer.write(segment.text());
                writer.write('\n');
            }
        }
    }
}
