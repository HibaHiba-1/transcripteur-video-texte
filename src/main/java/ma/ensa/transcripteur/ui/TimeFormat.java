package ma.ensa.transcripteur.ui;

/** Affiche des millisecondes sous la forme hh:mm:ss.mmm. */
final class TimeFormat {

    private TimeFormat() {
    }

    static String format(long ms) {
        long totalSeconds = ms / 1000;
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        return String.format("%02d:%02d:%02d.%03d", hours, minutes, seconds, ms % 1000);
    }
}