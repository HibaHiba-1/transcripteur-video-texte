package ma.ensa.transcripteur.ui;

import ma.ensa.transcripteur.model.JobStatus;
import ma.ensa.transcripteur.model.Segment;

import java.util.List;
import java.util.function.Consumer;

/** Fausse transcription pour développer l'écran sans attendre les autres modules. */
public class FakeTranscriptionRunner implements TranscriptionRunner {

    @Override
    public List<Segment> run(String source, String lang, Consumer<JobStatus> status) throws Exception {
        status.accept(JobStatus.TELECHARGEMENT);
        Thread.sleep(800);
        status.accept(JobStatus.EXTRACTION);
        Thread.sleep(800);
        status.accept(JobStatus.TRANSCRIPTION);
        Thread.sleep(1500);
        status.accept(JobStatus.TERMINE);
        return List.of(
                new Segment(0, 3540, "Bonjour, ceci est un test de transcription."),
                new Segment(4020, 11260, "Aujourd'hui, nous allons vérifier que le moteur local reconnaît bien la langue française."),
                new Segment(11780, 15800, "Le projet permet de transformer une vidéo en texte horodaté."));
    }
}