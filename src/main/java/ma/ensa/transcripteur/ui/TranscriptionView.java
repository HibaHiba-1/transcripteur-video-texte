package ma.ensa.transcripteur.ui;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import ma.ensa.transcripteur.model.JobStatus;
import ma.ensa.transcripteur.model.Segment;
import javafx.scene.control.TableCell;
import javafx.scene.text.Text;
import java.io.File;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.control.ContentDisplay;
/** Onglet Transcription : source, bouton Transcrire, progression, texte horodaté. */
public class TranscriptionView extends VBox {

    private final TranscriptionRunner runner;
    private final TextField sourceField = new TextField();
    private final ComboBox<String> langBox = new ComboBox<>(FXCollections.observableArrayList("fr", "en", "ar"));
    private final Button browseButton = new Button("Choisir un fichier…");
    private final Button transcribeButton = new Button("Transcrire");
    private final ProgressBar progressBar = new ProgressBar(0);
    private final Label statusLabel = new Label("Prêt");
    private final TableView<Segment> table = new TableView<>();

    public TranscriptionView(TranscriptionRunner runner) {
        this.runner = runner;
        setSpacing(10);
        setPadding(new Insets(12));

        sourceField.setPromptText("Lien YouTube ou chemin d'un fichier vidéo");
        HBox.setHgrow(sourceField, Priority.ALWAYS);
        langBox.setValue("fr");
        browseButton.setOnAction(e -> chooseFile());
        transcribeButton.setOnAction(e -> startTranscription());
        HBox sourceRow = new HBox(8, sourceField, browseButton, langBox, transcribeButton);

        progressBar.setMaxWidth(Double.MAX_VALUE);

        TableColumn<Segment, String> startCol = new TableColumn<>("Début");
        startCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(TimeFormat.format(c.getValue().startMs())));
        startCol.setPrefWidth(110);
        TableColumn<Segment, String> endCol = new TableColumn<>("Fin");
        endCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(TimeFormat.format(c.getValue().endMs())));
        endCol.setPrefWidth(110);
        TableColumn<Segment, String> textCol = new TableColumn<>("Texte");
        textCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().text()));

		textCol.setCellFactory(column -> new TableCell<Segment, String>() {
		
		    private final Label label = new Label();
		
		    {
		        label.setWrapText(true);
		        label.setMaxWidth(Double.MAX_VALUE);
		
		        label.prefWidthProperty().bind(widthProperty().subtract(12));
		
		        setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
		        setAlignment(Pos.TOP_LEFT);
		        setStyle("-fx-padding: 6 6 6 6;");
		    }
		
		    @Override
		    protected void updateItem(String item, boolean empty) {
		        super.updateItem(item, empty);
		
		        if (empty || item == null) {
		            setGraphic(null);
		        } else {
		            label.setText(item);
		            setGraphic(label);
		        }
		
		        requestLayout();
		    }
		});

        table.setFixedCellSize(-1);
        textCol.prefWidthProperty().bind(table.widthProperty()
                .subtract(startCol.widthProperty()).subtract(endCol.widthProperty()).subtract(24));
        table.getColumns().addAll(startCol, endCol, textCol);
        table.setPlaceholder(new Label("Aucune transcription pour le moment"));
        VBox.setVgrow(table, Priority.ALWAYS);

        getChildren().addAll(sourceRow, progressBar, statusLabel, table);
    }

    private void chooseFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Choisir une vidéo ou un audio");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Médias", "*.mp4", "*.mkv", "*.mp3", "*.m4a", "*.wav"));
        File file = chooser.showOpenDialog(getScene().getWindow());
        if (file != null) {
            sourceField.setText(file.getAbsolutePath());
        }
    }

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