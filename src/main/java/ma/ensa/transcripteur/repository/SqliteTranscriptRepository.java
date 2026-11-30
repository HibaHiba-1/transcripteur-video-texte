package ma.ensa.transcripteur.repository;

import ma.ensa.transcripteur.model.HistoryEntry;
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
    public List<SearchHit> search(String query, String language, boolean sortByRelevance) {
        if (query == null || query.isBlank()) {
            return List.of();
        }

        boolean hasLanguageFilter = language != null && !language.isBlank();
        String orderClause = sortByRelevance
                ? "ORDER BY bm25(segment_fts) ASC, s.start_ms ASC"
                : "ORDER BY media_source, s.start_ms";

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
            SELECT t.id AS transcript_id,
                   s.id AS segment_id,
                   COALESCE(NULLIF(m.source_url, ''), m.path) AS media_source,
                   m.source_url,
                   m.path AS local_path,
                   t.language,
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
            """
                + (hasLanguageFilter ? "  AND t.language = ?\n" : "")
                + orderClause;

        List<SearchHit> hits = new ArrayList<>();

        try (Connection conn = db.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, versRequeteFts(query));
            if (hasLanguageFilter) {
                ps.setString(2, language.trim());
            }

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    hits.add(new SearchHit(
                            rs.getLong("transcript_id"),
                            rs.getLong("segment_id"),
                            rs.getString("media_source"),
                            rs.getString("source_url"),
                            rs.getString("local_path"),
                            rs.getString("language"),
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

    @Override
    public List<Segment> findSegments(long transcriptId) {
        String sql = """
            SELECT start_ms, end_ms, text
            FROM segment
            WHERE transcript_id = ?
            ORDER BY start_ms, id
            """;

        List<Segment> segments = new ArrayList<>();
        try (Connection conn = db.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, transcriptId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    segments.add(new Segment(
                            rs.getLong("start_ms"),
                            rs.getLong("end_ms"),
                            rs.getString("text")));
                }
            }
            return segments;
        } catch (SQLException e) {
            throw new RepositoryException("Échec du chargement des segments : " + transcriptId, e);
        }
    }

    /* Met chaque mot entre guillemets pour neutraliser la syntaxe FTS5 et active le préfixe dès 3 lettres. */
    private String versRequeteFts(String query) {
        StringBuilder sb = new StringBuilder();
        for (String mot : query.trim().split("\\s+")) {
            if (!mot.isEmpty()) {
                String escaped = mot.replace("\"", "\"\"");
                sb.append('"').append(escaped).append('"');
                if (mot.length() >= 3 && mot.matches("[\\p{L}\\p{N}_-]+")) {
                    sb.append('*');
                }
                sb.append(' ');
            }
        }
        return sb.toString().trim();
    }

    @Override
    public List<HistoryEntry> findAllTranscripts() {
        String sql = """
            SELECT t.id AS transcript_id,
                   m.id AS media_id,
                   COALESCE(NULLIF(m.source_url, ''), m.path) AS media_source,
                   m.path AS local_path,
                   t.language,
                   t.engine_name,
                   t.status,
                   m.imported_at,
                   m.duration_ms,
                   COUNT(s.id) AS segment_count
            FROM transcript t
            JOIN media m ON m.id = t.media_id
            LEFT JOIN segment s ON s.transcript_id = t.id
            GROUP BY t.id
            ORDER BY t.id DESC
            """;
        List<HistoryEntry> entries = new ArrayList<>();
        try (Connection conn = db.connect();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                entries.add(new HistoryEntry(
                        rs.getLong("transcript_id"),
                        rs.getLong("media_id"),
                        rs.getString("media_source"),
                        rs.getString("local_path"),
                        rs.getString("language"),
                        rs.getString("engine_name"),
                        rs.getString("status"),
                        rs.getString("imported_at"),
                        rs.getLong("duration_ms"),
                        rs.getInt("segment_count")));
            }
            return entries;
        } catch (SQLException e) {
            throw new RepositoryException("Échec du chargement de l'historique", e);
        }
    }

    @Override
    public void deleteTranscript(long transcriptId) {
        try (Connection conn = db.connect()) {
            conn.setAutoCommit(false);
            try {
                // Supprimer l'index FTS des segments de cette transcription
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM segment_fts WHERE rowid IN (SELECT id FROM segment WHERE transcript_id = ?)")) {
                    ps.setLong(1, transcriptId);
                    ps.executeUpdate();
                }
                // Supprimer les segments
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM segment WHERE transcript_id = ?")) {
                    ps.setLong(1, transcriptId);
                    ps.executeUpdate();
                }
                // Supprimer la transcription
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM transcript WHERE id = ?")) {
                    ps.setLong(1, transcriptId);
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RepositoryException("Échec de la suppression de la transcription " + transcriptId, e);
        }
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