package ma.ensa.transcripteur.speechmatics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.ensa.transcripteur.model.Segment;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Transforme le JSON "json-v2" de Speechmatics en une liste de Segment
 * (une phrase = un segment, temps en millisecondes).
 */
public class TranscriptParser {

    private final ObjectMapper mapper = new ObjectMapper();

    public List<Segment> parse(String json) throws IOException {
        JsonNode results = mapper.readTree(json).path("results");

        List<Segment> segments = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        long startMs = -1;
        long endMs = 0;

        for (JsonNode item : results) {
            String type = item.path("type").asText();
            String content = item.path("alternatives").path(0).path("content").asText();

            if (type.equals("word")) {
                if (startMs < 0) {
                    startMs = toMs(item.path("start_time").asDouble());
                }
                if (text.length() > 0) {
                    text.append(' ');
                }
                text.append(content);
                endMs = toMs(item.path("end_time").asDouble());

            } else if (type.equals("punctuation")) {
                text.append(content);
                endMs = toMs(item.path("end_time").asDouble());

                if (item.path("is_eos").asBoolean() && startMs >= 0) {
                    segments.add(new Segment(startMs, endMs, text.toString()));
                    text.setLength(0);
                    startMs = -1;
                }
            }
        }

        // Si le texte ne finit pas par un point, on garde quand même la dernière phrase
        if (startMs >= 0 && text.length() > 0) {
            segments.add(new Segment(startMs, endMs, text.toString()));
        }

        return segments;
    }

    private static long toMs(double seconds) {
        return Math.round(seconds * 1000);
    }
}