# transcripteur-video-Text
## Moteur Speechmatics (transcription par API)

Le moteur principal du projet envoie l'audio à l'API Speechmatics et renvoie des phrases horodatées.
Il implémente l'interface commune `TranscriptionEngine`, la même que celle du moteur local (whisper.cpp).

| Classe | Rôle |
|---|---|
| `engine.TranscriptionEngine` | Interface commune : `List<Segment> transcribe(Path audio, String lang)` et `String name()` |
| `engine.TranscriptionException` | Seule exception à gérer côté interface, quel que soit le moteur |
| `model.Segment` | Une phrase : `startMs`, `endMs` (millisecondes) et `text` |
| `speechmatics.SpeechmaticsEngine` | Implémentation de l'interface (nom du moteur : `speechmatics`) |
| `speechmatics.SpeechmaticsClient` | Les 3 appels REST : envoyer l'audio, attendre la fin du job, récupérer le JSON |
| `speechmatics.TranscriptParser` | Transforme le JSON `json-v2` de Speechmatics en liste de `Segment` |

### Obtenir une clé API

1. Créer un compte gratuit sur le portail Speechmatics (`portal.speechmatics.com`).
2. Vérifier que la région affichée en haut à gauche est **EU1** (le client utilise l'adresse `eu1.asr.api.speechmatics.com`).
3. Menu **API Keys** : créer une clé (par exemple `projet-java`) et la copier tout de suite, elle n'est affichée qu'une fois.
4. Le compte gratuit donne 100 crédits. Un crédit vaut 1 dollar et la transcription coûte une fraction de crédit par heure d'audio : c'est largement suffisant pour le projet. Quand les crédits sont épuisés, le service s'arrête (ne pas ajouter de carte bancaire).

**Chaque membre crée sa propre clé. La clé ne doit jamais être écrite dans un fichier du dépôt, ni envoyée dans le groupe.**

### Fournir la clé au programme

Le moteur reçoit la clé dans son constructeur. En attendant le fichier de configuration du projet, on la lit dans la variable d'environnement `SM_KEY` :

```powershell
# Windows, pour la fenêtre PowerShell en cours seulement
$env:SM_KEY = "COLLER_LA_CLE_ICI"

# Windows, de façon permanente (fermer puis rouvrir IntelliJ et les terminaux ensuite)
setx SM_KEY "COLLER_LA_CLE_ICI"
```

```bash
# Linux / macOS
export SM_KEY="COLLER_LA_CLE_ICI"
```

### Utilisation dans le code

```java
TranscriptionEngine engine = new SpeechmaticsEngine(System.getenv("SM_KEY"));

try {
    List<Segment> segments = engine.transcribe(Path.of("audio.wav"), "fr");
    for (Segment s : segments) {
        System.out.println(s.startMs() + " -> " + s.endMs() + " : " + s.text());
    }
} catch (TranscriptionException e) {
    // message lisible : clé invalide (401), quota épuisé, réseau coupé, job rejeté...
    System.err.println(e.getMessage());
}
```

`transcribe` attend la fin du job (vérification toutes les 3 secondes, abandon après 10 minutes) :
il doit donc être appelé **dans une tâche d'arrière-plan** (`javafx.concurrent.Task`) et jamais dans le thread de l'interface.
En cas d'annulation (`Thread.interrupt()`), il lève une `TranscriptionException` et le signal d'interruption est conservé.

### Tests

- `mvn test` lance les tests du moteur : ils utilisent un **faux serveur local** et un vrai JSON enregistré (`src/test/resources/transcript.json`). Aucun accès réseau, aucune clé, aucun crédit consommé.
- `SpeechmaticsManualCheck` est un programme à lancer à la main avec la vraie API (il consomme un peu de crédit). Il lit la clé dans `SM_KEY` et prend le fichier audio en argument :

```
SpeechmaticsManualCheck <fichier-audio> [langue]
```

## Prérequis et configuration

- **JDK Java 21** pour compiler et exécuter le projet. Vérifier avec `java -version` et `javac -version`.
- **Apache Maven** accessible dans le `PATH`. Vérifier avec `mvn -version` que Maven utilise le JDK 21.
- **FFmpeg** pour extraire et découper l’audio. Placer `ffmpeg` dans le `PATH` pour la suite complète de tests et vérifier avec `ffmpeg -version`. Pour l’extracteur, le code accepte aussi la propriété Java `ffmpeg.path` ou la variable d’environnement `FFMPEG_PATH`, dans cet ordre de priorité avant le `PATH`.

Pour utiliser Speechmatics, fournir la clé au constructeur de `SpeechmaticsEngine`. La section précédente montre comment la lire depuis `SM_KEY`. Pour utiliser Whisper en local avec `WhisperLocalEngine.fromEnv()`, définir `WHISPER_CLI` avec le chemin de l’exécutable whisper.cpp et `WHISPER_MODEL` avec le chemin du fichier modèle. La démonstration `WhisperDemo` lit le chemin de son fichier audio depuis `WHISPER_AUDIO`.

## Export TXT et SRT

Les deux moteurs fournissent une `List<Segment>`. Chaque `Segment` contient le texte ainsi que `startMs` et `endMs`, exprimés en millisecondes depuis le début du média à exporter. Les exporteurs traitent la liste dans l’ordre fourni.

| Classe | Rôle |
|---|---|
| `SubtitleExporter` | Interface commune qui reçoit la liste des segments et un `Path` de destination. |
| `TxtExporter` | Écrit le texte en UTF‑8 et ajoute un saut de ligne après chaque segment. Les accents, espaces et sauts de ligne présents dans le texte sont conservés. |
| `SrtExporter` | Écrit en UTF‑8 un bloc par segment, numéroté à partir de 1. Chaque bloc contient une plage horaire au format `HH:mm:ss,SSS --> HH:mm:ss,SSS` et les blocs sont séparés par une ligne vide. Par exemple, 62 345 ms deviennent `00:01:02,345`. |

```java
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import ma.ensa.transcripteur.export.SrtExporter;
import ma.ensa.transcripteur.export.TxtExporter;
import ma.ensa.transcripteur.model.Segment;

class ExempleExport {
    public static void main(String[] args) throws IOException {
        List<Segment> segments = List.of(
                new Segment(0, 1_250, "Bonjour."),
                new Segment(1_250, 2_500, "Voici la transcription."));

        new TxtExporter().export(segments, Path.of("transcription.txt"));
        new SrtExporter().export(segments, Path.of("transcription.srt"));
    }
}
```

Les exporteurs valident les entrées avant l’écriture. La liste, la destination, les segments et leurs textes doivent être renseignés. Les horodatages doivent être positifs ou nuls, et la fin doit être supérieure ou égale au début. Une liste vide produit un fichier vide. Un fichier de destination existant est remplacé. Une erreur d’écriture, par exemple un dossier parent absent, remonte sous forme d’`IOException` et peut être signalée par l’appelant.

### Intégration dans un futur contrôleur JavaFX

Le contrôleur peut récupérer la liste finale du moteur et utiliser un `FileChooser` pour obtenir la destination et choisir l’implémentation de `SubtitleExporter`. Si l’utilisateur annule, le contrôleur termine l’action. Après confirmation du chemin, il peut appeler `export(segments, destination)` dans une `Task<Void>` pour garder l’interface réactive et afficher un message si la tâche échoue avec une `IOException`. Les exporteurs utilisent uniquement l’API Java standard et le modèle `Segment`. Leur appel ne demande aucune modification des moteurs.

## Lancer les tests du projet

Depuis le dossier qui contient `pom.xml`, exécuter :

```shell
mvn clean test
```

Cette commande nettoie les fichiers générés par la compilation précédente, recompile le projet et exécute la suite JUnit 5. Les tests audio utilisent FFmpeg. Les tests automatisés des moteurs utilisent des données de test et un serveur HTTP local pour Speechmatics. Ils ne nécessitent aucune clé Speechmatics ni installation de Whisper. Les rapports sont disponibles dans `target/surefire-reports/`.
## Interface (JavaFX)

Fenêtre à trois onglets : Transcription, Recherche, Historique. L'écran Transcription est décrit en FXML (`TranscriptionView.fxml`, modifiable avec Gluon Scene Builder) et stylé par `transcription.css`.

### Onglet Transcription
1. Coller un lien YouTube ou choisir un fichier (vidéo : mp4, mkv, avi, mov, webm, m4v ; audio : wav, mp3, m4a, aac, flac, ogg).
2. Choisir la langue (fr, en, ar), puis cliquer sur **Transcrire**.
3. La barre de progression suit les étapes (téléchargement, extraction audio, transcription). Le texte horodaté s'affiche dans le tableau.
4. Une fois la transcription terminée, les boutons **Exporter SRT** (sous-titres horodatés) et **Exporter TXT** (texte brut) enregistrent le résultat dans le fichier de ton choix.

Le travail tourne en arrière-plan : la fenêtre ne se fige pas. En cas d'erreur (lien invalide, fichier introuvable, moteur absent), un message s'affiche.

### Lancer l'application
Lancer la classe `ma.ensa.transcripteur.ui.Launcher` (Eclipse : clic droit, Run As, Java Application).

### Prérequis
- `ffmpeg` et `yt-dlp` dans le PATH.
- Variables d'environnement :
  - `WHISPER_CLI` : chemin de `whisper-cli.exe` ; `WHISPER_MODEL` : chemin du modèle `.bin` (voir `WHISPER.md`).
  - `SM_KEY` (facultative) : clé API Speechmatics. Avec `SM_KEY` et Whisper, Speechmatics est essayé en premier et Whisper sert de secours. Sans `SM_KEY`, Whisper transcrit seul.
- Ne jamais écrire la clé dans un fichier du dépôt.

### Données
Les transcriptions sont enregistrées dans `~/.transcripteur/transcripteur.db` (SQLite, hors du dépôt).
