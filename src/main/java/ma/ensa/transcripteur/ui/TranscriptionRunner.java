package ma.ensa.transcripteur.ui;

import ma.ensa.transcripteur.model.JobStatus;
import ma.ensa.transcripteur.model.Segment;

import java.util.List;
import java.util.function.Consumer;

/**
 * Ce que l'écran sait demander : transcrire une source (lien ou fichier).
 * L'implémentation est interchangeable : fausse pour l'instant, réelle ensuite.
 */
public interface TranscriptionRunner {

    List<Segment> run(String source, String lang, Consumer<JobStatus> status) throws Exception;
}