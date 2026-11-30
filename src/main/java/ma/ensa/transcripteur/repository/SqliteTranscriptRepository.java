package ma.ensa.transcripteur.repository;

import ma.ensa.transcripteur.model.Media;
import ma.ensa.transcripteur.model.SearchHit;
import ma.ensa.transcripteur.model.Segment;
import ma.ensa.transcripteur.model.Transcript;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class SqliteTranscriptRepository implements TranscriptRepository {

    private final Database db;

    public SqliteTranscriptRepository(Database db) {
        this.db = db;
    }

    @Override
    public long saveMedia(Media media) {
        String sql = "INSERT INTO media (source_url, path, duration_ms, imported_at) VALUES (?, ?, ?, ?)";
        try (Connection conn = db.connect();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, media.sourceUrl());
            ps.setString(2, media.path());
            ps.setLong(3, media.durationMs());
            ps.setString(4, media.importedAt());
            ps.executeUpdate();
            return lireIdGenere(ps);
        } catch (SQLException e) {
            throw new RepositoryException("Échec de l'enregistrement du média", e);
        }
    }

    @Override
    public long save(Transcript transcript, List<Segment> segments) {
        String sqlTranscript =
                "INSERT INTO transcript (media_id, language, engine_name, status) VALUES (?, ?, ?, ?)";
        String sqlSegment =
                "INSERT INTO segment (transcript_id, start_ms, end_ms, text) VALUES (?, ?, ?, ?)";
        String sqlFts = "INSERT INTO segment_fts (rowid, text) VALUES (?, ?)";

        try (Connection conn = db.connect()) {
            conn.setAutoCommit(false);              // début de la transaction
            try {
                long transcriptId;
                try (PreparedStatement ps =
                             conn.prepareStatement(sqlTranscript, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setLong(1, transcript.mediaId());
                    ps.setString(2, transcript.language());
                    ps.setString(3, transcript.engineName());
                    ps.setString(4, transcript.status().name());
                    ps.executeUpdate();
                    transcriptId = lireIdGenere(ps);
                }

                try (PreparedStatement psSeg =
                             conn.prepareStatement(sqlSegment, Statement.RETURN_GENERATED_KEYS);
                     PreparedStatement psFts = conn.prepareStatement(sqlFts)) {
                    for (Segment s : segments) {
                        psSeg.setLong(1, transcriptId);
                        psSeg.setLong(2, s.startMs());
                        psSeg.setLong(3, s.endMs());
                        psSeg.setString(4, s.text());
                        psSeg.executeUpdate();
                        long segmentId = lireIdGenere(psSeg);

                        psFts.setLong(1, segmentId);   // même numéro que segment.id
                        psFts.setString(2, s.text());
                        psFts.executeUpdate();
                    }
                }

                conn.commit();
                return transcriptId;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RepositoryException("Échec de l'enregistrement du transcript", e);
        }
    }

    @Override
public List<SearchHit> search(String query) {
    if (query == null || query.isBlank()) {
        return List.of();
    }

    String sql = """
        WITH latest_transcripts AS (
            SELECT t.id AS transcript_id,
                   ROW_NUMBER() OVER (
                       PARTITION BY COALESCE(NULLIF(m.source_url, ''), m.path),
                                    t.language
                       ORDER BY t.id DESC
                   ) AS version_rank
            FROM transcript t
            JOIN media m ON m.id = t.media_id
        )
        SELECT COALESCE(NULLIF(m.source_url, ''), m.path) AS media_source,
               s.start_ms,
               s.end_ms,
               s.text
        FROM segment_fts
        JOIN segment s ON s.id = segment_fts.rowid
        JOIN transcript t ON t.id = s.transcript_id
        JOIN media m ON m.id = t.media_id
        JOIN latest_transcripts latest
          ON latest.transcript_id = t.id
         AND latest.version_rank = 1
        WHERE segment_fts MATCH ?
        ORDER BY media_source, s.start_ms
        """;

    List<SearchHit> hits = new ArrayList<>();

    try (Connection conn = db.connect();
         PreparedStatement ps = conn.prepareStatement(sql)) {
        ps.setString(1, versRequeteFts(query));

        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                hits.add(new SearchHit(
                        rs.getString("media_source"),
                        rs.getLong("start_ms"),
                        rs.getLong("end_ms"),
                        rs.getString("text")));
            }
        }

        return hits;
    } catch (SQLException e) {
        throw new RepositoryException("Échec de la recherche : " + query, e);
    }
}

    /* Met chaque mot entre guillemets pour que FTS5 ne le prenne pas pour une syntaxe spéciale. */
    private String versRequeteFts(String query) {
        StringBuilder sb = new StringBuilder();
        for (String mot : query.trim().split("\\s+")) {
            if (!mot.isEmpty()) {
                sb.append('"').append(mot.replace("\"", "\"\"")).append("\" ");
            }
        }
        return sb.toString().trim();
    }

    // Lit l'id que la base vient de créer pour la dernière ligne insérée.
    private long lireIdGenere(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.getGeneratedKeys()) {
            if (rs.next()) {
                return rs.getLong(1);
            }
            throw new SQLException("Aucun id généré");
        }
    }
}