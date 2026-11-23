package ma.ensa.transcripteur.ui;

import ma.ensa.transcripteur.repository.Database;
import ma.ensa.transcripteur.repository.SqliteTranscriptRepository;
import ma.ensa.transcripteur.repository.TranscriptRepository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Ouvre la base locale de l'application, créée au premier lancement dans ~/.transcripteur/. */
public final class AppDatabase {

    private AppDatabase() {
    }

    public static TranscriptRepository openRepository() {
        try {
            Path dir = Path.of(System.getProperty("user.home"), ".transcripteur").toAbsolutePath();
            Files.createDirectories(dir);
            String file = dir.resolve("transcripteur.db").toString().replace('\\', '/');
            Database db = new Database("jdbc:sqlite:" + file);
            db.initSchema();
            return new SqliteTranscriptRepository(db);
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de créer le dossier de la base de données", e);
        }
    }
}