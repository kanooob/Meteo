# Météo

**Version actuelle : `0.3.0`** (versioning [SemVer](https://semver.org/lang/fr/) synchronisé entre `app/build.gradle.kts`, `strings.xml`, les réglages de l'application et ce README).

Application Android météo moderne, conçue à neuf en **Kotlin + Jetpack Compose** (`minSdk 26`, `targetSdk 37`), visuellement inspirée de l'expérience Samsung Météo sans reprendre aucune image, icône ou fond propriétaire.

## Fonctionnalités

- **Fond dynamique animé en Compose Canvas & Live Wallpaper système (`WallpaperService`)** :
  - Dégradés célestes et animations calculés selon la **condition météo WMO** et le **moment de la journée réel de la ville** (`nuit`, `aube`, `jour`, `crépuscule`) dans son propre fuseau horaire (`timezone=auto`).
  - Moteur graphique unique partagé entre l'application et le fond d'écran animé système, rafraîchissement optimisé par **WorkManager** (45 min, réutilisation du cache local < 30 min).
  - **Indicateur discret d'alerte active** sur le fond d'écran (pastille couleur du niveau + phénomène en petit), activé par défaut et désactivable dans les réglages du fond.
- **Vigilances météo, alertes et catastrophes naturelles officielles (sans clé API)** :
  - Sources publiques combinées selon la zone de la ville :
    - **MeteoAlarm (EUMETNET)** pour l'Europe (vent, pluie-inondation, orages, neige-verglas, canicule, grand froid, avalanches, vagues-submersion, feux de forêt).
    - **National Weather Service (`api.weather.gov`)** pour les États-Unis (tornades, orages violents, crues éclair, ouragans, blizzards, chaleur extrême, etc.).
    - **GDACS (`gdacs.org`, ONU / Commission européenne)** pour le monde entier (séismes, cyclones tropicaux, inondations, volcans, sécheresses, feux de forêt), filtré par niveau (`vert`, `orange`, `rouge`) et par distance raisonnable.
    - **USGS Earthquakes** pour les séismes récents significatifs (magnitude ≥ 4,0 dans un rayon de 350 km sur les dernières 72 h, avec magnitude et distance).
  - Modèle unifié (21 types de phénomènes, gravité normalisée `jaune`, `orange`, `rouge`, `violet`), déduplication inter-sources (conserve l'alerte la plus détaillée en citant toutes les sources) et tri par gravité décroissante puis début.
  - Bandeaux bien visibles en haut de l'écran principal avec feuille de détail complète (texte officiel non déformé, zone, distance, source(s), heure réelle de récupération, lien officiel).
  - **Honnêteté totale** : si aucune alerte n'est active, rien n'est affiché. Si une source est injoignable, l'app n'invente jamais d'alerte et ne prétend pas « aucune alerte » comme un fait — elle conserve la dernière récupération datée.
- **Lever et coucher du soleil corrigés (multi-fuseaux)** :
  - Calculs strictement basés sur le fuseau horaire IANA de la ville (`timezone=auto` d'Open-Meteo, avec repli sur `utc_offset_seconds`).
  - Conversion fiable des chaînes ISO locales ou avec décalage (`Z`, `+HH:mm`, `-HH:mm`).
  - Arc solaire fidèle (état avant le lever, course de jour, état après le coucher avec **prochain lever du lendemain** et indication du fuseau local si différent du téléphone).
  - Cohérence complète entre la carte Soleil et le moment de la journée du fond animé.
- **Interface épurée** : en-tête plein écran, prévisions 48 h et 10 jours, tuiles Vent, Humidité, Indice UV, Soleil, Pression, Précipitations, recherche mondiale, favoris, réglages °C/°F et km/h ou m/s.
- **Confidentialité** : aucune télémétrie, aucun compte, aucune clé API.

## Résumé des changements (v0.3.0)

- Ajout de la couche d'alertes officielles (`WeatherAlert`, `AlertsParsers`, `AlertsClient`, cache DataStore `CityAlertsCache`) combinant MeteoAlarm, NWS, GDACS et USGS.
- Ajout des bandeaux d'alerte en haut de l'écran principal (`AlertBannerStack`) et de la fiche détaillée (`AlertDetailSheet`).
- Ajout de la pastille d'alerte discrète sur le fond d'écran animé (`NativeSceneRenderer`, `MeteoWallpaperService`), du réglage dédié dans `WallpaperSettingsActivity` (activé par défaut) et de la mise à jour alignée sur le `WallpaperWeatherWorker` existant.
- Correction complète de la logique lever/coucher du soleil (`SunCalculator`) : fuseau de la ville, `utc_offset_seconds`, conversion ISO, états nuit/avant-lever/après-coucher et prochain lever.
- Mise à jour de la licence (`Copyright (c) 2026 kanooob`) et ajout des tests unitaires `AlertsTest` et `SunCalculatorTest`.

## Comment tester

### Tests unitaires

```bash
./gradlew :app:testDebugUnitTest
```

Les tests couvrent :
- `AlertsTest` : parsing de réponses d'exemple MeteoAlarm, NWS, GDACS et USGS ; filtrage par polygone/distance/expiration ; déduplication inter-sources ; tri par gravité puis début.
- `SunCalculatorTest` : conversions multi-fuseaux (Pau, Tokyo, New York) au même instant UTC, états avant-lever / jour / après-coucher, prochain lever du lendemain, repli `utc_offset_seconds`.
- `WmoWeatherTest`, `WeatherSceneTest`, `OpenMeteoParsingTest` : traduction WMO, sélection des scènes et parsing Open-Meteo.

### Vérification manuelle dans l'app

1. Vérifier **Pau** puis ajouter une ville sur un autre fuseau (ex. **Tokyo** ou **New York**) et comparer l'heure locale affichée, l'arc Soleil et l'ambiance du fond (jour vs nuit/aube/crépuscule).
2. Vérifier en haut de l'écran principal l'apparition des bandeaux lorsqu'une alerte est active pour la zone (et leur absence sinon), puis toucher un bandeau pour ouvrir le texte officiel et la source.
3. Ouvrir **Réglages → Personnaliser le fond d'écran** pour vérifier le réglage **Indicateur d'alerte météo** (activé par défaut).

## Sources des données

- **Open-Meteo** (sans clé API) : `https://api.open-meteo.com/v1/forecast` et `https://geocoding-api.open-meteo.com/v1/search`
- **MeteoAlarm (EUMETNET)** (sans clé API) : `https://feeds.meteoalarm.org/api/v1/warnings/feeds-{country}`
- **National Weather Service** (sans clé API, en-tête `User-Agent` requis) : `https://api.weather.gov/alerts/active?point={lat},{lon}`
- **GDACS** (sans clé API) : `https://www.gdacs.org/gdacsapi/api/events/geteventlist/SEARCH`
- **USGS Earthquakes** (sans clé API) : `https://earthquake.usgs.gov/fdsnws/event/1/query`

## Versioning (SemVer)

- **`0.3.0`** *(actuelle — bump `MINOR`)* : ajout rétrocompatible des vigilances météo / alertes / catastrophes officielles multi-sources (app + fond d'écran animé), correction du lever/coucher du soleil multi-fuseaux et nouveaux tests unitaires.
- **`0.2.0`** : ajout du fond d'écran animé système (`WallpaperService`), moteur graphique unifié, WorkManager (45 min) et écran de réglages du fond.
- **`0.1.0`** : première version fonctionnelle complète (Open-Meteo, cache local, GPS frais, fond dynamique animé, interface complète et tests unitaires).

Règle d'auto-évaluation appliquée :
- `PATCH` (`0.3.x`) : corrections de bugs, ajustements visuels ou traductions.
- `MINOR` (`0.x.0`) : nouvelles fonctionnalités rétrocompatibles.
- `MAJOR` (`x.0.0`) : première version publique stable (`1.0.0`) ou refonte majeure du format de cache.

## Limites connues

- **MeteoAlarm** : certains flux nationaux ne publient pas toujours de polygones géométriques précis ; dans ce cas le filtrage repose prudemment sur la correspondance textuelle ville/région (`areaDesc`), ce qui peut masquer une alerte si le nom administratif diffère. En outre, certains pays hors Europe ne sont pas couverts par MeteoAlarm.
- **NWS (`api.weather.gov`)** : couvre uniquement les États-Unis et territoires américains.
- **GDACS** : les distances maximales utilisées (150 km à 600 km selon le phénomène) sont heuristiques ; le niveau `Vert` GDACS est normalisé en gravité `Jaune` dans l'app avec la mention explicite `GDACS Vert`.
- **USGS** : ne remonte que les séismes récents (M ≥ 4,0, rayon ≤ 350 km, 72 h) et pas les très petites secousses locales.
- **Disponibilité réseau** : les flux publics peuvent connaître des pannes ou évoluer ; en cas d'indisponibilité, l'app n'invente aucune alerte et garde simplement la dernière récupération datée.
- Pas de notifications push d'alertes en arrière-plan (le rafraîchissement du fond d'écran reste borné à 45 min via WorkManager).
- Pas encore de widget d'écran d'accueil Android.

## Licence

Distribué sous licence [MIT](LICENSE) — `Copyright (c) 2026 kanooob`.
