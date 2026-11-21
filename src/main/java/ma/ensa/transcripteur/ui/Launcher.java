package ma.ensa.transcripteur.ui;

/** Point d'entrée : cette classe n'étend pas Application, ce qui permet de lancer JavaFX depuis Eclipse. */
public class Launcher {

    public static void main(String[] args) {
        javafx.application.Application.launch(MainApp.class, args);
    }
}