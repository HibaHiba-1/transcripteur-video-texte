package ma.ensa.transcripteur.export;

import ma.ensa.transcripteur.model.Segment;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

public interface SubtitleExporter {
    /**
     * Writes the segments in list order to the destination in UTF-8.
     *
     * @throws NullPointerException if the list, destination, a segment or its text is null
     * @throws IllegalArgumentException if a segment has negative or reversed timestamps
     * @throws IOException if writing to the destination fails
     */
    void export(List<Segment> segments, Path destination) throws IOException;
}

final class ExportValidation {
    private ExportValidation() {
    }

    static void validate(List<Segment> segments, Path destination) {
        Objects.requireNonNull(segments, "segments");
        Objects.requireNonNull(destination, "destination");

        int position = 1;
        for (Segment segment : segments) {
            Objects.requireNonNull(segment, "Null segment at position " + position);
            Objects.requireNonNull(segment.text(), "Null text at position " + position);
            if (segment.startMs() < 0 || segment.endMs() < segment.startMs()) {
                throw new IllegalArgumentException("Invalid timestamps at position " + position
                        + ": startMs=" + segment.startMs() + ", endMs=" + segment.endMs());
            }
            position++;
        }
    }
}
