package ma.ensa.transcripteur.ui;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import ma.ensa.transcripteur.export.TxtExporter;
import ma.ensa.transcripteur.model.JobStatus;
import ma.ensa.transcripteur.model.Segment;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.Mockito.*;

class TranscriptionControllerExportTest {
    private static final List<Segment> SEGMENTS = List.of(
            new Segment(2000, 3250, "Café ☕ 你好"),
            new Segment(0, 1000, "Été — مرحبا"));
    private static final String EXPECTED_TXT = "Été — مرحبا\nCafé ☕ 你好\n";

    @TempDir
    Path tempDir;

    private FXMLLoader view;

    @BeforeAll
    static void startJavaFx() throws InterruptedException {
        boolean linuxWithoutDisplay = System.getProperty("os.name").equalsIgnoreCase("Linux")
                && System.getenv("DISPLAY") == null;
        assumeFalse(linuxWithoutDisplay, "JavaFX nécessite un affichage X11");
        var ready = new CountDownLatch(1);
        Platform.startup(() -> {
            Platform.setImplicitExit(false);
            ready.countDown();
        });
        assertTrue(ready.await(10, TimeUnit.SECONDS));
    }

    @Test
    void exportsChronologicallyDespiteVisualSortAndRefreshesAfterNewTranscription() throws Exception {
        var runs = new AtomicInteger();
        loadView((source, lang, status) -> runs.incrementAndGet() == 1
                ? SEGMENTS : List.of(new Segment(0, 1000, "Nouveau résultat")));
        transcribe();
        await(() -> !node("exportSrtButton", Button.class).isDisabled());

        fx(() -> {
            @SuppressWarnings("unchecked")
            var table = (TableView<Segment>) node("table", TableView.class);
            var start = table.getColumns().getFirst();
            start.setSortType(TableColumn.SortType.DESCENDING);
            table.getSortOrder().setAll(List.of(start));
            table.sort();
            assertEquals(2000, table.getItems().getFirst().startMs());
            return null;
        });

        Path srt = tempDir.resolve("transcription.srt");
        chooseAndExport("exportSrtButton", srt);
        await(() -> exportStatus().contains(srt.toString()));
        assertEquals("""
                1
                00:00:00,000 --> 00:00:01,000
                Été — مرحبا

                2
                00:00:02,000 --> 00:00:03,250
                Café ☕ 你好
                """, Files.readString(srt));

        Path txt = tempDir.resolve("transcription.txt");
        chooseAndExport("exportTxtButton", txt);
        await(() -> exportStatus().contains(txt.toString()));
        assertEquals(EXPECTED_TXT, Files.readString(txt));

        transcribe();
        await(() -> !node("exportTxtButton", Button.class).isDisabled());
        Path refreshed = tempDir.resolve("nouvelle.txt");
        chooseAndExport("exportTxtButton", refreshed);
        await(() -> exportStatus().contains(refreshed.toString()));
        assertEquals("Nouveau résultat\n", Files.readString(refreshed));
    }

    @Test
    void exportCompletesWhileNewTranscriptionOwnsProgressLabel() throws Exception {
        var runs = new AtomicInteger();
        var releaseTranscription = new CountDownLatch(1);
        var releaseExport = new CountDownLatch(1);
        var exportStarted = new CountDownLatch(1);
        Path destination = tempDir.resolve("concurrent.txt");
        TxtExporter delegate = new TxtExporter();
        loadView((source, lang, status) -> {
            status.accept(JobStatus.TRANSCRIPTION);
            if (runs.incrementAndGet() == 2 && !releaseTranscription.await(15, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Transcription simulée bloquée");
            }
            return SEGMENTS;
        });

        try {
            transcribe();
            await(() -> !node("exportTxtButton", Button.class).isDisabled());
            fx(() -> {
                try (var chooser = mockChooser(destination);
                     var exporters = mockConstruction(TxtExporter.class, (exporter, context) ->
                             doAnswer(call -> {
                                 exportStarted.countDown();
                                 assertTrue(releaseExport.await(15, TimeUnit.SECONDS));
                                 delegate.export(call.getArgument(0), call.getArgument(1));
                                 return null;
                             }).when(exporter).export(anyList(), any(Path.class)))) {
                    node("exportTxtButton", Button.class).fire();
                }
                return null;
            });
            assertTrue(exportStarted.await(10, TimeUnit.SECONDS));
            transcribe();
            await(() -> node("statusLabel", Label.class).textProperty().isBound()
                    && node("statusLabel", Label.class).getText().equals("Transcription en cours…"));

            releaseExport.countDown();
            await(() -> exportStatus().contains(destination.toString()));
            assertEquals(EXPECTED_TXT, Files.readString(destination));
            assertTrue(fx(() -> node("statusLabel", Label.class).textProperty().isBound()));
            assertEquals("Transcription en cours…", fx(() -> node("statusLabel", Label.class).getText()));

            releaseTranscription.countDown();
            await(() -> node("statusLabel", Label.class).getText().startsWith("Terminé"));
        } finally {
            releaseExport.countDown();
            releaseTranscription.countDown();
        }
    }

    @Test
    void handlesCancelledFileChooserAndReportsWriteFailure() throws Exception {
        loadView((source, lang, status) -> SEGMENTS);
        transcribe();
        await(() -> !node("exportTxtButton", Button.class).isDisabled());

        chooseAndExport("exportTxtButton", null);
        assertEquals("", fx(this::exportStatus));
        try (var files = Files.list(tempDir)) {
            assertEquals(0, files.count());
        }

        Path inaccessible = tempDir.resolve("dossier-absent").resolve("export.txt");
        chooseAndExport("exportTxtButton", inaccessible);
        await(() -> Window.getWindows().stream()
                .anyMatch(window -> window.getScene().getRoot() instanceof DialogPane));
        String message = fx(() -> {
            Window dialog = Window.getWindows().stream()
                    .filter(window -> window.getScene().getRoot() instanceof DialogPane)
                    .findFirst().orElseThrow();
            try {
                return ((DialogPane) dialog.getScene().getRoot()).getContentText();
            } finally {
                dialog.hide();
            }
        });
        assertTrue(message.startsWith("Échec de l'export"));
        assertFalse(Files.exists(inaccessible));
    }

    private void loadView(TranscriptionRunner runner) throws Exception {
        fx(() -> {
            view = new FXMLLoader(TranscriptionController.class.getResource("TranscriptionView.fxml"));
            view.setControllerFactory(type -> new TranscriptionController(runner));
            new Scene(view.load());
            node("sourceField", TextField.class).setText("simulation");
            return null;
        });
    }

    private void transcribe() throws Exception {
        fx(() -> {
            node("transcribeButton", Button.class).fire();
            return null;
        });
    }

    private void chooseAndExport(String button, Path destination) throws Exception {
        fx(() -> {
            try (var chooser = mockChooser(destination)) {
                node(button, Button.class).fire();
            }
            return null;
        });
    }

    private static org.mockito.MockedConstruction<FileChooser> mockChooser(Path destination) {
        return mockConstruction(FileChooser.class, (chooser, context) -> {
            when(chooser.getExtensionFilters()).thenReturn(FXCollections.observableArrayList());
            when(chooser.showSaveDialog(nullable(Window.class)))
                    .thenReturn(destination == null ? null : destination.toFile());
        });
    }

    private String exportStatus() {
        return node("exportStatusLabel", Label.class).getText();
    }

    private <T> T node(String id, Class<T> type) {
        return type.cast(view.getNamespace().get(id));
    }

    private static <T> T fx(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }

    private static void await(Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        do {
            if (fx(condition)) {
                return;
            }
            Thread.sleep(25);
        } while (System.nanoTime() < deadline);
        fail("La mise à jour JavaFX attendue n'a pas eu lieu");
    }
}
