   package ma.ensa.transcripteur.audio;

   import org.junit.jupiter.api.Test;
   import org.junit.jupiter.api.io.TempDir;

   import java.nio.file.Files;
   import java.nio.file.Path;
   import java.util.List;

   import static org.assertj.core.api.Assertions.assertThat;

   class AudioSplitterTest {

       @TempDir Path tmp;

       @Test
       void decoupeUnAudioDeTrenteSecondesEnTroisMorceaux() throws Exception {
           String ffmpeg = FfmpegAudioExtractor.resolveFfmpegPath();

           // On fabrique directement un WAV de 30 s (un bip), sans passer par une vidéo
           Path wav = tmp.resolve("long.wav");
           FfmpegAudioExtractor.runProcess(List.of(
                   ffmpeg, "-y", "-f", "lavfi", "-i", "sine=frequency=440:duration=30",
                   "-ac", "1", "-ar", "16000", "-c:a", "pcm_s16le", wav.toString()));

           List<AudioChunk> chunks = new AudioSplitter(ffmpeg).split(wav, 10);

           assertThat(chunks).hasSize(3);
           assertThat(chunks).extracting(AudioChunk::offsetMs)
                   .containsExactly(0L, 10_000L, 20_000L);
           for (AudioChunk chunk : chunks) {
               assertThat(chunk.file()).exists();
               assertThat(Files.size(chunk.file())).isGreaterThan(0);
           }
       }
   }