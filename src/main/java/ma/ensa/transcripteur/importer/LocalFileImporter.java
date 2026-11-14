
package ma.ensa.transcripteur.importer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

public class LocalFileImporter implements MediaImporter {

    private static final Set<String> SUPPORTED_FORMATS =
            Set.of("mp4", "mkv", "avi", "mov", "webm", "m4v");

    @Override
    public Path importMedia(String source) throws IOException {

        // 1. Check if the path is empty
        if (source == null || source.isBlank()) {
            throw new IOException("File path cannot be empty.");
        }

        // 2. Convert source into a Path
        Path filePath;

        try {
            filePath = Path.of(source).toAbsolutePath().normalize();
        } catch (RuntimeException e) {
            throw new IOException("Invalid file path.", e);
        }

        // 3. Check if the file exists
        if (!Files.isRegularFile(filePath)) {
            throw new IOException("File does not exist: " + filePath);
        }

        // 4. Check file extension
        String fileName = filePath.getFileName().toString();

        int dotIndex = fileName.lastIndexOf('.');

        if (dotIndex == -1 || dotIndex == fileName.length() - 1) {
            throw new IOException("File has no valid extension.");
        }

        String extension = fileName.substring(dotIndex + 1)
                .toLowerCase(Locale.ROOT);

        if (!SUPPORTED_FORMATS.contains(extension)) {
            throw new IOException("Unsupported video format: " + extension);
        }

        // 5. Return the valid file path
        return filePath;
    }
}
