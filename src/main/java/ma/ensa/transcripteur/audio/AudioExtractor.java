package ma.ensa.transcripteur.audio;

import java.nio.file.Path;

public interface AudioExtractor {
    Path extract(Path video);
}
