package ma.ensa.transcripteur.audio;

import java.nio.file.Path;

public class AudioDemo {
    public static void main(String[] args) {
        Path video = Path.of(args.length > 0 ? args[0] : "src/test/resources/test_avec_audio.mp4");
        //Path video = Path.of(args.length > 0 ? args[0] : "C:/Users/dell/Videos/essai.mp4");
        //Path sortie = Path.of("sortie-test");
        Path sortie = Path.of("sortie-test-norm");

        var extractor = new FfmpegAudioExtractor(
                FfmpegAudioExtractor.resolveFfmpegPath(), sortie, true);
        Path wav = extractor.extract(video);

        System.out.println("Audio créé : " + wav.toAbsolutePath());
    }
}
