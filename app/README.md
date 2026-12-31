# Météo

**Version actuelle : `0.10.0`** (`versionCode = 11`, versioning [SemVer](https://semver.org/lang/fr/) synchronisé entre `build.gradle.kts`, `strings.xml`, les réglages de l'application et ce README).

Application Android météo moderne, conçue en **Kotlin + Jetpack Compose** (`minSdk 26`, `targetSdk 37`), visuellement inspirée de l'expérience Samsung Météo sans reprendre aucune image, icône ou fond propriétaire.

## Nouveautés de la version `0.10.0` (8 lots)

1. **Phases de la lune réelles** (`MoonCalculator`)
   - Calcul astronomique local (cycle synodique de 29,53 jours, aucun appel réseau).
   - 8 phases réelles avec terminateur orienté selon l'hémisphère nord/sud de la ville.
   - Éclairage du ciel nocturne, nuages, colline, reflets, étoiles et Voie lactée modulés par la luminosité réelle de la lune.
   - Tuile **Soleil & Lune** avec nom en français, pourcentage éclairé, âge en jours et dates des prochaines pleine et nouvelle lune. Mode démo pour forcer chaque phase.
2. **Nuages et particules aux bordures**
   - Recyclage uniquement lorsque l'élément (nuage, trait de vent, brouillard, fumée, poussière, feuille) est entièrement hors écran, largeur réelle et flou inclus.
   - Dégradés radiaux et bords fondus partout pour supprimer les coupes nettes, ellipses dures et traits rectangulaires.
3. **Intempéries sur la colline et l'horizon** (`LandscapeAnimator`)
   - Neige qui s'accumule et fond sur les crêtes et toits, pluie en filets sur les pentes avec éclaboussures/brume au sol, inondation qui monte contre la colline en submergeant d'abord le bas de la ville, brouillard accroché dans les creux, givre/gelée blanche matinale, végétation courbée par le vent, flashs d'orage éclairant les crêtes, feu de forêt progressant sur un versant avec fumée, sécheresse jaunissant puis craquelant les pentes, arc-en-ciel derrière la colline, soleil et lune suivant la vraie courbe derrière l'horizon avec halo sur la crête.
   - Transitions douces et accumulation/fonte progressives.
4. **Fond d'écran qui reste dans la nuit jusqu'au lever** (`NightHoldResolver`)
   - Option désactivée par défaut dans **Personnaliser le fond d'écran**.
   - Heure de lever réglable séparément pour la semaine et le week-end, fondu doux de 10 min vers la vraie lumière du jour.
   - La météo affichée reste la vraie météo ; les alertes graves (**Rouge** / **Violette**) ne sont **jamais** masquées. Option pour étendre aussi à l'application.
5. **Fond d'écran sans interface (`WallpaperOverlayMode`)**
   - Choix fin : **Affichage normal** (par défaut), **Alertes graves uniquement** ou **Scène pure (tout masquer)**.
6. **Widget écran d'accueil style Samsung Météo**
   - 3 tailles : **Compact (2×2)**, **Moyen (4×2)** et **Grand (4×3)** avec prévisions horaires et journalières.
   - Fond généré depuis le vrai moteur `NativeSceneRenderer` (avec phase de lune et état du paysage), mise à jour économe via `WorkManager` alignée sur le rafraîchissement existant, tap ouvrant l'app directement sur la bonne ville.
   - Suit la ville du fond d'écran ou une ville choisie lors de la configuration du widget.
7. **Composants et tuiles cliquables** (`MetricDetailSheet`)
   - Cliquer sur l'en-tête température, les cartes horaires/10 jours ou chaque tuile (Vent, Humidité & point de rosée, UV & conseils, Soleil & Lune, Pression & tendance, Précipitations, Qualité de l'air) ouvre une feuille détaillée avec graphique, valeurs horaires et explication courte en français.
   - Les alertes continuent d'ouvrir leur feuille officielle complète (`AlertDetailSheet`).
8. **Polissage, contraste et honnêteté réseau**
   - Voiles de cartes (`GlassWhiteSurface`) et ombres renforcés pour rester lisibles sur pleine lune claire, neige éblouissante et sable jaune.
   - Toute source réseau injoignable (**ReliefWeb**, **GDACS**, **MeteoAlarm**, **NWS**, **USGS**, **Open-Meteo Air Quality**) est signalée explicitement dans l'app et jamais confondue avec « aucune alerte » ou « pas de données ».
   - Ordre de priorité strict des **82 variantes automatiques** et moteur de vent unifié intégralement conservés.

## Comment tester chaque lot

### Tests unitaires
```bash
./gradlew :app:testDebugUnitTest
```
Couvre notamment `MoonCalculatorTest` (phases et pourcentages éclairés à des dates connues), `LandscapeAnimatorTest` (accumulation/fonte progressive), `NightHoldResolverTest` (semaine/week-end, fondu, contournement alertes graves), `AlertsTest`, `SunCalculatorTest`, `WmoWeatherTest`, `WeatherSceneTest` et `OpenMeteoParsingTest`.

### Vérification manuelle
1. **Lune** : ouvrir la tuile **Soleil** → vérifier phase, %, âge et dates ; tester chaque phase dans **Réglages → Variantes météo (Démo)**.
2. **Bordures** : activer une variante **Vent fort** ou **Tempête** en démo (app et fond d'écran) et observer les quatre bordures pendant 1 min.
3. **Paysage** : tester neige, pluie, orage, brouillard, givre, sécheresse, canicule, feu de forêt et inondation en démo.
4. **Nuit jusqu'au lever** : **Réglages → Personnaliser le fond d'écran**, activer le maintien nocturne et ajuster l'heure semaine/week-end (vérifier qu'une alerte Rouge/Violette reste toujours visible).
5. **Mode scène pure** : dans les mêmes réglages, basculer entre normal / alertes graves seules / tout masquer.
6. **Widget** : poser les widgets **Compact**, **Moyen** et **Grand** depuis le lanceur Android, choisir une ville et vérifier que le tap ouvre la bonne ville.
7. **Tuiles cliquables** : toucher la température géante, les prévisions 48 h / 10 j et chacune des 7 tuiles (Vent, Humidité, UV, Soleil, Pression, Précipitations, Qualité de l'air).
8. **Robustesse** : couper le réseau ou vérifier le bandeau jaune lorsqu'une source (ex. ReliefWeb ou Qualité de l'air) est injoignable.

## Sources des données

- **Open-Meteo Forecast & Geocoding** (sans clé API) : `https://api.open-meteo.com/v1/forecast`, `https://geocoding-api.open-meteo.com/v1/search`
- **Open-Meteo Air Quality** (sans clé API) : `https://air-quality-api.open-meteo.com/v1/air-quality`
- **MeteoAlarm (EUMETNET)** (sans clé API) : `https://feeds.meteoalarm.org/api/v1/warnings/feeds-{country}`
- **National Weather Service** (sans clé API) : `https://api.weather.gov/alerts/active?point={lat},{lon}`
- **GDACS** (sans clé API) : `https://www.gdacs.org/gdacsapi/api/events/geteventlist/SEARCH`
- **ReliefWeb (OCHA)** *(nécessite un `appname` pré-approuvé depuis nov. 2025 ; signalé honnêtement comme injoignable sinon)* : `https://api.reliefweb.int/v2/disasters`
- **USGS Earthquakes** (sans clé API) : `https://earthquake.usgs.gov/fdsnws/event/1/query`

## Versioning (SemVer — auto-évaluation)

- **`0.10.0`** (`MINOR`, `versionCode = 11`) *(actuelle)* : ajout rétrocompatible des 8 lots (phases de lune réelles, bords de nuages/particules, interactions paysage, nuit jusqu'au lever, fond sans interface, widgets 3 tailles, tuiles/cartes cliquables avec graphiques, polissage contraste & transparence des sources injoignables).
- **`0.9.1` → `0.7.0`** : versions précédentes (moteur vent unifié, 82 variantes automatiques, rendu opaque, alertes multi-sources, Live Wallpaper, socle météo).

Règle d'auto-évaluation appliquée : `PATCH` pour correctifs/ajustements, `MINOR` pour fonctionnalités rétrocompatibles (cas de cette livraison), `MAJOR` pour `1.0.0` ou changement cassant de format.

## Limites connues

- **ReliefWeb** exige un `appname` pré-approuvé par OCHA depuis novembre 2025 ; en son absence, la source est affichée explicitement comme injoignable sans masquer les autres sources.
- Les courbes horaires de vent, humidité, pression et UV apparaissent après une actualisation réseau sur la ville (compatibilité préservée avec les anciens caches locaux).

## Licence

Distribué sous licence [MIT](LICENSE) — `Copyright (c) 2026 kanooob`.
