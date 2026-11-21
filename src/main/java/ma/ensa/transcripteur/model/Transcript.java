package ma.ensa.transcripteur.model;

public record Transcript(long id,long mediaId, String language, String engineName, JobStatus status) {
}
