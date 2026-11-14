
package ma.ensa.transcripteur.importer;

import java.io.IOException;
import java.nio.file.Path;

public interface MediaImporter {

    Path importMedia(String source) throws IOException;

}
