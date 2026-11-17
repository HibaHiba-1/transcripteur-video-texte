package ma.ensa.transcripteur.speechmatics;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import ma.ensa.transcripteur.model.Segment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Teste le client contre un faux serveur Speechmatics : aucun réseau, aucun crédit. */
class SpeechmaticsClientTest {

    private static final String GOOD_KEY = "good-key";

    private HttpServer server;
    private String baseUrl;
    private String transcriptJson;
    private final Deque<String> statuses = new ArrayDeque<>();

    @TempDir
    Path tempDir;

    @BeforeEach
    void startFakeServer() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/transcript.json")) {
            transcriptJson = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }

        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/v2/jobs", this::handle);
        server.start();
        baseUrl = "http://localhost:" + server.getAddress().getPort() + "/v2";
    }

    @AfterEach
    void stopFakeServer() {
        server.stop(0);
    }

    // Le faux Speechmatics : mêmes adresses et mêmes réponses que le vrai
    private void handle(HttpExchange exchange) throws IOException {
        exchange.getRequestBody().readAllBytes(); // on lit (et ignore) l'audio envoyé

        String auth = exchange.getRequestHeaders().getFirst("Authorization");
        if (!("Bearer " + GOOD_KEY).equals(auth)) {
            send(exchange, 401, "{\"error\":\"Unauthorized\"}");
            return;
        }

        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();

        if (method.equals("POST") && path.equals("/v2/jobs/")) {
            send(exchange, 201, "{\"id\":\"job1\"}");
        } else if (method.equals("GET") && path.equals("/v2/jobs/job1")) {
            String status = statuses.size() > 1 ? statuses.poll() : statuses.peek();
            send(exchange, 200, "{\"job\":{\"id\":\"job1\",\"status\":\"" + status + "\"}}");
        } else if (method.equals("GET") && path.equals("/v2/jobs/job1/transcript")) {
            send(exchange, 200, transcriptJson);
        } else {
            send(exchange, 404, "{\"error\":\"Not found\"}");
        }
    }

    private static void send(HttpExchange exchange, int code, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private Path fakeAudio() throws IOException {
        return Files.write(tempDir.resolve("audio.wav"), new byte[]{1, 2, 3});
    }

    private SpeechmaticsClient client(String key) {
        return new SpeechmaticsClient(key, baseUrl, Duration.ofMillis(50));
    }

    @Test
    void transcribeAttendLaFinDuJobPuisRenvoieLesSegments() throws Exception {
        statuses.add("running");
        statuses.add("running");
        statuses.add("done");

        List<Segment> segments = client(GOOD_KEY).transcribe(fakeAudio(), "fr");

        assertEquals(6, segments.size());
        assertEquals("Ensemble le français.", segments.get(0).text());
        assertEquals(29720, segments.get(5).endMs());
    }

    @Test
    void mauvaiseCleLeveUneIOExceptionAvecLeCode401() throws Exception {
        statuses.add("done");

        IOException e = assertThrows(IOException.class,
                () -> client("mauvaise-cle").transcribe(fakeAudio(), "fr"));

        assertTrue(e.getMessage().contains("401"), e.getMessage());
    }

    @Test
    void jobRejeteLeveUneIOException() throws Exception {
        statuses.add("running");
        statuses.add("rejected");

        IOException e = assertThrows(IOException.class,
                () -> client(GOOD_KEY).transcribe(fakeAudio(), "fr"));

        assertTrue(e.getMessage().contains("rejected"), e.getMessage());
    }

    @Test
    void cleVideEstRefusee() {
        assertThrows(IllegalArgumentException.class, () -> new SpeechmaticsClient(""));
    }
}