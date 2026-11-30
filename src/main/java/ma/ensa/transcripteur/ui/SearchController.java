package ma.ensa.transcripteur.ui;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import ma.ensa.transcripteur.model.SearchHit;
import ma.ensa.transcripteur.repository.TranscriptRepository;

import java.util.List;
import java.util.Objects;

public class SearchController {

    private final TranscriptRepository repository;

    @FXML
    private TextField searchField;

    @FXML
    private Button searchButton;

    @FXML
    private Label statusLabel;

    @FXML
    private TableView<SearchHit> resultsTable;

    @FXML
    private TableColumn<SearchHit, String> mediaCol;

    @FXML
    private TableColumn<SearchHit, String> startCol;

    @FXML
    private TableColumn<SearchHit, String> endCol;

    @FXML
    private TableColumn<SearchHit, String> textCol;

    public SearchController(TranscriptRepository repository) {
        this.repository = Objects.requireNonNull(repository, "Le dépôt est obligatoire");
    }

    @FXML
    private void initialize() {
        mediaCol.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(cell.getValue().mediaSource()));

        startCol.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(
                        TimeFormat.format(cell.getValue().startMs())));

        endCol.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(
                        TimeFormat.format(cell.getValue().endMs())));

        textCol.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(cell.getValue().text()));
    }

    @FXML
    private void search() {
        String query = searchField.getText().trim();

        if (query.isEmpty()) {
            resultsTable.getItems().clear();
            statusLabel.setText("Saisis un mot ou une expression à rechercher.");
            return;
        }

        try {
            List<SearchHit> results = repository.search(query);
            resultsTable.setItems(FXCollections.observableArrayList(results));

            if (results.isEmpty()) {
                statusLabel.setText("Aucun résultat trouvé.");
            } else {
                statusLabel.setText(results.size() + " passage(s) trouvé(s).");
            }
        } catch (RuntimeException e) {
            statusLabel.setText("La recherche a échoué.");
            String message = e.getMessage() == null ? e.toString() : e.getMessage();

            new Alert(
                    Alert.AlertType.ERROR,
                    "Impossible d'effectuer la recherche : " + message
            ).showAndWait();
        }
    }
}