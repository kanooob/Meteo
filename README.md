# Météo

**Version actuelle : `0.2.0`** (versioning [SemVer](https://semver.org/lang/fr/) synchronisé entre `app/build.gradle.kts`, `strings.xml`, les réglages de l'application et ce README).

Application Android météo moderne, conçue à neuf en **Kotlin + Jetpack Compose** (`minSdk 26`, `targetSdk 37`), visuellement inspirée de l'expérience Samsung Météo sans reprendre aucune image, icône ou fond propriétaire.

## Fonctionnalités

- **Fond dynamique animé en Compose Canvas (60 fps visé)** :
  - Dégradés célestes et animations calculés selon la **condition météo WMO** et le **moment de la journée** réel de la ville (`nuit`, `aube`, `jour`, `crépuscule`) calculé à partir de `sunrise` et `sunset`.
  - Scènes dédiées : ciel dégagé jour (soleil avec halo pulsant), ciel dégagé nuit (étoiles scintillantes, croissant de lune), aube/crépuscule, nuageux en parallaxe multicouches, brouillard dérivant, bruine/pluie (densité selon le code WMO), averses fortes inclinées par le vent, neige oscillante, orage avec éclairs occasionnels, grêle rapide.
  - Moteur de particules à capacité bornée avec recyclage sur place, pause automatique en arrière-plan, respect du réglage utilisateur et du mode économie d'énergie Android.
  - **Fondu enchaîné fluide (1,5 s)** lors du changement de condition, d'heure solaire ou de ville.
  - Voile sombre discret en bas d'écran pour garantir la lisibilité du texte blanc sur tous les fonds.
- **Interface épurée inspirée de la météo Samsung** :
  - En-tête plein écran : ville, heure de mise à jour, température monumentale (`94 sp`, fine), condition météo, ressenti, max/min du jour.
  - Cartes translucides arrondies : prévisions **48 h** horizontales, prévisions **10 jours** avec barres min-max dégradées, puis grille 2 colonnes : **Vent** (vitesse, boussole directionnelle, rafales), **Humidité**, **Indice UV**, **Soleil** (arc avec position en temps réel, lever/coucher), **Pression**, **Précipitations**.
  - **Icônes météo vectorielles originales** dessinées en Compose Canvas.
  - Balayage horizontal (`HorizontalPager`) entre villes favorites, *pull-to-refresh*, recherche mondiale de villes.
- **Réglages simples** : °C / °F, km/h ou m/s, ville par défaut, activation/désactivation des animations du fond.
- **Confidentialité absolue** : aucune télémétrie, aucun compte, aucune clé API. La position GPS fraîche n'est utilisée que pour interroger Open-Meteo et est stockée uniquement dans le cache local de l'appareil.

## Source des données

- **Open-Meteo** (gratuite, sans clé API) : [https://open-meteo.com/](https://open-meteo.com/)
  - Prévisions : `https://api.open-meteo.com/v1/forecast`
  - Géocodage / recherche de villes : `https://geocoding-api.open-meteo.com/v1/search`
- Ville par défaut au premier lancement (sans permission GPS) : **Pau** (`43.295492, -0.368481`).
- Cache local hors ligne via DataStore avec mention « Hors ligne • mis à jour à HH:mm ».

## Installation

1. Cloner ou ouvrir le projet dans **Android Studio** (support Kotlin / AGP récent).
2. Laisser Gradle synchroniser les dépendances.
3. Lancer l'application sur un appareil ou émulateur **Android 8.0+ (API 26 minimum)**.

### Tests unitaires

```bash
./gradlew :app:testDebugUnitTest
```

Les tests couvrent :
- La traduction complète en français des codes météo WMO (`WmoWeatherTest`).
- Le calcul du moment de la journée et la sélection des scènes animées (`WeatherSceneTest`).
- Le parsing Moshi de réponses réelles d'exemple Open-Meteo forecast et geocoding (`OpenMeteoParsingTest`).

## Captures d'écran

> *À ajouter prochainement : ciel dégagé jour, nuit étoilée, pluie/orage, prévisions 10 jours et réglages.*

## Versioning (SemVer)

- **`0.2.0`** *(actuelle)* : ajout du vrai fond d'écran animé système (`WallpaperService`), moteur graphique unifié partagé entre l'app Compose et le fond d'écran, rafraîchissement batterie optimisé via **WorkManager** (45 min, réutilisation du cache < 30 min), écran dédié de réglages avec aperçu en direct, infos discrètes optionnelles, contrôle d'intensité des particules et bouton d'activation rapide dans les réglages de l'app.
- **`0.1.0`** : première version fonctionnelle complète (API Open-Meteo, cache local, GPS frais, fond dynamique animé, interface complète et tests unitaires).

Règle d'auto-évaluation appliquée :
- `PATCH` (`0.2.x`) : corrections de bugs, ajustements visuels ou traductions.
- `MINOR` (`0.x.0`) : nouvelles fonctionnalités rétrocompatibles (ex. alertes météo, widgets, nouvelles scènes).
- `MAJOR` (`x.0.0`) : première version publique stable (`1.0.0`) ou refonte majeure du format de cache.

## Limites connues

- Pas encore de widget d'écran d'accueil Android.
- Pas de notifications d'alertes météo en arrière-plan.
- Le flou temps réel derrière les cartes privilégie la transparence givrée optimisée (meilleure fluidité sur tous les GPU mobiles API 26+).
- Le nom de travail « Météo » pourra être remplacé ultérieurement dans `strings.xml`, `settings.gradle.kts` et `metadata.json`.

## Licence

Distribué sous licence [MIT](LICENSE).
