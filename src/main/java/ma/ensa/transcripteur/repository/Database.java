package ma.ensa.transcripteur.repository;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class Database {

    private final String url;

    public Database(String url) {
        this.url = url;
    }

    // Ouvre une connexion, avec les clés étrangères activées.
    public Connection connect() {
        try {
            Connection conn = DriverManager.getConnection(url);
            try (Statement st = conn.createStatement()) {
                st.execute("PRAGMA foreign_keys = ON");
            }
            return conn;
        } catch (SQLException e) {
            throw new RepositoryException("Impossible d'ouvrir la base : " + url, e);
        }
    }

    // Lit schema.sql et crée les tables si elles n'existent pas.
    public void initSchema() {
        String script = lireSchema();
        try (Connection conn = connect();
             Statement st = conn.createStatement()) {
            for (String requete : script.split(";")) {
                if (!requete.isBlank()) {
                    st.execute(requete);
                }
            }
        } catch (SQLException e) {
            throw new RepositoryException("Échec de la création des tables", e);
        }
    }

    private String lireSchema() {
        try (InputStream in = Database.class.getResourceAsStream("/schema.sql")) {
            if (in == null) {
                throw new RepositoryException("schema.sql introuvable dans les ressources", null);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RepositoryException("Impossible de lire schema.sql", e);
        }
    }

}
