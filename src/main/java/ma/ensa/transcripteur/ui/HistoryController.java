package ma.ensa.transcripteur.ui;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.FileChooser;
import ma.ensa.transcripteur.export.SrtExporter;
import ma.ensa.transcripteur.export.TxtExporter;
import ma.ensa.transcripteur.model.HistoryEntry;
import ma.ensa.transcripteur.model.Segment;
import ma.ensa.transcripteur.repository.TranscriptRepository;

import java.awt.Desktop;
import java.io.File;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Contrôleur de HistoryView.fxml : onglet Historique. */
public class HistoryController {

    private final TranscriptRepository repository;

    /** Toutes les entrées chargées depuis la base (source de vérité du filtre). */
    private final ObservableList<HistoryEntry> allEntries = FXCollections.observableArrayList();

    @FXML private TextField filterField;
    @FXML private Label statusLabel;
    @FXML private Button refreshButton;
    @FXML private Button deleteButton;
    @FXML private Button exportSrtButton;
    @FXML private Button exportTxtButton;
    @FXML private Button openAtButton;
    @FXML private TableView<HistoryEntry> historyTable;
    @FXML private TableColumn<HistoryEntry, String> sourceCol;
    @FXML private TableColumn<HistoryEntry, String> langCol;
    @FXML private TableColumn<HistoryEntry, String> engineCol;
    @FXML private TableColumn<HistoryEntry, String> segmentsCol;
    @FXML private TableColumn<HistoryEntry, String> dateCol;
    @FXML private TableColumn<HistoryEntry, String> durationCol;
    @FXML private TableColumn<HistoryEntry, String> statusCol;
    @FXML private Label transcriptTitleLabel;
    @FXML private ListView<Segment> segmentList;

    public HistoryController(TranscriptRepository repository) {
        this.repository = Objects.requireNonNull(repository, "Le dépôt est obligatoire");
    }

    @FXML
    private void initialize() {
        // ── Colonnes ──────────────────────────────────────────────────────────
        sourceCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(displaySource(c.getValue())));
        langCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(nullToEmpty(c.getValue().language())));
        engineCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(nullToEmpty(c.getValue().engineName())));
        segmentsCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().segmentCount() > 0 ? String.valueOf(c.getValue().segmentCount()) : "-"));
        dateCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(formatDate(c.getValue().importedAt())));
        durationCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(formatDuration(c.getValue().durationMs())));
        statusCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(nullToEmpty(c.getValue().status())));

        // ── Filtre live ───────────────────────────────────────────────────────
        FilteredList<HistoryEntry> filtered = new FilteredList<>(allEntries, e -> true);
        filterField.textProperty().addListener((obs, oldVal, newVal) -> {
            String lower = newVal == null ? "" : newVal.toLowerCase(Locale.ROOT).trim();
            filtered.setPredicate(e -> lower.isEmpty()
                    || displaySource(e).toLowerCase(Locale.ROOT).contains(lower));
            updateStatusLabel(filtered.size(), allEntries.size());
        });
        historyTable.setItems(filtered);

        // ── Sélection → charge les segments ───────────────────────────────────
        historyTable.getSelectionModel().selectedItemProperty().addListener((obs, old, entry) -> {
            if (entry == null) {
                resetDetail();
            } else {
                loadSegments(entry);
            }
        });

        // ── ListView des segments : chaque ligne = "[timestamp]  texte" ───────
        segmentList.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Segment s, boolean empty) {
                super.updateItem(s, empty);
                setText(empty || s == null ? null
                        : "[" + TimeFormat.format(s.startMs()) + "]  " + s.text());
            }
        });

        // ── Double-clic sur un segment → ouvre la source au bon instant ───────
        segmentList.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                openAtSelectedSegment();
            }
        });

        setActionsEnabled(false);
        refresh();
    }

    // ── Actions FXML ──────────────────────────────────────────────────────────

    @FXML
    private void refresh() {
        Task<List<HistoryEntry>> task = new Task<>() {
            @Override
            protected List<HistoryEntry> call() {
                return repository.findAllTranscripts();
            }
        };
        task.setOnSucceeded(e -> {
            allEntries.setAll(task.getValue());
            updateStatusLabel(historyTable.getItems().size(), allEntries.size());
        });
        task.setOnFailed(e -> statusLabel.setText("Impossible de charger l'historique."));
        startDaemon(task, "history-load");
    }

    @FXML
    private void deleteSelected() {
        HistoryEntry entry = historyTable.getSelectionModel().getSelectedItem();
        if (entry == null) return;

        new Alert(Alert.AlertType.CONFIRMATION,
                "Supprimer la transcription de « " + displaySource(entry) + " » ?\n"
                + "Cette action est irréversible.")
                .showAndWait()
                .filter(r -> r == ButtonType.OK)
                .ifPresent(r -> {
                    Task<Void> task = new Task<>() {
                        @Override
                        protected Void call() {
                            repository.deleteTranscript(entry.transcriptId());
                            return null;
                        }
                    };
                    task.setOnSucceeded(e -> {
                        resetDetail();
                        refresh();
                    });
                    task.setOnFailed(e -> showError("Échec de la suppression : " + task.getException().getMessage()));
                    startDaemon(task, "history-delete");
                });
    }

    @FXML
    void exportSrt() { exportSelected(new SrtExporter(), "srt", "Sous-titres SRT"); }

    @FXML
    void exportTxt() { exportSelected(new TxtExporter(), "txt", "Texte brut"); }

    @FXML
    void openAtSelectedSegment() {
        HistoryEntry entry = historyTable.getSelectionModel().getSelectedItem();
        Segment segment = segmentList.getSelectionModel().getSelectedItem();
        if (entry == null) return;

        // Si aucun segment sélectionné dans la liste, on ouvre au début (startMs = 0)
        long startMs = segment != null ? segment.startMs() : 0L;

        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                if (!Desktop.isDesktopSupported()) {
                    throw new UnsupportedOperationException("Ouverture non supportée sur ce système.");
                }
                String url = entry.mediaSource();
                if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                    String target = SearchController.buildTimestampedUrl(url, startMs);
                    Desktop.getDesktop().browse(URI.create(target));
                    return "Ouvert dans le navigateur à " + TimeFormat.format(startMs) + ".";
                }
                String localPath = entry.localPath();
                if (localPath != null && !localPath.isBlank()) {
                    Path p = Path.of(localPath);
                    if (!Files.exists(p)) throw new IllegalStateException("Fichier introuvable : " + p);
                    Desktop.getDesktop().open(p.toFile());
                    return "Fichier local ouvert (" + p.getFileName() + ").";
                }
                throw new IllegalStateException("Aucune source valide pour cette entrée.");
            }
        };
        task.setOnSucceeded(e -> statusLabel.setText(task.getValue()));
        task.setOnFailed(e -> showError("Impossible d'ouvrir la source : " + task.getException().getMessage()));
        startDaemon(task, "history-open");
    }

    // ── Chargement des segments ───────────────────────────────────────────────

    private void loadSegments(HistoryEntry entry) {
        setActionsEnabled(true);
        transcriptTitleLabel.setText(displaySource(entry)
                + "  •  " + nullToEmpty(entry.language())
                + "  •  " + formatDate(entry.importedAt())
                + "  •  " + entry.segmentCount() + " segments"
                + "  —  Double-clic sur un segment pour l'ouvrir");
        segmentList.setItems(FXCollections.observableArrayList()); // vide pendant le chargement

        Task<List<Segment>> task = new Task<>() {
            @Override
            protected List<Segment> call() {
                return repository.findSegments(entry.transcriptId());
            }
        };
        task.setOnSucceeded(e -> segmentList.setItems(
                FXCollections.observableArrayList(task.getValue())));
        task.setOnFailed(e -> statusLabel.setText("Impossible de charger les segments."));
        startDaemon(task, "history-read");
    }

    private void resetDetail() {
        setActionsEnabled(false);
        transcriptTitleLabel.setText("Sélectionne une entrée pour lire la transcription complète.");
        segmentList.setItems(FXCollections.observableArrayList());
    }

    private void setActionsEnabled(boolean enabled) {
        deleteButton.setDisable(!enabled);
        exportSrtButton.setDisable(!enabled);
        exportTxtButton.setDisable(!enabled);
        openAtButton.setDisable(!enabled);
    }

    // ── Export ────────────────────────────────────────────────────────────────

    private void exportSelected(ma.ensa.transcripteur.export.SubtitleExporter exporter,
                                String extension, String description) {
        HistoryEntry entry = historyTable.getSelectionModel().getSelectedItem();
        if (entry == null) return;

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Enregistrer la transcription");
        chooser.setInitialFileName("transcription." + extension);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(description, "*." + extension));
        File file = chooser.showSaveDialog(exportSrtButton.getScene().getWindow());
        if (file == null) return;

        Path destination = withExtension(file.toPath(), extension);
        List<Segment> segments = List.copyOf(segmentList.getItems());

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                List<Segment> toExport = segments.isEmpty()
                        ? repository.findSegments(entry.transcriptId())
                        : segments;
                exporter.export(toExport, destination);
                return null;
            }
        };
        task.setOnSucceeded(e -> statusLabel.setText("Exporté : " + destination));
        task.setOnFailed(e -> showError("Échec de l'export : " + task.getException().getMessage()));
        startDaemon(task, "history-export");
    }

    // ── Utilitaires ───────────────────────────────────────────────────────────

    private void updateStatusLabel(int visible, int total) {
        if (total == 0) {
            statusLabel.setText("Aucune transcription.");
        } else if (visible == total) {
            statusLabel.setText(total + " transcription(s) enregistrée(s).");
        } else {
            statusLabel.setText(visible + " / " + total + " transcription(s) affichée(s).");
        }
    }

    static String displaySource(HistoryEntry entry) {
        String url = entry.mediaSource();
        if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
            return url;
        }
        String path = entry.localPath();
        if (path != null && !path.isBlank()) {
            Path p = Path.of(path);
            return p.getFileName() != null ? p.getFileName().toString() : path;
        }
        return url == null ? "" : url;
    }

    private static String formatDuration(long ms) {
        if (ms <= 0) return "-";
        long s = ms / 1000;
        long m = s / 60;
        long h = m / 60;
        return h > 0
                ? String.format("%d h %02d min", h, m % 60)
                : String.format("%d min %02d s", m, s % 60);
    }

    private static String formatDate(String isoDate) {
        if (isoDate == null || isoDate.isBlank()) return "-";
        return isoDate.length() >= 10 ? isoDate.substring(0, 10) : isoDate;
    }

    private static String nullToEmpty(String s) { return s == null ? "" : s; }

    private static Path withExtension(Path path, String extension) {
        String name = path.getFileName().toString();
        return name.toLowerCase(Locale.ROOT).endsWith("." + extension)
                ? path : path.resolveSibling(name + "." + extension);
    }

    private static void startDaemon(Task<?> task, String name) {
        Thread t = new Thread(task, name);
        t.setDaemon(true);
        t.start();
    }

    private static void showError(String message) {
        Runnable dialog = () -> new Alert(Alert.AlertType.ERROR, message).showAndWait();
        if (Platform.isFxApplicationThread()) dialog.run();
        else Platform.runLater(dialog);
    }
}
