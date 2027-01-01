# Météo

**Version actuelle : `0.14.0`** (versioning [SemVer](https://semver.org/lang/fr/) synchronisé entre `app/build.gradle.kts`, `strings.xml`, les réglages de l'application et ce README).

Application Android météo moderne, conçue en **Kotlin + Jetpack Compose** (`minSdk 26`, `targetSdk 37`), visuellement inspirée de l'expérience Samsung Météo sans reprendre aucune image, icône ou fond propriétaire.

## Résumé des changements (`0.14.0`)

### Lot 1 — Un seul arbre de réglages clair
- **Unification complète** : `SettingsSheet` (application) et `WallpaperSettingsActivity` (fond d'écran animé système) partagent exactement le même écran (`UnifiedSettingsContent`) structuré en **9 catégories par usage**, sans doublon :
  1. `Affichage et unités`
  2. `Fond d'écran animé`
  3. `Nuit et lever`
  4. `Couleurs et palettes`
  5. `Fêtes et événements`
  6. `Alertes`
  7. `Villes et favoris`
  8. `Démo` *(catégorie isolée, badge `DÉMO` et retour à la météo réelle toujours visible)*
  9. `À propos`
- **Navigation, recherche et état** : carte d'état en haut (ville par défaut, fond animé actif ou non, nuit forcée active ou automatique, alertes actives), recherche insensible aux accents, résumé dynamique d'une ligne par catégorie et aperçu en direct intégré dans les catégories visuelles (`Fond d'écran animé`, `Nuit et lever`, `Couleurs et palettes`, `Fêtes et événements`, `Démo`).
- **Libellés harmonisés** : suppression des tournures « Auto (date réelle) », « Auto (réel) », « Réelle (auto) » et « Auto (…) », abréviations explicitées (`Android 12 ou plus récent`, `Rouge, Vert, Bleu`, `version 0.14.0`), français et accords vérifiés.

### Lot 2 — Écran principal et luminosité solaire réaliste
- **Rayonnement solaire Open-Meteo** : ajout de `shortwave_radiation`, `direct_radiation` et `diffuse_radiation` aux appels et modèles (`current` et `hourly`), avec repli propre sur l'heure solaire et la couverture nuageuse si une donnée manque.
- **Scènes de jour réalistes (`SceneBrightnessResolver`)** : la pluie de jour reste une lumière diffuse grise claire (jamais une quasi-nuit) ; fortes averses, brouillard, neige et ciel couvert suivent la vraie luminosité solaire et ne s'assombrissent qu'au crépuscule, la nuit ou sous un orage chargé.
- **Hiérarchie et lisibilité** : ville, température et condition en premier, alertes ensuite (défilables pour ne jamais masquer les tuiles ni faire disparaître la ville), voile de lisibilité adaptatif sur ciels lumineux, pluie claire, neige, brouillard et plein soleil.
- **Cohérence des données** : icônes 48 h alignées sur les probabilités et codes WMO, courbe continue de température, précipitations et pression cohérentes entre résumé et détail, flèche de vent sans ambiguïté (« De … vers … »).

### Lot 3 — Finition, Material You, recherche et accessibilité
- **Icône adaptative, icône monochrome et Material You** :
  - 7 palettes intégrées (`Océan`, `Forêt`, `Ambre`, `Lavande`, `Ardoise`, `Corail`, `Nuit`) et 3 couleurs personnalisées.
  - Régénération de l'image statique (conservée dans le stockage interne privé `filesDir/static_palette_wallpaper.png` et applicable à l'écran de verrouillage ou d'accueil) **et** mise à jour immédiate de `WallpaperColors` via `MeteoWallpaperService.onComputeColors()` + `notifyColorsChanged()`, sans réinstaller ni réappliquer le fond d'écran animé lorsqu'il est actif.
  - Icône monochrome thématique propre (`ic_launcher_monochrome.xml`, silhouette soleil/nuage/colline compatible Pixel et Samsung One UI).
  - Explication honnête dans l'interface sur le délai du lanceur pour les icônes adaptatives et la pause du fond animé si l'écran d'accueil est remplacé par une image statique.
- **Recherche de ville** : résultats locaux et du pays de l'utilisateur en priorité (`Brest`, Bretagne avant `Brest`, Biélorussie) ; une ville consultée n'est jamais ajoutée aux favoris en silence.
- **Widgets** : teintés aux couleurs de la scène active ; le tap ouvre directement la ville affichée.
- **Source secondaire injoignable (ReliefWeb)** : signalement sobre persistant dans DataStore (`pref_dismissed_unreachable_sources`) une fois fermé par l'utilisateur (toujours affiché si toutes les sources applicables sont injoignables).
- **Accessibilité** : zones tactiles minimales de `48 dp` (dont les curseurs Rouge / Vert / Bleu dans `ColorsAndIconSection` et les filtres `WallpaperFeatureSections`) et respect des tailles de police système.

## Où chaque ancien réglage a déménagé

Toutes les clés `DataStore` existantes sont conservées à l'identique dans `LocalMeteoStore` : aucune préférence enregistrée n'est perdue lors de la mise à jour.

| Ancien emplacement (`0.13.0`) | Nouvel emplacement unique (`0.14.0`) |
| --- | --- |
| Unités °C/°F et vent (`SettingsSheet`) | `Affichage et unités` |
| Animations de l'application (`SettingsSheet`) | `Affichage et unités` |
| Animations, infos discrètes, mode superposition, intensité des particules (`WallpaperSettingsActivity`) | `Fond d'écran animé` |
| Rester en nuit jusqu'au lever, horaires semaine/week-end, appliquer à l'app, déclencheurs Ne pas déranger / Silencieux / Sommeil, aperçu transition 10 min, style de nuit forcée | `Nuit et lever` |
| Source de couleur, palettes prédéfinies, intensité, accord app/widget (`WallpaperSettingsActivity`) + couleurs personnalisées / icône / image statique | `Couleurs et palettes` |
| Animations de fêtes et événements, catégories, anniversaire local | `Fêtes et événements` |
| Pastille d'alerte fond d'écran, effets catastrophe (app et fond), état des sources | `Alertes` |
| Ville par défaut (`SettingsSheet`), ville du fond d'écran (`WallpaperSettingsActivity`), recherche et favoris | `Villes et favoris` |
| Mode démo catastrophes, variantes météo, phénomènes, phase de lune, quantité de pluie, forcer la nuit, fête de démo | `Démo` *(isolée)* |
| Version, sources, confidentialité, licence | `À propos` |

## Vérifier qu'aucun réglage n'a été perdu

1. **Vérification automatique (DataStore & modèles)** : toutes les clés historiques (`pref_*` et `wp_*`) sont intactes dans `app/src/main/java/com/example/data/local/LocalMeteoStore.kt` ; seule la clé optionnelle `pref_dismissed_unreachable_sources` a été ajoutée.
2. **Tests unitaires** :
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
   Couvre notamment `MenuAndPolish014Test` (arbre à 9 catégories, recherche insensible aux accents, compteur démo, couleurs personnalisées, classement Brest France/Biélorussie, cohérence pression/précipitations), `SolarBrightnessTest` (rayonnement solaire, pluie de jour lumineuse vs nuit/orage, repli sans rayonnement, mapper Open-Meteo, libellés harmonisés, palette statique), ainsi que `WeatherVariantTest`, `WindSyncTest`, `NativeSceneRendererTest`, `AlertsTest`, `SunCalculatorTest`, `WmoWeatherTest`, `WeatherSceneTest` et `OpenMeteoParsingTest`.
3. **Vérification manuelle** : ouvrir les réglages depuis l'application et depuis le sélecteur de fond d'écran Android et vérifier que les 9 mêmes catégories et vos valeurs enregistrées apparaissent à l'identique.

## Sources des données

- **Open-Meteo Forecast** (sans clé API) : `https://api.open-meteo.com/v1/forecast` (inclut `shortwave_radiation`, `direct_radiation`, `diffuse_radiation`)
- **Open-Meteo Geocoding** (sans clé API) : `https://geocoding-api.open-meteo.com/v1/search`
- **Open-Meteo Air Quality** (sans clé API) : `https://air-quality-api.open-meteo.com/v1/air-quality`
- **MeteoAlarm (EUMETNET)** (sans clé API) : `https://feeds.meteoalarm.org/api/v1/warnings/feeds-{country}`
- **National Weather Service** (sans clé API) : `https://api.weather.gov/alerts/active?point={lat},{lon}`
- **GDACS** (sans clé API) : `https://www.gdacs.org/gdacsapi/api/events/geteventlist/SEARCH`
- **ReliefWeb (OCHA)** (sans clé API) : `https://api.reliefweb.int/v1/disasters`
- **USGS Earthquakes** (sans clé API) : `https://earthquake.usgs.gov/fdsnws/event/1/query`

## Versioning (SemVer)

- **`0.14.0`** *(actuelle — bump `MINOR` unique depuis `0.13.0`)* : arbre unique de réglages en 9 catégories avec recherche/état/démo isolée, luminosité des scènes pilotée par le rayonnement solaire Open-Meteo (pluie/brouillard/neige/couvert réalistes de jour), Material You synchronisé via `WallpaperColors` + image statique régénérée + icône monochrome propre, persistance du masquage des sources injoignables et polish accessibilité `48 dp`.
- **`0.13.0`** : palettes de fond, modes nuit forcée et animations festives locales.
- **`0.12.0`** : paysage unifié, phénomènes démo visibles, cohérence données/UI et tri recherche France/proximité.
- **`0.9.1`** : recyclage hors écran des nuages/brouillard et `softPuff` sans contour.
- **`0.9.0`** : moteur de vent unifié et synchronisé.
- **`0.8.0`** : refonte visuelle partagée app + fond d'écran animé, qualité de l'air et 82/82 variantes.
- **`0.1.0`** – **`0.7.0`** : socle météo, fond d'écran animé système, alertes multi-sources et mode démo initial.

## Limites connues

- **Icônes adaptatives** : Android impose des alias d'activité intégrés ; les 7 palettes prédéfinies s'appliquent sans réinstallation, selon le rafraîchissement du lanceur (immédiat ou au redémarrage du lanceur).
- **Fond d'écran statique** : appliquer l'image statique sur l'écran d'accueil remplace le fond animé actif (le bouton *Verrouillage* conserve le fond animé sur l'accueil).
- **Open-Meteo Radiation / Air Quality** : si un champ manque temporairement, l'application bascule proprement sur le repli solaire/nuageux sans bloquer l'affichage.

## Licence

Distribué sous licence [MIT](LICENSE) — `Copyright (c) 2026 kanooob`.
