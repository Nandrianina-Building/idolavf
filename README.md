# Idôla — Petit bac multijoueur local (Android)

Application Android (Kotlin, Jetpack Compose, Hilt, Room, DataStore) pour jouer au petit bac entre amis
**sans Internet** : un téléphone héberge la partie (serveur Ktor + WebSocket), les autres s'y connectent
par Wi-Fi / point d'accès mobile via QR code, découverte automatique ou adresse IP.

## Compiler avec GitHub Actions

1. Créez un dépôt GitHub et poussez le contenu de ce dossier (la racine du dépôt contient `settings.gradle.kts`).
2. Le workflow `.github/workflows/android.yml` se lance au push : onglet **Actions** → artefact **Idola-debug-apk**.
3. Pour publier l'APK dans une Release : `git tag v1.0.0 && git push --tags`.

Le workflow utilise Gradle 8.9 fourni par l'action (aucun `gradlew` à commiter) et Java 17.
L'APK est un APK *debug* installable directement. Pour un APK *release* signé, ajoutez un keystore
via les secrets GitHub et une configuration `signingConfigs`.

## Architecture

| Couche | Dossier | Rôle |
|---|---|---|
| Moteur de jeu | `core/` | Règles faisant autorité : tirage, verrouillage FINI, correction anonyme, litiges, doublons, score, sauvegarde. Kotlin pur, testé. |
| Réseau | `net/` | `GameHost` (serveur Ktor CIO), `GameClient` (reconnexion automatique), découverte UDP, lien QR. JVM pur. |
| Données | `data/` | Room (partie récupérable + historique), DataStore (préférences, session), contrôleur d'hôte, sons/vibrations. |
| UI | `ui/` | Compose Material 3, thème sombre par défaut, navigation, écrans. |

Le serveur est la seule source de vérité : les clients n'envoient que des commandes et reçoivent leur vue
personnalisée (les auteurs des feuilles ne sont jamais transmis aux correcteurs).

## Règles de jeu retenues (là où le cahier des charges laissait un choix)

- **Égalité** = réponse valide mais identique à d'autres (score `tie`, 1 pt par défaut). Les doublons sont
  seulement signalés au correcteur (« identique à N autre(s) ») : jamais de validation automatique.
- **Correction** : 2 correcteurs par feuille dès 3 joueurs connectés, 1 sinon ; équilibrée, jamais sa propre
  feuille, variée d'une manche à l'autre.
- **Litige** (décisions différentes) : un 3e joueur (ni auteur ni correcteur) départage ; décision finale =
  majorité. Sans majorité ou sans 3e joueur disponible : **Égalité** (décision intermédiaire).
- **Délais** : une correction non rendue à temps est abandonnée ; sans aucun vote, la réponse est acceptée
  (OUI si unique, Égalité si doublon). Un correcteur déconnecté plus de 15 s ne bloque pas la partie.
- **FINI** : verrouille immédiatement toutes les feuilles. Les réponses sont synchronisées vers le serveur
  environ 250 ms après chaque frappe ; les toutes dernières frappes d'un joueur peuvent donc être perdues.
- **Reprise** : l'état est sauvegardé à chaque changement. Après redémarrage, l'hôte voit « Reprendre » ; la partie
  restaurée est suspendue (minuteurs figés) jusqu'à ce que l'hôte appuie sur « Reprendre ».
- Classement : égalités de score = même position (1, 1, 3).

## Tests

- `app/src/test/.../core` : règles du moteur (verrouillage, tirage sans répétition, attribution, litiges, barème,
  doublons, minuteurs, reconnexion, restauration).
- `app/src/test/.../net` : lien QR et test d'intégration réseau (vrai serveur Ktor + clients WebSocket).

```
gradle testDebugUnitTest
```

## Limites connues

- La découverte automatique utilise la diffusion UDP : certains routeurs/hotspots isolent les clients ; le QR code et
  la saisie de l'adresse IP restent alors disponibles.
- Interface en français uniquement.
- Pas de chiffrement (WebSocket `ws://` en clair sur le réseau local) ; le mot de passe de salle protège l'accès, pas l'écoute.
