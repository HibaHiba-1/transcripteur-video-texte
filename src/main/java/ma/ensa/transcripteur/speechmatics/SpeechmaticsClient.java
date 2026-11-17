package ma.ensa.transcripteur.speechmatics;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import ma.ensa.transcripteur.model.Segment;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Envoie un fichier audio à l'API Speechmatics (mode batch), attend la fin du job
 * puis renvoie le texte sous forme de segments horodatés.
 */
public class SpeechmaticsClient {

    public static final String EU1_URL = "https://eu1.asr.api.speechmatics.com/v2";

    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(15))
            .build();
    private final ObjectMapper mapper = new ObjectMapper();
    private final TranscriptParser parser = new TranscriptParser();

    private final String apiKey;
    private final String baseUrl;
    private final Duration pollInterval;
    private final Duration maxWait = Duration.ofMinutes(10);

    public SpeechmaticsClient(String apiKey) {
        this(apiKey, EU1_URL);
    }

    public SpeechmaticsClient(String apiKey, String baseUrl) {
        this(apiKey, baseUrl, Duration.ofSeconds(3));
    }

    // Visible seulement dans le package : sert aux tests (attente courte)
    SpeechmaticsClient(String apiKey, String baseUrl, Duration pollInterval) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("La clé API Speechmatics est vide");
        }
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.pollInterval = pollInterval;
    }

    /** Les 3 étapes : envoyer, attendre, récupérer. */
    public List<Segment> transcribe(Path audio, String lang) throws IOException, InterruptedException {
        String jobId = submit(audio, lang);
        waitUntilDone(jobId);
        String json = fetchTranscript(jobId);
        return parser.parse(json);
    }

    // Étape 1 : envoyer l'audio + la config, récupérer le numéro du job
    private String submit(Path audio, String lang) throws IOException, InterruptedException {
        ObjectNode config = mapper.createObjectNode();
        config.put("type", "transcription");
        config.putObject("transcription_config").put("language", lang);

        String boundary = "----sm" + UUID.randomUUID();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"config\"\r\n\r\n"
                + config + "\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"data_file\"; filename=\""
                + audio.getFileName() + "\"\r\n"
                + "Content-Type: application/octet-stream\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(Files.readAllBytes(audio));
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/jobs/"))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .timeout(Duration.ofMinutes(2))
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();

        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        check(response);
        return mapper.readTree(response.body()).path("id").asText();
    }

    // Étape 2 : demander "c'est prêt ?" toutes les 3 secondes
    private void waitUntilDone(String jobId) throws IOException, InterruptedException {
        long deadline = System.nanoTime() + maxWait.toNanos();
        while (true) {
            HttpResponse<String> response = get("/jobs/" + jobId);
            String status = mapper.readTree(response.body()).path("job").path("status").asText();

            if (status.equals("done")) {
                return;
            }
            if (status.equals("rejected") || status.equals("deleted") || status.equals("expired")) {
                throw new IOException("Le job " + jobId + " a échoué (statut : " + status + ")");
            }
            if (System.nanoTime() > deadline) {
                throw new IOException("Délai dépassé pour le job " + jobId);
            }
            Thread.sleep(pollInterval.toMillis());
        }
    }

    // Étape 3 : télécharger le JSON avec les horodatages
    private String fetchTranscript(String jobId) throws IOException, InterruptedException {
        return get("/jobs/" + jobId + "/transcript?format=json-v2").body();
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .header("Authorization", "Bearer " + apiKey)
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        check(response);
        return response;
    }

    private static void check(HttpResponse<String> response) throws IOException {
        int status = response.statusCode();
        if (status < 200 || status >= 300) {
            throw new IOException("Speechmatics a répondu " + status + " : " + response.body());
        }
    }
}