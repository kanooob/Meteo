# Météo

**Version actuelle : `0.7.0`** (versioning [SemVer](https://semver.org/lang/fr/) synchronisé entre `app/build.gradle.kts`, `strings.xml`, les réglages de l'application et ce README).

Application Android météo moderne, conçue à neuf en **Kotlin + Jetpack Compose** (`minSdk 26`, `targetSdk 37`), visuellement inspirée de l'expérience Samsung Météo sans reprendre aucune image, icône ou fond propriétaire.

## Fonctionnalités

- **Fond dynamique animé en Compose Canvas & Live Wallpaper système (`WallpaperService`)** :
  - Dégradés célestes et animations calculés selon la **condition météo WMO** et le **moment de la journée réel de la ville** (`nuit`, `aube`, `jour`, `crépuscule`) dans son propre fuseau horaire (`timezone=auto`).
  - **Scène combinée catastrophe + météo** (partagée entre l'application et le fond d'écran animé) : la météo courante reste visible dans le ciel pendant que l'alerte active s'affiche au sol ou à l'horizon (eau montante ondulante avec reflets pour inondation/crue/submersion, vague massive pour tsunami, entonnoir rotatif pour tornade, fissures et brève secousse occasionnelle pour séisme, lueur orange et fumée pour feu de forêt, spirale nuageuse et pluie oblique pour cyclone, panache volcanique, neige/verglas au sol, voile de chaleur pour canicule, sol craquelé pour sécheresse, poudreuse pour avalanche, rafales de vent, brume/pollution).
  - Intensité proportionnelle au niveau d'alerte (`Jaune`, `Orange`, `Rouge`, `Violet`), transitions en fondu indépendantes de 1,5 s à l'apparition, au changement de niveau ou à la disparition de l'alerte.
  - Réglage dédié **Effets catastrophe dans la scène** dans l'app et dans les paramètres du fond d'écran (activé par défaut ; le bandeau/la pastille d'alerte reste affiché même si l'effet visuel est désactivé).
  - Moteur graphique unique partagé entre l'application et le fond d'écran animé système, rafraîchissement optimisé par **WorkManager** (30 min, réutilisation du cache local < 20 min, et vérification au déverrouillage).
- **Vigilances météo, alertes et catastrophes naturelles officielles (sans clé API)** :
  - Sources publiques combinées selon la zone de la ville :
    - **MeteoAlarm (EUMETNET)** pour l'Europe (vent, pluie-inondation, orages, neige-verglas, canicule, grand froid, avalanches, vagues-submersion, feux de forêt).
    - **National Weather Service (`api.weather.gov`)** pour les États-Unis (tornades, orages violents, crues éclair, ouragans, blizzards, chaleur extrême, etc.).
    - **GDACS (`gdacs.org`, ONU / Commission européenne)** pour le monde entier (séismes, cyclones tropicaux, inondations, volcans, sécheresses, feux de forêt), filtré par niveau (`vert`, `orange`, `rouge`) et par distance raisonnable.
    - **ReliefWeb (`api.reliefweb.int`, OCHA)** : intégration et parseur prêts pour les catastrophes humanitaires actives par pays (inondations locales incluses), avec filtrage par pays, type de catastrophe, statut actif (`ongoing`/`alert`) et date récente affichée *(voir limite importante ci-dessous concernant le paramètre `appname`)*.
    - **USGS Earthquakes** pour les séismes récents significatifs (magnitude ≥ 4,0 dans un rayon de 350 km sur les dernières 72 h, avec magnitude et distance).
  - Modèle unifié (21 types de phénomènes, gravité normalisée `jaune`, `orange`, `rouge`, `violet`), déduplication inter-sources (conserve l'alerte la plus détaillée en citant toutes les sources) et tri par gravité décroissante puis début.
  - Bandeaux bien visibles en haut de l'écran principal avec feuille de détail complète (texte officiel non déformé, zone, distance, source(s), heure réelle de récupération, lien officiel).
  - **Honnêteté totale** : si aucune alerte n'est active, rien n'est affiché. Si une source est injoignable, l'app n'invente jamais d'alerte et ne prétend pas « aucune alerte » comme un fait — elle conserve la dernière récupération datée.
- **Lever et coucher du soleil corrigés (multi-fuseaux)** :
  - Calculs strictement basés sur le fuseau horaire IANA de la ville (`timezone=auto` d'Open-Meteo, avec repli sur `utc_offset_seconds`).
  - Conversion fiable des chaînes ISO locales ou avec décalage (`Z`, `+HH:mm`, `-HH:mm`).
  - Réalignement sûr des heures solaires si le cache hors ligne date de la veille (évite une fausse nuit en plein midi).
  - Arc solaire fidèle (état avant le lever, course de jour, état après le coucher avec **prochain lever du lendemain** et indication du fuseau local si différent du téléphone), synchronisé avec le fond animé et l'icône météo principale.
- **Interface épurée** : en-tête plein écran, prévisions 48 h et 10 jours, tuiles Vent, Humidité, Indice UV, Soleil, Pression, Précipitations, recherche mondiale, favoris, réglages °C/°F et km/h ou m/s.
- **Confidentialité** : aucune télémétrie, aucun compte, aucune clé API.

## Résumé des changements (v0.7.0)

- **Correction des bugs graphiques du moteur partagé (app + fond d'écran)** :
  - Chaque frame efface et repeint 100 % de la surface en opaque avant tout élément ; réinitialisation stricte des `Paint` partagés (alpha, shader, style, strokeWidth, shadowLayer, textAlign, typeface, xfermode) pour éviter toute fuite d'opacité entre frames.
  - Fondus enchaînés (scènes et catastrophes) composés en opaque : ancienne scène dessinée à 100 %, nouvelle superposée via calque hors écran (`saveLayerAlpha`), supprimant les traces persistantes du double/triple buffering `lockHardwareCanvas()`.
  - Overscan automatique pendant la secousse sismique pour empêcher les bords de révéler l'ancien buffer.
  - Adoucissement des dégradés et masques (`GREY`, haboob, verglas, surface d'eau, flash orageux lointain, croissant de lune via `DST_OUT`) afin d'éliminer les bords rectangulaires nets.
  - Recyclage propre des particules avec garde-fous `.isFinite()`.
- **Mise à jour automatique renforcée** :
  - **Fond d'écran** : `WorkManager` passé à **30 minutes** (politique `UPDATE`), seuil de fraîcheur à **20 minutes**, tâche immédiate dédupliquée (`KEEP`), vérification au déverrouillage et boucle légère 60 s uniquement quand visible pour expirer les alertes et suivre lever/coucher en fondu.
  - **Application** : rafraîchissement automatique silencieux météo + alertes au retour au premier plan (`ON_RESUME`) et au changement de page si les données ont plus de 20 min, appels parallèles attendus ensemble avec déduplication par ville, mise à jour immédiate de l'horloge solaire/alertes à la reprise, et rafraîchissement du fond déclenché au changement de ville par défaut.
- **Note versioning** : le dépôt était déjà en `0.6.0` dans `app/build.gradle.kts` et `strings.xml` ; ce lot passe en **`0.7.0`** (`MINOR` SemVer : correctifs graphiques + amélioration rétrocompatible de l'actualisation automatique).

## Comment tester

### Tests unitaires

```bash
./gradlew :app:testDebugUnitTest
```

Les tests couvrent :
- `AlertsTest` : parsing MeteoAlarm, NWS, GDACS, ReliefWeb et USGS ; filtrage par polygone/pays/distance/statut/date/expiration ; déduplication inter-sources (dont USGS+GDACS et ReliefWeb+GDACS) ; tri par gravité puis début ; sélection et intensité de `DisasterOverlay`.
- `SunCalculatorTest` : conversions multi-fuseaux (Pau, Tokyo, New York, Honolulu, Sydney), états avant-lever / aube / jour / crépuscule / nuit, prochain lever du lendemain, repli `utc_offset_seconds` et réalignement d'un cache de la veille.
- `WmoWeatherTest`, `WeatherSceneTest`, `OpenMeteoParsingTest` : traduction WMO, sélection des scènes et parsing Open-Meteo.

### Vérification manuelle dans l'app

1. Vérifier **Pau** puis ajouter une ville sur un autre fuseau (ex. **Tokyo**, **New York** ou **Honolulu**) et comparer l'heure locale affichée, l'arc Soleil, l'icône jour/nuit de l'en-tête et l'ambiance du fond.
2. Lorsqu'une alerte est active pour la zone, vérifier le bandeau en haut de l'écran principal, son détail officiel au tap, ainsi que l'effet combiné météo + catastrophe en arrière-plan.
3. Ouvrir **Réglages** puis **Réglages → Personnaliser le fond d'écran** pour tester les interrupteurs **Indicateur d'alerte météo** et **Effets catastrophe dans la scène** (activés par défaut ; le bandeau/la pastille reste visible si les effets sont désactivés).

## Sources des données

- **Open-Meteo** (sans clé API) : `https://api.open-meteo.com/v1/forecast` et `https://geocoding-api.open-meteo.com/v1/search`
- **MeteoAlarm (EUMETNET)** (sans clé API) : `https://feeds.meteoalarm.org/api/v1/warnings/feeds-{country}`
- **National Weather Service** (sans clé API, en-tête `User-Agent` requis) : `https://api.weather.gov/alerts/active?point={lat},{lon}`
- **GDACS** (sans clé API) : `https://www.gdacs.org/gdacsapi/api/events/geteventlist/SEARCH`
- **ReliefWeb (OCHA)** *(paramètre `appname` pré-approuvé requis depuis nov. 2025)* : `https://api.reliefweb.int/v2/disasters`
- **USGS Earthquakes** (sans clé API) : `https://earthquake.usgs.gov/fdsnws/event/1/query`

## Versioning (SemVer)

- **`0.7.0`** *(actuelle — bump `MINOR`)* : correction complète du rendu opaque (suppression des traces/traits/rectangles, overscan séisme, reset des `Paint`), fondus hors écran et mise à jour automatique météo + alertes (30 min WorkManager, déverrouillage, reprise d'app, déduplication).
- **`0.6.0`** : variantes météo détaillées et mode démo des variantes/phénomènes dans l'app et le fond d'écran.
- **`0.5.0`** : matching MeteoAlarm par `admin2`/`admin3` (accents, tirets, migration douce) et mode démo local des 12 catastrophes dans l'app et le fond d'écran animé.
- **`0.4.0`** : scène combinée catastrophe + météo (app et Live Wallpaper) avec fondus indépendants et réglages dédiés, intégration ReliefWeb (OCHA), renforcement des cas limites solaires et nouveaux tests unitaires.
- **`0.3.0`** : ajout rétrocompatible des vigilances météo / alertes / catastrophes officielles multi-sources (MeteoAlarm, NWS, GDACS, USGS), correction du lever/coucher du soleil multi-fuseaux et tests unitaires.
- **`0.2.0`** : ajout du fond d'écran animé système (`WallpaperService`), moteur graphique unifié, WorkManager (45 min) et écran de réglages du fond.
- **`0.1.0`** : première version fonctionnelle complète (Open-Meteo, cache local, GPS frais, fond dynamique animé, interface complète et tests unitaires).

Règle d'auto-évaluation appliquée :
- `PATCH` (`0.7.x`) : corrections de bugs, ajustements visuels ou traductions.
- `MINOR` (`0.x.0`) : nouvelles fonctionnalités rétrocompatibles.
- `MAJOR` (`x.0.0`) : première version publique stable (`1.0.0`) ou refonte majeure du format de cache.

## Limites connues

- **ReliefWeb (`api.reliefweb.int/v2/disasters`)** : depuis le 1er novembre 2025, ReliefWeb bloque les requêtes qui n'utilisent pas un identifiant `appname` spécifiquement pré-approuvé par OCHA (sans être une clé API payante, l'accès anonyme générique est refusé en HTTP 400/403). Sans `appname` approuvé, l'app marque honnêtement la source comme injoignable, n'invente aucune alerte et fonctionne normalement avec MeteoAlarm, NWS, GDACS et USGS.
- **MeteoAlarm** : certains flux nationaux ne publient pas toujours de polygones géométriques précis ; dans ce cas le filtrage repose prudemment sur la correspondance textuelle ville/région (`areaDesc`), ce qui peut masquer une alerte si le nom administratif diffère. En outre, certains pays hors Europe ne sont pas couverts par MeteoAlarm.
- **NWS (`api.weather.gov`)** : couvre uniquement les États-Unis et territoires américains.
- **GDACS** : les distances maximales utilisées (150 km à 600 km selon le phénomène) sont heuristiques ; le niveau `Vert` GDACS est normalisé en gravité `Jaune` dans l'app avec la mention explicite `GDACS Vert`.
- **USGS** : ne remonte que les séismes récents (M ≥ 4,0, rayon ≤ 350 km, 72 h) et pas les très petites secousses locales.
- **Disponibilité réseau** : les flux publics peuvent connaître des pannes ou évoluer ; en cas d'indisponibilité, l'app n'invente aucune alerte et garde simplement la dernière récupération datée.
- Pas de notifications push d'alertes en arrière-plan (le rafraîchissement du fond d'écran reste borné à 45 min via WorkManager).
- Pas encore de widget d'écran d'accueil Android.

## Licence

Distribué sous licence [MIT](LICENSE) — `Copyright (c) 2026 kanooob`.
