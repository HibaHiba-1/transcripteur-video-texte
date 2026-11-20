# Moteur local Whisper (rôle 4, partie A)

Classe : `ma.ensa.transcripteur.whisper.WhisperLocalEngine`, le moteur de secours.
Il lance `whisper-cli` (whisper.cpp 1.9.5) comme processus externe et convertit
son JSON en `List<Segment>` (temps en millisecondes). Son nom (`name()`) est
`whisper-local`.

## Installation (Windows)
1. Installer Visual Studio avec la charge de travail « Développement Desktop en C++ »
   et CMake.
2. Télécharger le code source de whisper.cpp 1.9.5 (page Releases de
   `ggml-org/whisper.cpp`, « Source code (zip) ») et le décompresser hors du dépôt.
3. Compiler dans le dossier de whisper.cpp :
   ```
   cmake -B build
   cmake --build build --config Release
   ```
   L'exécutable est `build\bin\Release\whisper-cli.exe`. Garder ses DLL dans le
   même dossier.
4. Télécharger le modèle : `models\download-ggml-model.cmd base`. Le script enregistre
   `ggml-base.bin` à la racine de whisper.cpp : le déplacer dans `models\`.

Ne jamais committer l'exécutable, les DLL ni les modèles.

## Configuration (variables d'environnement)
- `WHISPER_CLI` : chemin de `whisper-cli.exe`
- `WHISPER_MODEL` : chemin du modèle `.bin`

## Utilisation
```java
TranscriptionEngine engine = WhisperLocalEngine.fromEnv();
List<Segment> segments = engine.transcribe(Path.of("audio.wav"), "fr");
```
L'audio doit être un WAV mono 16 kHz, produit par ffmpeg. Les erreurs (exécutable,
modèle ou audio introuvable, échec du processus, délai dépassé, JSON invalide) sont
signalées par une `TranscriptionException`.

## Essai manuel
Classe de test `WhisperDemo` : variables `WHISPER_CLI`, `WHISPER_MODEL` et
`WHISPER_AUDIO`, argument : code de langue (`fr`, `en`, `ar`).

## Résultats des essais
Machine : portable étudiant, processeur uniquement (4 threads, sans GPU).

| Modèle | Audio | Durée audio | Temps de calcul | Remarque |
|--------|-------|-------------|-----------------|----------|
| base | jfk.wav (anglais) | 11 s | 4 s | texte correct |
| base | voix de synthèse (français) | 16,4 s | 6 à 7 s | 3 segments, une faute : « orodaté » |
| small | voix de synthèse (français) | 16,4 s | 18 s | 4 segments, deux fautes : « orodaté », « claire » |

Conclusion : `base` est environ 2,5 fois plus rapide que `small` et aussi précis sur
cet essai. Il reste le modèle par défaut du moteur de secours. Limite : un seul audio
de synthèse, très propre. À retester avec une voix réelle, du bruit ou de l'arabe.