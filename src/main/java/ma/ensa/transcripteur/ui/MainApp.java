package ma.ensa.transcripteur.ui;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.stage.Stage;

/** Fenêtre principale : trois onglets. */
public class MainApp extends Application {

    @Override
    public void start(Stage stage) {
    	Tab transcription = new Tab("Transcription", new TranscriptionView(PipelineRunner.createDefault()) );
        Tab recherche = new Tab("Recherche", new Label("À venir"));
        Tab historique = new Tab("Historique", new Label("À venir"));

        TabPane tabs = new TabPane(transcription, recherche, historique);
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        stage.setTitle("Transcripteur Vidéo → Texte");
        stage.setScene(new Scene(tabs, 960, 640));
        stage.show();
    }
}