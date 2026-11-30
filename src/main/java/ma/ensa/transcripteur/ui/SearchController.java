package ma.ensa.transcripteur.ui;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import ma.ensa.transcripteur.model.SearchHit;
import ma.ensa.transcripteur.model.Segment;
import ma.ensa.transcripteur.repository.TranscriptRepository;

import java.awt.Desktop;
import java.io.BufferedWriter;
import java.io.File;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

/** Contrôleur de SearchView.fxml : recherche plein texte, contexte et actions rapides. */
public class SearchController {

    private static final String ALL_LANGUAGES = "Toutes";
    private static final String SORT_RELEVANCE = "Pertinence";
    private static final String SORT_CHRONOLOGICAL = "Chronologique";
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private static final int CONTEXT_RADIUS = 2;

    private final TranscriptRepository repository;
    private final PauseTransition debounce = new PauseTransition(Duration.millis(280));
    private final AtomicLong searchGeneration = new AtomicLong();
    private final AtomicLong contextGeneration = new AtomicLong();

    private String activeQuery = "";

    @FXML private TextField searchField;
    @FXML private Button clearButton;
    @FXML private ComboBox<String> languageFilter;
    @FXML private ComboBox<String> sortBox;
    @FXML private Button searchButton;
    @FXML private Label statusLabel;
    @FXML private Button exportButton;
    @FXML private TableView<SearchHit> resultsTable;
    @FXML private TableColumn<SearchHit, String> mediaCol;
    @FXML private TableColumn<SearchHit, String> langCol;
    @FXML private TableColumn<SearchHit, String> startCol;
    @FXML private TableColumn<SearchHit, String> endCol;
    @FXML private TableColumn<SearchHit, String> textCol;
    @FXML private Label contextTitleLabel;
    @FXML private Button copyButton;
    @FXML private Button openMediaButton;
    @FXML private TextFlow contextFlow;

    public SearchController(TranscriptRepository repository) {
        this.repository = Objects.requireNonNull(repository, "Le dépôt est obligatoire");
    }

    @FXML
    private void initialize() {
        languageFilter.setItems(FXCollections.observableArrayList(ALL_LANGUAGES, "fr", "en", "ar"));
        languageFilter.setValue(ALL_LANGUAGES);

        sortBox.setItems(FXCollections.observableArrayList(SORT_RELEVANCE, SORT_CHRONOLOGICAL));
        sortBox.setValue(SORT_RELEVANCE);

        configureColumns();
        configureListeners();

        exportButton.setDisable(true);
        setContextActionsEnabled(false);
    }

    private void configureColumns() {
        mediaCol.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(displaySourceName(cell.getValue())));
        mediaCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setTooltip(null);
                } else {
                    setText(item);
                    SearchHit hit = getTableRow() == null ? null : getTableRow().getItem();
                    setTooltip(hit != null ? new Tooltip(hit.mediaSource()) : null);
                }
            }
        });

        langCol.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(cell.getValue().language() == null ? "" : cell.getValue().language()));
        startCol.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(TimeFormat.format(cell.getValue().startMs())));
        endCol.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(TimeFormat.format(cell.getValue().endMs())));

        textCol.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().text()));
        textCol.setCellFactory(col -> new HighlightCell());
        textCol.prefWidthProperty().bind(Bindings.max(240.0,
                resultsTable.widthProperty()
                        .subtract(mediaCol.widthProperty())
                        .subtract(langCol.widthProperty())
                        .subtract(startCol.widthProperty())
                        .subtract(endCol.widthProperty())
                        .subtract(24)));
    }

    private void configureListeners() {
        debounce.setOnFinished(e -> search());
        searchField.textProperty().addListener((obs, oldVal, newVal) -> debounce.playFromStart());
        languageFilter.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (!searchField.getText().isBlank()) {
                search();
            }
        });
        sortBox.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (!searchField.getText().isBlank()) {
                search();
            }
        });

        resultsTable.getSelectionModel().selectedItemProperty().addListener((obs, oldHit, newHit) -> {
            if (newHit == null) {
                resetContextPane();
            } else {
                loadContext(newHit);
            }
        });

        // Double-clic sur un résultat : ouvre directement la vidéo/audio au bon moment
        resultsTable.setRowFactory(tv -> {
            TableRow<SearchHit> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    openSelectedMedia();
                }
            });
            return row;
        });
    }

    @FXML
    private void search() {
        debounce.stop();
        String query = searchField.getText().trim();

        if (query.isEmpty()) {
            searchGeneration.incrementAndGet();
            activeQuery = "";
            resultsTable.getItems().clear();
            exportButton.setDisable(true);
            resetContextPane();
            statusLabel.setText("Saisis un mot ou une expression à rechercher.");
            return;
        }

        String selectedLang = languageFilter.getValue();
        String langParam = ALL_LANGUAGES.equals(selectedLang) ? null : selectedLang;
        boolean byRelevance = SORT_RELEVANCE.equals(sortBox.getValue());
        long generation = searchGeneration.incrementAndGet();

        statusLabel.setText("Recherche en cours…");

        Task<List<SearchHit>> task = new Task<>() {
            @Override
            protected List<SearchHit> call() {
                return repository.search(query, langParam, byRelevance);
            }
        };

        task.setOnSucceeded(e -> {
            if (generation != searchGeneration.get()) {
                return; // une recherche plus récente a déjà remplacé celle-ci
            }
            List<SearchHit> results = task.getValue();
            activeQuery = query;
            resultsTable.setItems(FXCollections.observableArrayList(results));
            exportButton.setDisable(results.isEmpty());

            if (results.isEmpty()) {
                resetContextPane();
                statusLabel.setText("Aucun résultat trouvé.");
            } else {
                resultsTable.getSelectionModel().selectFirst();
                statusLabel.setText(results.size() + " passage(s) trouvé(s).");
            }
        });

        task.setOnFailed(e -> {
            if (generation != searchGeneration.get()) {
                return;
            }
            statusLabel.setText("La recherche a échoué.");
            Throwable error = task.getException();
            String message = error == null || error.getMessage() == null ? String.valueOf(error) : error.getMessage();
            showError("Impossible d'effectuer la recherche : " + message);
        });

        startDaemon(task, "search-query");
    }

    @FXML
    private void clearSearch() {
        searchField.clear();
        search();
        searchField.requestFocus();
    }

    @FXML
    private void copySelected() {
        SearchHit hit = resultsTable.getSelectionModel().getSelectedItem();
        if (hit == null) {
            return;
        }
        String formatted = "[" + TimeFormat.format(hit.startMs()) + "] " + hit.text();
        ClipboardContent content = new ClipboardContent();
        content.putString(formatted);
        Clipboard.getSystemClipboard().setContent(content);
        statusLabel.setText("Extrait copié dans le presse-papiers.");
    }

    @FXML
    private void openSelectedMedia() {
        SearchHit hit = resultsTable.getSelectionModel().getSelectedItem();
        if (hit == null) {
            return;
        }

        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                if (!Desktop.isDesktopSupported()) {
                    throw new UnsupportedOperationException("L'ouverture de liens ou fichiers n'est pas supportée ici.");
                }
                if (hit.sourceUrl() != null && !hit.sourceUrl().isBlank()) {
                    String targetUrl = buildTimestampedUrl(hit.sourceUrl(), hit.startMs());
                    Desktop.getDesktop().browse(URI.create(targetUrl));
                    return "Source ouverte dans le navigateur à " + TimeFormat.format(hit.startMs()) + ".";
                }
                if (hit.localPath() != null && !hit.localPath().isBlank()) {
                    Path path = Path.of(hit.localPath());
                    if (!Files.exists(path)) {
                        throw new IllegalStateException("Fichier local introuvable : " + path);
                    }
                    Desktop.getDesktop().open(path.toFile());
                    return "Fichier local ouvert (" + path.getFileName() + ").";
                }
                throw new IllegalStateException("Aucune URL ni fichier local associé à ce résultat.");
            }
        };

        task.setOnSucceeded(e -> statusLabel.setText(task.getValue()));
        task.setOnFailed(e -> {
            Throwable err = task.getException();
            showError("Impossible d'ouvrir la source : " + (err != null ? err.getMessage() : "erreur inconnue"));
        });

        startDaemon(task, "open-media");
    }

    @FXML
    private void exportResults() {
        List<SearchHit> hits = List.copyOf(resultsTable.getItems());
        if (hits.isEmpty()) {
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Exporter les résultats de recherche");
        chooser.setInitialFileName("resultats-recherche.txt");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Texte brut", "*.txt"));
        File file = chooser.showSaveDialog(exportButton.getScene().getWindow());
        if (file == null) {
            return;
        }
        Path destination = withTxtExtension(file.toPath());

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                try (BufferedWriter writer = Files.newBufferedWriter(destination, StandardCharsets.UTF_8)) {
                    for (SearchHit hit : hits) {
                        writer.write(String.format("[%s] [%s - %s] %s%n",
                                displaySourceName(hit),
                                TimeFormat.format(hit.startMs()),
                                TimeFormat.format(hit.endMs()),
                                hit.text()));
                    }
                }
                return null;
            }
        };

        task.setOnSucceeded(e -> statusLabel.setText("Résultats exportés : " + destination));
        task.setOnFailed(e -> {
            Throwable err = task.getException();
            showError("Échec de l'export : " + (err != null ? err.getMessage() : "erreur inconnue"));
        });

        startDaemon(task, "export-search");
    }

    private void loadContext(SearchHit hit) {
        setContextActionsEnabled(true);
        contextTitleLabel.setText(displaySourceName(hit)
                + " • " + TimeFormat.format(hit.startMs())
                + " → " + TimeFormat.format(hit.endMs()));

        long generation = contextGeneration.incrementAndGet();
        Task<List<Segment>> task = new Task<>() {
            @Override
            protected List<Segment> call() {
                return repository.findSegments(hit.transcriptId());
            }
        };

        task.setOnSucceeded(e -> {
            if (generation != contextGeneration.get()) {
                return;
            }
            renderContext(hit, task.getValue());
        });

        task.setOnFailed(e -> {
            if (generation != contextGeneration.get()) {
                return;
            }
            contextFlow.getChildren().setAll(new Text(hit.text()));
        });

        startDaemon(task, "search-context");
    }

    private void renderContext(SearchHit hit, List<Segment> segments) {
        contextFlow.getChildren().clear();
        if (segments.isEmpty()) {
            contextFlow.getChildren().add(new Text("[" + TimeFormat.format(hit.startMs()) + "] " + hit.text()));
            return;
        }

        int matchIndex = findMatchIndex(hit, segments);
        int from = Math.max(0, matchIndex - CONTEXT_RADIUS);
        int to = Math.min(segments.size() - 1, matchIndex + CONTEXT_RADIUS);

        for (int i = from; i <= to; i++) {
            Segment segment = segments.get(i);
            String prefix = "[" + TimeFormat.format(segment.startMs()) + "] ";
            String line = prefix + segment.text() + (i < to ? "\n" : "");
            Text node = new Text(line);
            node.getStyleClass().add(i == matchIndex ? "context-active-segment" : "context-neighbor-segment");
            contextFlow.getChildren().add(node);
        }
    }

    private static int findMatchIndex(SearchHit hit, List<Segment> segments) {
        for (int i = 0; i < segments.size(); i++) {
            Segment s = segments.get(i);
            if (s.startMs() == hit.startMs() && s.endMs() == hit.endMs() && s.text().equals(hit.text())) {
                return i;
            }
        }
        for (int i = 0; i < segments.size(); i++) {
            if (segments.get(i).startMs() == hit.startMs()) {
                return i;
            }
        }
        return 0;
    }

    private void resetContextPane() {
        contextGeneration.incrementAndGet();
        setContextActionsEnabled(false);
        contextTitleLabel.setText("Sélectionne un passage pour voir son contexte (±2 segments).");
        contextFlow.getChildren().clear();
    }

    private void setContextActionsEnabled(boolean enabled) {
        copyButton.setDisable(!enabled);
        openMediaButton.setDisable(!enabled);
    }

    /** Construit un nom court lisible (nom de fichier local ou URL nettoyée). */
    static String displaySourceName(SearchHit hit) {
        if (hit.localPath() != null && !hit.localPath().isBlank()
                && (hit.sourceUrl() == null || hit.sourceUrl().isBlank())) {
            Path p = Path.of(hit.localPath());
            return p.getFileName() != null ? p.getFileName().toString() : hit.localPath();
        }
        return hit.mediaSource() == null ? "" : hit.mediaSource();
    }

    /** Ajoute le paramètre de temps (?t=XXs ou &t=XXs) à une URL YouTube/web. */
    static String buildTimestampedUrl(String url, long startMs) {
        long seconds = Math.max(0, startMs / 1000);
        if (seconds == 0) {
            return url;
        }
        String cleaned = url.replaceAll("([?&])t=\\d+s?&?", "$1").replaceAll("[?&]$", "");
        char separator = cleaned.contains("?") ? '&' : '?';
        return cleaned + separator + "t=" + seconds + "s";
    }

    private static Path withTxtExtension(Path path) {
        String name = path.getFileName().toString();
        return name.toLowerCase(Locale.ROOT).endsWith(".txt") ? path : path.resolveSibling(name + ".txt");
    }

    private static void startDaemon(Task<?> task, String name) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
    }

    private static void showError(String message) {
        Runnable dialog = () -> new Alert(Alert.AlertType.ERROR, message).showAndWait();
        if (Platform.isFxApplicationThread()) {
            dialog.run();
        } else {
            Platform.runLater(dialog);
        }
    }

    /** Cellule de tableau affichant le texte avec retour à la ligne compact et surlignage. */
    private final class HighlightCell extends TableCell<SearchHit, String> {
        private final TextFlow flow = new TextFlow() {
            @Override
            protected double computePrefHeight(double width) {
                // TextFlow.prefHeight(-1) utilise getWidth() (= 0 avant layout) : on force la largeur de colonne
                double w = width > 0 ? width : Math.max(220.0, textCol.getWidth() - 16);
                return super.computePrefHeight(w);
            }
        };

        private HighlightCell() {
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            setPadding(new Insets(4, 8, 4, 8));
            setMinHeight(Region.USE_PREF_SIZE);
            setPrefHeight(Control.USE_COMPUTED_SIZE);
            setMaxHeight(Region.USE_PREF_SIZE);

            flow.setMinHeight(Region.USE_PREF_SIZE);
            flow.setPrefHeight(Region.USE_COMPUTED_SIZE);
            flow.setMaxHeight(Region.USE_PREF_SIZE);
            flow.prefWidthProperty().bind(Bindings.max(220.0, textCol.widthProperty().subtract(16)));
            flow.maxWidthProperty().bind(flow.prefWidthProperty());
        }

        @Override
        protected double computePrefHeight(double width) {
            if (isEmpty() || getItem() == null) {
                return 28.0;
            }
            double w = width > 0 ? width : Math.max(220.0, textCol.getWidth());
            return Math.max(28.0, flow.prefHeight(Math.max(200.0, w - 16)) + 10.0);
        }

        @Override
        protected void updateItem(String text, boolean empty) {
            super.updateItem(text, empty);
            if (empty || text == null) {
                setGraphic(null);
                return;
            }
            flow.getChildren().setAll(buildHighlightedNodes(text, activeQuery));
            setGraphic(flow);
        }
    }

    /** Découpe le texte en segments normaux et surlignés (insensible à la casse et aux accents). */
    static List<Text> buildHighlightedNodes(String text, String query) {
        if (text.isEmpty() || query == null || query.isBlank()) {
            return List.of(new Text(text));
        }

        List<String> terms = new ArrayList<>();
        for (String raw : query.trim().split("\\s+")) {
            String norm = stripAccents(raw).toLowerCase(Locale.ROOT);
            if (!norm.isEmpty()) {
                terms.add(norm);
            }
        }
        if (terms.isEmpty()) {
            return List.of(new Text(text));
        }

        NormalizedText normText = NormalizedText.of(text);
        boolean[] highlightMask = new boolean[text.length()];

        for (String term : terms) {
            int from = 0;
            while (from < normText.normalized.length()) {
                int idx = normText.normalized.indexOf(term, from);
                if (idx < 0) {
                    break;
                }
                int origStart = normText.origIndices[idx];
                int origEnd = normText.origIndices[idx + term.length() - 1];
                for (int i = origStart; i <= origEnd && i < highlightMask.length; i++) {
                    highlightMask[i] = true;
                }
                from = idx + term.length();
            }
        }

        List<Text> nodes = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            boolean highlighted = highlightMask[start];
            int end = start + 1;
            while (end < text.length() && highlightMask[end] == highlighted) {
                end++;
            }
            Text node = new Text(text.substring(start, end));
            node.getStyleClass().add(highlighted ? "search-highlight" : "search-normal-text");
            nodes.add(node);
            start = end;
        }
        return nodes;
    }

    private static String stripAccents(String input) {
        String nfd = Normalizer.normalize(input, Normalizer.Form.NFD);
        return COMBINING_MARKS.matcher(nfd).replaceAll("");
    }

    /** Garde le lien entre chaque caractère normalisé (sans accent, minuscule) et son index original. */
    private record NormalizedText(String normalized, int[] origIndices) {
        static NormalizedText of(String text) {
            StringBuilder sb = new StringBuilder(text.length());
            int[] indices = new int[text.length() * 2];
            int count = 0;

            for (int i = 0; i < text.length(); i++) {
                String clean = stripAccents(text.substring(i, i + 1)).toLowerCase(Locale.ROOT);
                for (int j = 0; j < clean.length(); j++) {
                    if (count == indices.length) {
                        int[] grown = new int[indices.length * 2];
                        System.arraycopy(indices, 0, grown, 0, indices.length);
                        indices = grown;
                    }
                    sb.append(clean.charAt(j));
                    indices[count++] = i;
                }
            }
            return new NormalizedText(sb.toString(), indices);
        }
    }
}
