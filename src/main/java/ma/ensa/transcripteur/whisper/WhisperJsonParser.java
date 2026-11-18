package ma.ensa.transcripteur.whisper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.ensa.transcripteur.model.Segment;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Convertit le JSON produit par whisper-cli (option -oj) en segments. */
public final class WhisperJsonParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private WhisperJsonParser() {
    }

    public static List<Segment> parse(Path jsonFile) throws IOException {
        return toSegments(MAPPER.readTree(jsonFile.toFile()));
    }

    public static List<Segment> parse(String json) throws IOException {
        return toSegments(MAPPER.readTree(json));
    }

    private static List<Segment> toSegments(JsonNode root) throws IOException {
        JsonNode items = root.path("transcription");
        if (!items.isArray()) {
            throw new IOException("JSON Whisper invalide : champ 'transcription' absent");
        }
        List<Segment> segments = new ArrayList<>();
        for (JsonNode item : items) {
            String text = item.path("text").asText("").trim();
            if (text.isEmpty()) {
                continue;
            }
            long start = item.path("offsets").path("from").asLong();
            long end = item.path("offsets").path("to").asLong();
            segments.add(new Segment(start, end, text));
        }
        return segments;
    }
}