# Météo

**Version actuelle : `0.12.0`** (versioning [SemVer](https://semver.org/lang/fr/) synchronisé entre `app/build.gradle.kts`, `strings.xml`, les réglages de l'application et ce README).

Application Android météo moderne, conçue à neuf en **Kotlin + Jetpack Compose** (`minSdk 26`, `targetSdk 37`), visuellement inspirée de l'expérience Samsung Météo sans reprendre aucune image, icône ou fond propriétaire.

## Fonctionnalités

- **Moteur graphique partagé haut de gamme (`NativeSceneRenderer` + `AtmosphericSceneDrawer` + `ParticleEngine`)** :
  - Utilisé à l'identique dans l'application et dans le fond d'écran animé système (`MeteoWallpaperService`).
  - **Ciels à 5 arrêts** riches et travaillés selon la condition et l'heure solaire locale (`nuit`, `aube`, `jour`, `crépuscule`).
  - **Nuages volumétriques multicouches** en parallaxe lente à bords flous, éclairés sur le dessus et ombrés dessous selon la position du soleil ou de la lune.
  - **Soleil, lune & ciel nocturne** : disque solaire net avec halo et rayons crépusculaires à l'aube/crépuscule, croissant lunaire avec lumière cendrée et cratères discrets, étoiles à températures de couleur variées + scintillement et voie lactée discrète par nuit très claire.
  - **Horizon et sol adaptatifs** : collines lointaines, silhouette de ville très douce, voile d'humidité/visibilité, reflets du soleil/lune sur le sol mouillé, brume d'éclaboussures et ondelettes sous la pluie, neige, sol craquelé en sécheresse, verglas.
  - **Particules douces et bornées** : pluie fine régulière, neige en bokeh tourbillonnant, grêle rebondissante, feuilles/poussière par vent fort, crossfades longs (2,2 s), vignettage léger et micro-grain anti-banding OLED.
  - **Performance & batterie** : frames 100 % opaques, particules bornées, pause automatique en arrière-plan, respect du mode économie d'énergie Android et rafraîchissement via **WorkManager** (30 min, réutilisation du cache < 20 min).
  - **Lisibilité interface** : cartes translucides sombre-givré à bordure fine, ombres de texte renforcées et voile adaptatif sur ciels très lumineux.
- **82 variantes météo 100 % automatiques (jamais inventées)** :
  - Toutes les variantes (dont tropical, tornade, sable/poussière, brouillard côtier, vent de terre, vent faible et confort thermique) sont désormais atteignables automatiquement à partir de vraies données et alertes officielles.
- **Vigilances météo, alertes et catastrophes naturelles officielles (sans clé API)** :
  - **MeteoAlarm (EUMETNET)**, **National Weather Service (`api.weather.gov`)**, **GDACS (`gdacs.org`, ONU / CE)**, **ReliefWeb (OCHA)** et **USGS Earthquakes**.
  - Extraction automatique du vent soutenu officiel (`km/h`, `mph`, `knots`, `severitydata` GDACS) sans jamais inventer de valeur.
- **Qualité de l'air Open-Meteo (sans clé API)** :
  - Récupération parallèle de `dust`, `pm10` et `pm2_5` (`https://air-quality-api.open-meteo.com/v1/air-quality`) pour détecter brumes de sable, nuages de poussière, tempêtes de sable et haboobs.
- **Lever et coucher du soleil multi-fuseaux (`SunCalculator`)**, **prévisions 48 h et 10 jours**, **tuiles détaillées**, **recherche mondiale**, **favoris**, **mode Démo complet** (catastrophes + 82 variantes + phénomènes secondaires).
- **Confidentialité** : aucune télémétrie, aucun compte, aucune clé API.

## Ordre de priorité des 82 variantes automatiques

Lorsqu'une ville cumule plusieurs signaux, `WeatherVariantSelector` applique cet ordre strict :

1. **Alertes / catastrophes officielles actives (hors démo)** :
   - **Tornades** (NWS / MeteoAlarm) : `MULTIPLE_TORNADOES`, `WATERSPOUT`, `FUNNEL_CLOUD`, `VIOLENT_TORNADO`, `WEAK_TORNADO` selon le libellé et le niveau de gravité.
   - **Cyclones tropicaux** (GDACS / NWS) : `TROPICAL_DEPRESSION`, `TROPICAL_STORM`, `CYCLONE`, `TYPHOON`, `HURRICANE_1..5` selon l'échelle de Saffir-Simpson (vent soutenu de l'alerte ou d'Open-Meteo) et le bassin (mots-clés ou coordonnées).
2. **Phénomènes météorologiques en cours** :
   - Orages & grêle (WMO 95/96/99) → Tempêtes de sable/poussière sévères (`HABOOB`, `SANDSTORM`, `DUST_CLOUD`) → Bruine/pluie verglaçantes → Neige & blizzard → Bruine → Pluie & averses → Brouillard (`COASTAL_FOG` inclus sur zone côtière) → Brume de sable (`SAND_HAZE`) → Verglas noir résiduel / Gelée blanche.
3. **Vent fort / tempête sans précipitations** : `TEMPEST`, `VIOLENT_WIND`, `GALE`, `GUSTY`, `STRONG_WIND`.
4. **Extrêmes thermiques, sécheresse & humidité lourde** : `TORRID`, `HEAT_WAVE`, `SWELTERING_HEAT`, `DROUGHT`, `ARID`, `HEAT`, `COLD_WAVE`, `HARD_FROST`, `FREEZING_COLD`, `FROST`, `SATURATED`, `STIFLING`, `MUGGY`.
5. **Vent modéré, de terre, d'ouest ou faible (ciel calme 0..2)** : `WEST_WIND`, `LAND_WIND`, `MODERATE_WIND`, `LIGHT_WIND`.
6. **Nuances de ciel (0..3) & confort thermique (repli)** : `OVERCAST`, `GREY`, `VEILED`, `SUNNY_SLIGHT`, `SUNNY_BREAKS`, `PARTLY_CLOUDY`, `SUNNY_BRIGHT`, `WARM`, `MILD`, `COOL`, `CHILLY`.

### Seuils Open-Meteo Air Quality (sable / poussière, µg/m³)

- **`HABOOB`** : `dust >= 1500` (ou `pm10 >= 1500`) **et** (`vent >= 50 km/h` ou `rafales >= 72 km/h`)
- **`SANDSTORM`** : `dust >= 500` (ou `pm10 >= 600`) **et** (`vent >= 35 km/h` ou `rafales >= 52 km/h`)
- **`DUST_CLOUD`** : `dust >= 250` (ou `pm10 >= 300`) **et** `vent >= 22 km/h`
- **`SAND_HAZE`** : `dust >= 100` (ou `pm10 >= 150`)

## Résumé des changements (v0.12.0)

### 1. Collines et paysage
- **Paysage continu unique & cartes translucides** : horizon remonté vers le tiers inférieur (`AtmosphericSceneDrawer`), suppression des bandes ondulées dans les cartes 48 h/10 jours et les tuiles, contraste renforcé.
- **Crêtes & artefacts propres** : suppression des coutures/liserés blancs horizontaux et des carrés/triangles blancs sur les tuiles UV/Soleil et la barre de température 10 jours.
- **Arbres, neige & relief adaptatif** : arbres solidement ancrés sur les crêtes, penchés sous vent fort et enneigés ; blanchiment progressif (crêtes → versants → creux) sans rectangle blanc plat en bas ; relief adapté (montagnes enneigées, collines ou horizon marin côtier).

### 2. Scènes démo et catastrophes
- **Avalanche, tornade, inondation** : coulée poudreuse épousant la colline existante, entonnoir ancré au relief et eau montante visible en démo.
- **Grêle dédiée** : rebonds au sol avec voile blanc granuleux (sans traînées « météores »), phénomène d'alerte dédié `Grêle` (14 types en démo) et classification MeteoAlarm/NWS corrigée.
- **Brouillard, vent & précipitations** : nappes de brouillard étagées entre les plans de collines ; rafales/stries visibles et arbres penchés ; curseur démo `0,05..20 mm/h` non linéaire fluide et réellement proportionnel (densité, longueur, épaisseur, éclaboussures, flaques et collines assombries).
- **Lune & variantes démo** : interrupteur **Forcer la nuit en démo** pour observer pleine et nouvelle lune en plein jour ; changement d'onglet de catégorie libre sans revenir au réel ; le retour à la météo réelle conserve phase lunaire, précipitations et nuit forcée ; icône de l'en-tête alignée avec la variante active (plus de pluie à côté de « Très ensoleillé »).

### 3. Incohérences de données et d'interface
- **Prévisions 48 h & précipitations** : courbe continue de température tracée sous les heures, icônes alignées sur les probabilités, affichage `< 0,1 mm` et des 24 heures complètes dans le détail précipitations.
- **Pression & vent** : tendance de pression calculée sur 24 h (cohérente avec la courbe) ; flèche de vent pointant vers où souffle le vent (`+180°`) avec mention explicite « D'où → vers ».
- **Alertes & en-tête** : traduction/masquage des codes bruts (`2; yellow; Moderate`), accords français singulier/pluriel corrigés, alertes défilables avec la page pour garder le nom de ville visible sans masquer les tuiles.
- **Fuseaux horaires, recherche & favoris** : heures « Mis à jour à » alignées sur le fuseau de la ville ; recherche triée avec priorité France / proximité (`Brest`, Bretagne avant Biélorussie) ; confirmation avant d'ajouter une ville recherchée aux favoris.
- **Réglages** : 3 interrupteurs distincts pour la nuit forcée (**Ne pas déranger**, **Mode silencieux**, **Mode Sommeil**), voile opaque anti-texte dédoublé à l'ouverture des feuilles modales, libellés complets **Gibbeuse croissante / décroissante**.

### Comment tester en démo (v0.12.0)
- **Paysage & neige** : sélectionner une ville de montagne (**Pau**), côtière (**Brest**) ou plaine (**Paris**) ; activer **Réglages → Variantes météo (Démo) → Neige** et **Quantité de précipitations** (glisser de `0,05` à `20 mm/h`).
- **Catastrophes & grêle** : **Réglages → Développeur / Démo**, activer **Avalanche**, **Tornade**, **Inondation** ou **Grêle** (niveaux Jaune / Orange / Rouge).
- **Lune & nuit forcée** : **Réglages → Phase de la lune (Démo)**, activer **Forcer la nuit en démo** et tester **Pleine lune** / **Nouvelle lune** puis **Gibbeuse croissante / décroissante**.
- **Variantes & icône d'en-tête** : choisir **Très ensoleillé** dans les variantes (vérifier l'icône soleil), puis changer d'onglet de catégorie librement.
- **Nuit forcée (déclencheurs)** : **Réglages → Fond d'écran animé → Déclencheurs de nuit forcée** pour cocher indépendamment Ne pas déranger, Mode silencieux et Mode Sommeil, et tester l'aperçu transition 10 min.

## Résumé des changements (v0.9.1)

- **Recyclage hors écran exact des nuages et du brouillard** : la demi-largeur visuelle réelle (étirement, cisaillement, halo externe, volutes et marge de flou) est partagée entre `ParticleEngine` et `AtmosphericSceneDrawer` / `NativeSceneRenderer` ; plus aucun nuage ou banc de brouillard ne se coupe ni ne téléporte aux bordures, en vent d'ouest comme d'est.
- **Bords fondus sans contours d'ellipses** : texture `softPuff` portée à 256×256 avec courbe cosinus adoucie à pente nulle et marge transparente sur les 4 bords, plus un halo externe subtil autour de chaque nuage ; remplacement des ovales pleins de brume basse (`DisasterSceneRenderer`) par des bouffées douces synchronisées au vent.
- **Déformation cohérente par le vent fort** : étirement, aplatissement et cisaillement modérés, volutes amont/aval amples et arrondies (sans pointes ni barres fines) avec fondu progressif.
- **Continuité des autres effets de bordure** : périodes élargies et fondus aux extrémités (`LinearGradient` + fondu sinusoïdal) pour traits de vent, rubans de vigilance, cirrus et ombres mobiles ; entrée/sortie douces pour fumées (incendie/volcan), braises, avalanche, reflets de glace, poussière, pluie et feuilles (oscillation verticale bornée sans saut).
- **Tests ajoutés** : vérification de la transparence des bordures du `softPuff`, du recyclage strictement hors écran sur 60 s de vent fort et tempête (ouest et est) pour nuages, brouillard, traits, cirrus, ombres, poussière, feuilles, pluie, neige, grêle et braises.

## Résumé des changements (v0.9.0)

- **Vitesse de vent unique et synchronisée** dans le moteur partagé (`ParticleEngine` + `SceneWindResolver`) appliquée une seule fois par frame à tous les éléments : nuages (3 plans), traits de vent, rubans de vigilance, cirrus, ombres mobiles, pluie inclinée, neige portée, grêle, brouillard, fumée (volcan / incendie), poussière, débris et braises.
- **Parallaxe crédible et proportionnelle au vent réel** : suppression de la vitesse fixe codée en dur (`0,58` largeur/s) dans `drawWindStreaks` et `drawWindRibbons` ; ratio serré entre nuages lointains (`0.62×`), moyens (`0.86×`), proches (`1.12×`) et traits (`1.22×–1.38×`). Différence immédiatement lisible entre **10**, **40** et **90 km/h**.
- **Rafales et direction communes** : poussées périodiques synchronisées pour nuages et traits quand les rafales dépassent le vent moyen ; vent d'ouest (`270°`) pousse tout vers l'est, vent d'est (`90°`) vers l'ouest (correction du sens inversé du brouillard, de la grêle, des rubans et du panache volcanique).
- **Vigilances vent & variantes venteuses en fondu** : planchers de vitesse dédiés pour les alertes vent/tempête (`Jaune` / `Orange` / `Rouge` / `Violet`) et les variantes vent fort, coup de vent, rafales, tempête, avec transition fluide à l'apparition/disparition et sans jamais ralentir un vent réel plus fort.
- **Déformation des nuages par le vent fort** : étirement horizontal, aplatissement, cisaillement directionnel et mèches effilochées arrière/avant au lieu d'ellipses rigides (`AtmosphericSceneDrawer`).
- **Tests unitaires** ajoutés dans `WindSyncTest` (ratio vitesse 10/40/90 km/h, parallaxe, rafales, direction, alertes/variantes en fondu, étirement des nuages).

## Résumé des changements (v0.8.0)

- Refonte visuelle complète partagée app + Live Wallpaper (`AtmosphericSceneDrawer`, `NativeSceneRenderer`, `WeatherVariantRenderer`, `ParticleEngine`) : ciels 5 arrêts, nuages volumétriques en parallaxe éclairés par le soleil/lune, voie lactée, étoiles colorées scintillantes, lune avec lumière cendrée et cratères, rayons crépusculaires, horizon stratifié avec silhouette urbaine douce, reflets sur sol mouillé, brume d'éclaboussures, débris de vent, crossfades 2,2 s, vignettage et micro-grain.
- Lisibilité renforcée (`Color.kt`, voile adaptatif sur ciels lumineux, ombre de texte du header) et synchronisation du libellé de `HeroHeader` avec la scène réellement affichée (incluant alertes et longitude).
- Intégration Open-Meteo Air Quality (`dust`, `pm10`, `pm2_5`) en parallèle dans `WeatherRepository` et `WallpaperWeatherWorker`, et extraction du vent soutenu (`sustainedWindKmh`) dans `AlertsParsers`.
- Branchement automatique des **82/82 variantes** dans `WeatherVariantSelector` avec `CoastalZoneHelper` et priorité documentée.
- Nouveaux tests unitaires dans `WeatherVariantTest` (chaque nouvelle variante + priorité + test d'atteignabilité 82/82) et `AlertsTest` (extraction de vent soutenu).

## Comment tester

### Tests unitaires

```bash
./gradlew :app:testDebugUnitTest
```

Couvre :
- `WeatherVariantTest` : sélection automatique des 82 variantes (incl. 9 tropicales, 5 tornades, 4 sable/poussière, brouillard côtier, vent de terre/faible, confort thermique), ordre de priorité et vérification d'atteignabilité **82/82**.
- `NativeSceneRendererTest` : rendu opaque (alpha = 255) et stabilité des frames sur toutes les scènes.
- `AlertsTest` : parsing MeteoAlarm, NWS, GDACS, ReliefWeb, USGS, déduplication, démo et extraction du vent soutenu.
- `SunCalculatorTest`, `WmoWeatherTest`, `WeatherSceneTest`, `OpenMeteoParsingTest`.

### Vérification visuelle et réelle

- **Mode Démo (visuels)** : ouvrir **Réglages → Variantes météo (Démo)** pour prévisualiser les ciels 5 arrêts, nuages volumétriques, soleil/lune, pluie avec éclaboussures, neige, sable/haboob, ouragans et tornades dans l'app et le fond d'écran animé.
- **Villes & alertes réelles (automatique)** : tester une ville côtière brumeuse (ex. **Biarritz**, **Brest**, **San Francisco**), une ville désertique (ex. **Dubaï**, **Riyad**, **Dakar** pour `dust`/`pm10`), une ville calme de nuit/jour (**Pau**) pour le confort thermique (`Doux`, `Tiède`, `Frais`, `Frisquet`), et des zones soumises à des alertes actives NWS/GDACS/MeteoAlarm.

## Sources des données

- **Open-Meteo Forecast** (sans clé API) : `https://api.open-meteo.com/v1/forecast`
- **Open-Meteo Geocoding** (sans clé API) : `https://geocoding-api.open-meteo.com/v1/search`
- **Open-Meteo Air Quality** (sans clé API) : `https://air-quality-api.open-meteo.com/v1/air-quality`
- **MeteoAlarm (EUMETNET)** (sans clé API) : `https://feeds.meteoalarm.org/api/v1/warnings/feeds-{country}`
- **National Weather Service** (sans clé API) : `https://api.weather.gov/alerts/active?point={lat},{lon}`
- **GDACS** (sans clé API) : `https://www.gdacs.org/gdacsapi/api/events/geteventlist/SEARCH`
- **ReliefWeb (OCHA)** (sans clé API) : `https://api.reliefweb.int/v1/disasters`
- **USGS Earthquakes** (sans clé API) : `https://earthquake.usgs.gov/fdsnws/event/1/query`

## Versioning (SemVer)

- **`0.12.0`** *(actuelle — bump `MINOR`)* : refonte du paysage unifié en fond (collines/montagne/littoral, arbres ancrés, neige progressive), phénomènes démo visibles (avalanche sur relief réel, tornade, inondation, grêle dédiée), curseur précipitations proportionnel, nuit forcée démo, 3 déclencheurs nuit forcée séparés, corrections de données/UI (48 h, pression 24 h, flèche vent, alertes défilables sans données brutes, fuseaux, recherche FR/proximité, confirmation favoris, accords français).
- **`0.9.1`** *(bump `PATCH`)* : correction du rendu aux bordures (nuages et brouillard recyclés selon leur largeur réelle, `softPuff` 256 px à bord transparent sans contour d'ellipse, volutes adoucies, traits/cirrus/ombres/brume/fumée/poussière/feuilles en fondu continu).
- **`0.9.0`** *(bump `MINOR`)* : moteur de vent unifié et synchronisé (nuages, traits de vent, pluie, neige, brouillard, fumée, poussière, débris), rafales/direction communes, planchers de vitesse en fondu pour vigilances et variantes vent/tempête, et déformation/effilochage des nuages par le vent fort.
- **`0.8.0`** : refonte visuelle niveau fond d'écran Samsung (moteur unique app + Live Wallpaper), intégration Open-Meteo Air Quality, extraction du vent soutenu des alertes et sélection automatique complète des **82/82 variantes** avec tests d'atteignabilité.
- **`0.7.0`** : mode démo catastrophes & variantes météo enrichi et corrections de rendu/matching MeteoAlarm.
- **`0.3.0`** : alertes officielles multi-sources et correction lever/coucher du soleil multi-fuseaux.
- **`0.2.0`** : fond d'écran animé système (`WallpaperService`) et moteur unique partagé.
- **`0.1.0`** : première version fonctionnelle complète.

Règle d'auto-évaluation appliquée :
- `PATCH` (`0.9.x`) : corrections de bugs, ajustements visuels mineurs ou traductions.
- `MINOR` (`0.x.0`) : nouvelles fonctionnalités rétrocompatibles.
- `MAJOR` (`x.0.0`) : première version publique stable (`1.0.0`) ou changement incompatible du format de cache.

## Limites connues

- **MeteoAlarm** : certains flux nationaux ne publient pas toujours de polygones géométriques précis ; le filtrage repose alors sur la correspondance exacte normalisée (`admin2`, `admin3`, `region`).
- **Open-Meteo Air Quality** : en cas d'indisponibilité temporaire, la météo continue de se charger normalement sans les champs `dust`/`pm10`.
- **Vent des cyclones** : si une alerte GDACS/NWS ne précise pas de vitesse soutenue et que la ville est en périphérie, la catégorie repose prudemment sur le libellé officiel et le niveau de gravité sans inventer de vitesse.
- **Détection côtière** : `CoastalZoneHelper` couvre les principaux littoraux via des bandes géographiques documentées.

## Licence

Distribué sous licence [MIT](LICENSE) — `Copyright (c) 2026 kanooob`.
