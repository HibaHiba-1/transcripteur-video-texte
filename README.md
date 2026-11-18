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
