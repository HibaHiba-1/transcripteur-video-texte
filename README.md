# transcripteur-video-Text

## Prérequis et lancement

- **JDK Java 21** et **Apache Maven**. Vérifier avec `mvn -version` que Maven utilise Java 21.
- **FFmpeg** dans le `PATH` pour l’extraction audio et la suite complète de tests. Vérifier avec `ffmpeg -version`. L’extracteur accepte aussi la propriété Java `ffmpeg.path` ou la variable `FFMPEG_PATH`, dans cet ordre de priorité avant le `PATH`.
- **yt-dlp** dans le `PATH` pour les liens YouTube. Vérifier avec `yt-dlp --version`.
- **Au moins un moteur de transcription configuré** pour transcrire un média.

| Moteur | Configuration |
|---|---|
| Speechmatics | Une connexion Internet et une clé API EU1, fournie via la variable `SM_KEY`. |
| Whisper local | Un exécutable whisper.cpp indiqué par `WHISPER_CLI` et un fichier modèle indiqué par `WHISPER_MODEL`. Voir [WHISPER.md](WHISPER.md) pour l’installation et l’essai manuel. |

Si un seul moteur est configuré, l’application utilise celui-ci. Si les deux sont configurés, elle essaie Speechmatics en premier et bascule sur Whisper en cas d’échec de transcription.

Depuis le dossier qui contient `pom.xml`, lancer l’application avec la commande suivante, vérifiée sous Windows.

```shell
mvn javafx:run
```

Depuis un IDE configuré pour le projet Maven, le point d’entrée est `ma.ensa.transcripteur.ui.Launcher`.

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

1. Créer un compte sur le portail Speechmatics (`portal.speechmatics.com`).
2. Vérifier que la région affichée en haut à gauche est **EU1** (le client utilise l'adresse `eu1.asr.api.speechmatics.com`).
3. Menu **API Keys** : créer une clé (par exemple `projet-java`) et la copier tout de suite, elle n'est affichée qu'une fois.

**Chaque membre crée sa propre clé. La clé ne doit jamais être écrite dans un fichier du dépôt, ni envoyée dans le groupe.**

### Fournir la clé au programme

L’application lit la variable d’environnement `SM_KEY` et transmet la clé au constructeur de `SpeechmaticsEngine`. Définir la variable dans le terminal qui lance Maven.

```powershell
# Windows, pour la fenêtre PowerShell en cours seulement
$env:SM_KEY = "COLLER_LA_CLE_ICI"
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

## Export TXT et SRT

Dans l’onglet **Transcription**, attendre que le tableau affiche le résultat, puis cliquer sur **Exporter TXT** pour le texte brut ou **Exporter SRT** pour les sous-titres horodatés. Choisir le dossier et le nom du fichier, puis confirmer l’enregistrement. Fermer le dialogue annule l’action. Le contrôleur lance l’écriture en arrière-plan et affiche le chemin du fichier ou un message d’erreur.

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

Le contrôleur JavaFX `TranscriptionController` exporte les segments par ordre chronologique, quel que soit le tri du tableau. Le statut de l’export s’affiche séparément de la progression de la transcription.

## Lancer les tests du projet

Depuis le dossier qui contient `pom.xml`, exécuter :

```shell
mvn clean test
```

Cette commande nettoie les fichiers générés par la compilation précédente, recompile le projet et exécute la suite JUnit 5. Les tests audio utilisent FFmpeg. Les tests automatisés des moteurs utilisent des données de test et un serveur HTTP local pour Speechmatics. Ils ne nécessitent aucune clé Speechmatics ni installation de Whisper. Les rapports sont disponibles dans `target/surefire-reports/`.

## Interface (JavaFX)

Fenêtre à trois onglets : Transcription, Recherche, Historique. L'écran Transcription est décrit en FXML (`TranscriptionView.fxml`, modifiable avec Gluon Scene Builder) et stylé par `transcription.css`.

### Onglet Transcription
1. Coller un lien YouTube ou choisir un fichier local. Le filtre du sélecteur liste les extensions MP4, MKV, MP3, M4A et WAV.
2. Choisir la langue (fr, en, ar), puis cliquer sur **Transcrire**.
3. La barre de progression suit les étapes (téléchargement, extraction audio, transcription). Le texte horodaté s'affiche dans le tableau.

Le travail tourne en arrière-plan : la fenêtre ne se fige pas. En cas d'erreur (lien invalide, fichier introuvable, moteur absent), un message s'affiche.

### Onglets Recherche et Historique

Dans `main`, les deux onglets affichent « À venir ». Le code de leurs écrans est sur les branches `feature/recherche` et `feature/historique-transcriptions`.

### Données
Les transcriptions sont enregistrées dans `~/.transcripteur/transcripteur.db` (SQLite, hors du dépôt).

## Limites actuelles

- **Médias longs** — Le pipeline envoie le WAV entier au moteur. Le découpage audio existe comme composant séparé : la transcription par morceaux et le recalage des horodatages restent à raccorder.
- **JAR** — `mvn package` produit un JAR sans point d’entrée dans le manifeste. Pour ouvrir l’application, utiliser `mvn javafx:run`.
- **Vérification** — Le démarrage JavaFX et la suite automatisée ont été vérifiés sous Windows. La recette complète avec un média réel, un moteur configuré et un export depuis l’interface reste à effectuer.
