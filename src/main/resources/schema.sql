-- Table des médias
CREATE TABLE IF NOT EXISTS media (
                                     id          INTEGER PRIMARY KEY AUTOINCREMENT,
                                     source_url  TEXT,
                                     path        TEXT NOT NULL,
                                     duration_ms INTEGER,
                                     imported_at TEXT
);

-- Table des transcriptions (une transcription par média)
CREATE TABLE IF NOT EXISTS transcript (
                                          id          INTEGER PRIMARY KEY AUTOINCREMENT,
                                          media_id    INTEGER NOT NULL,
                                          language    TEXT,
                                          engine_name TEXT,
                                          status      TEXT,
                                          FOREIGN KEY (media_id) REFERENCES media(id)
    );

-- Table des segments (une phrase avec son début et sa fin en millisecondes)
CREATE TABLE IF NOT EXISTS segment (
                                       id            INTEGER PRIMARY KEY AUTOINCREMENT,
                                       transcript_id INTEGER NOT NULL,
                                       start_ms      INTEGER NOT NULL,
                                       end_ms        INTEGER NOT NULL,
                                       text          TEXT NOT NULL,
                                       FOREIGN KEY (transcript_id) REFERENCES transcript(id)
    );

-- Table de recherche plein texte (index sur le texte des segments)
CREATE VIRTUAL TABLE IF NOT EXISTS segment_fts USING fts5(text);