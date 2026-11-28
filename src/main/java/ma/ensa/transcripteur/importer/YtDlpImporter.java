
package ma.ensa.transcripteur.importer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class YtDlpImporter implements MediaImporter {

    private final Path outputDirectory = Path.of("videos")
            .toAbsolutePath()
            .normalize();

    @Override
    public Path importMedia(String source) throws IOException {

        if (source == null || source.isBlank()) {
           throw new IOException("YouTube URL cannot be empty.");
        }

        // 1. Create the videos directory
        Files.createDirectories(outputDirectory);

        // 2. Define the output filename
        String outputTemplate = outputDirectory.resolve(
                "%(title).200s [%(id)s].%(ext)s"
        ).toString();

        // 3. Prepare yt-dlp command
        List<String> command = new ArrayList<>();

        command.add("yt-dlp");
        command.add("--no-playlist");
        command.add("--no-progress");
        command.add("--restrict-filenames");
        command.add("--no-warnings");
        command.add("--print");
        command.add("after_move:filepath");
        command.add("-o");
        command.add(outputTemplate);
        command.add(source);

        // 4. Execute the external process
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        builder.environment().put("PYTHONIOENCODING", "utf-8");
        builder.environment().put("PYTHONUTF8", "1");
        Process process = builder.start();

        List<String> output = new ArrayList<>();

        // 5. Read process output
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {

            String line;

            while ((line = reader.readLine()) != null) {
                output.add(line);
            }
        }

        // 6. Wait for download to finish
        int exitCode;

        try {
            exitCode = process.waitFor();

        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();

            throw new IOException("Download interrupted", e);
        }

        // 7. Check whether download succeeded
        if (exitCode != 0) {
            throw new IOException(
                    "yt-dlp download failed:\n"
                    + String.join("\n", output)
            );
        }

        // 8. Find the downloaded video
        for (int i = output.size() - 1; i >= 0; i--) {

            try {
                Path downloadedFile = Path.of(output.get(i).trim());

                if (Files.isRegularFile(downloadedFile)) {
                    return downloadedFile;
                }

            } catch (RuntimeException ignored) {
                // Ignore lines that are not valid file paths
            }
        }

        throw new IOException(
                "Download finished but video path was not found."
        );
    }
}
