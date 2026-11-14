
package ma.ensa.transcripteur;

import ma.ensa.transcripteur.importer.MediaImporter;
import ma.ensa.transcripteur.importer.YtDlpImporter;
import ma.ensa.transcripteur.importer.LocalFileImporter;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedList;
import java.util.Queue;

public class ImportQueue {

    private final Queue<String> tasks = new LinkedList<>();

    private final YtDlpImporter youtubeImporter =
            new YtDlpImporter();

    private final LocalFileImporter localImporter =
            new LocalFileImporter();

    public void addTask(String source) {

        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException(
                    "Source cannot be empty."
            );
        }

        tasks.add(source);

        System.out.println("Task added: " + source);
    }

    public void processAll() {

        while (!tasks.isEmpty()) {

            String source = tasks.poll();

            System.out.println("\nProcessing: " + source);

            try {

                MediaImporter importer;

                if (source.startsWith("https://www.youtube.com/")
                        || source.startsWith("https://youtu.be/")) {

                    importer = youtubeImporter;

                } else {

                    importer = localImporter;
                }

                Path result = importer.importMedia(source);

                System.out.println("Import successful!");
                System.out.println("Saved path: " + result);

            } catch (IOException | RuntimeException e) {

                System.out.println("Import failed: " + e.getMessage());
                System.out.println("Moving to next task...");
            }
        }

        System.out.println("\nAll tasks processed.");
    }

    public boolean isEmpty() {
        return tasks.isEmpty();
    }

    public int size() {
        return tasks.size();
    }
}
