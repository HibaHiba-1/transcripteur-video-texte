package ma.ensa.transcripteur.ui;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.stage.Stage;
import ma.ensa.transcripteur.repository.TranscriptRepository;

import java.io.IOException;

/** Fenêtre principale : trois onglets. */
public class MainApp extends Application {

    @Override
    public void start(Stage stage) {
        TranscriptRepository repository = AppDatabase.openRepository();

        Tab transcription = new Tab(
                "Transcription",
                loadTranscription(PipelineRunner.createDefault(repository)));

        Tab recherche = new Tab("Recherche", loadSearch(repository));
        Tab historique = new Tab("Historique", loadHistory(repository));

        TabPane tabs = new TabPane(transcription, recherche, historique);
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        stage.setTitle("Transcripteur Vidéo → Texte");
        stage.setScene(new Scene(tabs, 960, 640));
        stage.show();
    }

    private static Parent loadTranscription(TranscriptionRunner runner) {
        try {
            FXMLLoader loader =
                    new FXMLLoader(MainApp.class.getResource("TranscriptionView.fxml"));
            loader.setControllerFactory(type -> new TranscriptionController(runner));
            return loader.load();
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de charger TranscriptionView.fxml", e);
        }
    }

    private static Parent loadSearch(TranscriptRepository repository) {
        try {
            FXMLLoader loader =
                    new FXMLLoader(MainApp.class.getResource("SearchView.fxml"));
            loader.setControllerFactory(type -> new SearchController(repository));
            return loader.load();
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de charger SearchView.fxml", e);
        }
    }

    private static Parent loadHistory(TranscriptRepository repository) {
        try {
            FXMLLoader loader =
                    new FXMLLoader(MainApp.class.getResource("HistoryView.fxml"));
            loader.setControllerFactory(type -> new HistoryController(repository));
            return loader.load();
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de charger HistoryView.fxml", e);
        }
    }
}