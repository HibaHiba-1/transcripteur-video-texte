package ma.ensa.transcripteur.ui;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.FileChooser;
import ma.ensa.transcripteur.model.JobStatus;
import ma.ensa.transcripteur.model.Segment;

import java.io.File;
import java.util.List;

/** Contrôleur de TranscriptionView.fxml : onglet Transcription. */
public class TranscriptionController {

    private final TranscriptionRunner runner;

    @FXML private TextField sourceField;
    @FXML private Button browseButton;
    @FXML private ComboBox<String> langBox;
    @FXML private Button transcribeButton;
    @FXML private ProgressBar progressBar;
    @FXML private Label statusLabel;
    @FXML private TableView<Segment> table;
    @FXML private TableColumn<Segment, String> startCol;
    @FXML private TableColumn<Segment, String> endCol;
    @FXML private TableColumn<Segment, String> textCol;

    public TranscriptionController(TranscriptionRunner runner) {
        this.runner = runner;
    }

    @FXML
    private void initialize() {
        langBox.setItems(FXCollections.observableArrayList("fr", "en", "ar"));
        langBox.setValue("fr");

        startCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(TimeFormat.format(c.getValue().startMs())));
        endCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(TimeFormat.format(c.getValue().endMs())));
        textCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().text()));
        textCol.prefWidthProperty().bind(table.widthProperty()
                .subtract(startCol.widthProperty()).subtract(endCol.widthProperty()).subtract(24));
        table.setPlaceholder(new Label("Aucune transcription pour le moment"));
    }

    @FXML
    private void chooseFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Choisir une vidéo ou un audio");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Médias", "*.mp4", "*.mkv", "*.mp3", "*.m4a", "*.wav"));
        File file = chooser.showOpenDialog(browseButton.getScene().getWindow());
        if (file != null) {
            sourceField.setText(file.getAbsolutePath());
        }
    }

    @FXML
    private void startTranscription() {
        String source = sourceField.getText().trim();
        if (source.isEmpty()) {
            showError("Saisis un lien YouTube ou choisis un fichier.");
            return;
        }
        String lang = langBox.getValue();

        Task<List<Segment>> task = new Task<List<Segment>>() {
            @Override
            protected List<Segment> call() throws Exception {
                return runner.run(source, lang, status -> {
                    updateProgress(progressOf(status), 1.0);
                    updateMessage(labelOf(status));
                });
            }
        };

        table.getItems().clear();
        progressBar.progressProperty().bind(task.progressProperty());
        statusLabel.textProperty().bind(task.messageProperty());
        transcribeButton.disableProperty().bind(task.runningProperty());

        task.setOnSucceeded(e -> {
            unbindAll();
            List<Segment> segments = task.getValue();
            table.setItems(FXCollections.observableArrayList(segments));
            progressBar.setProgress(1);
            statusLabel.setText("Terminé : " + segments.size() + " segments");
        });
        task.setOnFailed(e -> {
            unbindAll();
            progressBar.setProgress(0);
            statusLabel.setText("Échec");
            Throwable error = task.getException();
            showError(error.getMessage() != null ? error.getMessage() : error.toString());
        });

        Thread thread = new Thread(task, "transcription");
        thread.setDaemon(true);
        thread.start();
    }

    private void unbindAll() {
        progressBar.progressProperty().unbind();
        statusLabel.textProperty().unbind();
        transcribeButton.disableProperty().unbind();
        transcribeButton.setDisable(false);
    }

    private void showError(String message) {
        new Alert(Alert.AlertType.ERROR, message).showAndWait();
    }

    private static double progressOf(JobStatus status) {
        return switch (status) {
            case EN_ATTENTE, ECHEC, ANNULE -> 0.0;
            case TELECHARGEMENT -> 0.15;
            case EXTRACTION -> 0.35;
            case TRANSCRIPTION -> 0.6;
            case TERMINE -> 1.0;
        };
    }

    private static String labelOf(JobStatus status) {
        return switch (status) {
            case EN_ATTENTE -> "En attente…";
            case TELECHARGEMENT -> "Téléchargement de la vidéo…";
            case EXTRACTION -> "Extraction de l'audio…";
            case TRANSCRIPTION -> "Transcription en cours…";
            case TERMINE -> "Terminé";
            case ECHEC -> "Échec";
            case ANNULE -> "Annulé";
        };
    }
}