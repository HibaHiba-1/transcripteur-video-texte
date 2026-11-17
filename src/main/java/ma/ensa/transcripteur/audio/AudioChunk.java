package ma.ensa.transcripteur.audio;

import java.nio.file.Path;

/** Un morceau d'audio et son décalage par rapport au début du fichier complet. */
public record AudioChunk(Path file, long offsetMs) {}
