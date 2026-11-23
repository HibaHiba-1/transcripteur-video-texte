package ma.ensa.transcripteur.ui;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import java.io.IOException;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.stage.Stage;
import ma.ensa.transcripteur.repository.TranscriptRepository;
import ma.ensa.transcripteur.repository.TranscriptRepository;
/** Fenêtre principale : trois onglets. */
public class MainApp extends Application {

    @Override
    public void start(Stage stage) {
    	TranscriptRepository repository = AppDatabase.openRepository();
    	Tab transcription = new Tab("Transcription", loadTranscription(PipelineRunner.createDefault(repository)));
        Tab recherche = new Tab("Recherche", new Label("À venir"));
        Tab historique = new Tab("Historique", new Label("À venir"));

        TabPane tabs = new TabPane(transcription, recherche, historique);
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        stage.setTitle("Transcripteur Vidéo → Texte");
        stage.setScene(new Scene(tabs, 960, 640));
        stage.show();
    }
    private static Parent loadTranscription(TranscriptionRunner runner) {
        try {
            FXMLLoader loader = new FXMLLoader(MainApp.class.getResource("TranscriptionView.fxml"));
            loader.setControllerFactory(type -> new TranscriptionController(runner));
            return loader.load();
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de charger TranscriptionView.fxml", e);
        }
    }
}