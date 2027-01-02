# Météo

**Version actuelle : `0.17.0`** (versioning [SemVer](https://semver.org/lang/fr/) synchronisé entre `app/build.gradle.kts`, `strings.xml`, les réglages de l'application et ce README).

Application Android météo moderne, conçue en **Kotlin + Jetpack Compose** (`minSdk 26`, `targetSdk 37`), visuellement inspirée de l'expérience Samsung Météo sans reprendre aucune image, icône ou fond propriétaire.

## Résumé des changements (`0.17.0` — scène proche du vrai ciel)

Chaque effet s'appuie exclusivement sur des **données réelles Open-Meteo** ou des **calculs astronomiques/physiques locaux** (zéro invention, repli propre si une donnée manque).

1. **Soleil à sa vraie place**
   - *Donnée / calcul* : position solaire calculée localement (`SunCalculator.computeSolarPosition`, équations NOAA/Meeus depuis latitude, longitude et heure UTC).
   - *Effet* : disque bas et chaud le matin/soir, haut à midi, absent sous l'horizon, halo de crête et éclairage directionnel cohérents sur toutes les scènes diurnes.
   - *Vérifier en démo* : comparer la hauteur du soleil entre une ville à l'est (ex. Tokyo) et une ville à l'ouest (ex. Pau) ou au crépuscule.

2. **Couches de nuages**
   - *Donnée / calcul* : `cloud_cover_low`, `cloud_cover_mid`, `cloud_cover_high` (`current` + `hourly`) et vents d'altitude `850 hPa`, `700 hPa`, `300 hPa` Open-Meteo (`CloudLayers`), repli sur `cloud_cover` + code WMO si absents.
   - *Effet* : cirrus fins et lents en altitude, nuages moyens diffus, nuages bas gris et rapides ; ciel couvert uniforme **uniquement** quand les trois couches sont très chargées.
   - *Vérifier en démo* : observer la vitesse différentielle et la transparence des cirrus vs nuages bas sous **Réglages > Démo > Nuages / Couvert / Averses**.

3. **Vent réel**
   - *Donnée / calcul* : `wind_speed_10m`, `wind_gusts_10m`, `wind_direction_10m` et vents par niveau (`ParticleEngine`).
   - *Effet* : pluie et débris inclinés/portés dans le sens réel du vent, arbres et herbes du premier plan penchés par les rafales synchronisées, nuages dérivant selon la direction réelle de leur étage.
   - *Vérifier en démo* : tester les variantes **Rafales**, **Coup de vent**, **Vent d'ouest** ou **Tempête** dans **Réglages > Démo**.

4. **Sol et saisons**
   - *Donnée / calcul* : date locale + latitude + température (`SeasonResolver`, hémisphère sud inversé, zones tropicale/subtropicale/tempérée/boréale) et historique 12 h Open-Meteo (`GroundPhysicsResolver` : chutes de neige récentes, heures depuis dernière pluie, rayonnement et hauteur solaire).
   - *Effet* : collines et feuillus printemps vert, été sec, automne orange, branches nues en hiver tempéré (conifères persistants) ; neige au sol qui fond selon T° ; flaques qui sèchent après la pluie ; brouillard matinal qui se lève avec le soleil.
   - *Vérifier en démo* : tester une ville tempérée vs tropicale / hémisphère sud, puis les variantes **Neige**, **Brouillard matinal** et **Pluie** (curseur mm/h).

5. **Ciel nocturne réel**
   - *Donnée / calcul* : position/illumination lunaire réelle (`MoonCalculator`), opacité effective des couches nuageuses et calendrier réel des pluies de météores (`NightSkyResolver` : Quadrantides, Lyrides, Êta Aquarides, Perséides, Orionides, Léonides, Géminides, Ursides).
   - *Effet* : étoiles atténuées par la pleine lune (uniquement si levée) et les nuages ; voie lactée visible uniquement par nuit claire sans lune lumineuse ; lumière cendrée renforcée sur les croissants ; étoiles filantes intensifiées pendant les essaims connus.
   - *Vérifier en démo* : dans **Réglages > Démo**, activer **Forcer la nuit**, comparer **Nouvelle lune** / **Premier croissant** / **Pleine lune** et cocher **Étoiles filantes**.

6. **Détails vivants**
   - *Donnée / calcul* : fenêtre solaire aube/crépuscule sans pluie ni vent fort (`LivingDetailsResolver`), détection côtière/lacustre (`CoastalZoneHelper` + `WaterBodyHelper`), hauteur solaire `1°..42°` + pluie active/récente pour l'arc-en-ciel (`WeatherVariantSelector`).
   - *Effet* : oiseaux matin/crépuscule par beau temps (absents sous pluie battante, neige, orage ou vent fort) ; plan d'eau et reflets du soleil/de la lune si ville côtière ou lacustre (ex. Brest, Genève, Annecy) ; arc-en-ciel centré **à l'opposé** du soleil bas et absent sinon.
   - *Vérifier en démo* : choisir **Genève** ou **Brest** pour le plan d'eau et les reflets, **Aube/Crépuscule** calme pour les oiseaux, et activer **Arc-en-ciel** dans **Réglages > Démo** (visible uniquement si les conditions solaires/démo le permettent).

## Résumé des changements (`0.16.0` — correctifs test Ramus, suite)

### Lot 1 — Haut des réglages lisible
- Remise à zéro propre du défilement à chaque changement de catégorie dans `UnifiedSettingsScreen`.
- Champ « Rechercher un réglage… » rendu opaque avec hauteur confortable et espacement franc avant la liste.
- Transitions entre catégories adoucies sans texte fantôme superposé.
- *Vérifier* : ouvrir **Réglages**, vérifier l'absence de chevauchement avec « État actuel » et la recherche, taper un mot-clé puis ouvrir/fermer plusieurs catégories.

### Lot 2 — Démo honnête et lisible
- Réinitialisation des simulations démo également lors de la suppression de la ville active.
- Bouton « Automatique » dans les variantes démo efface désormais aussi les phénomènes démo actifs (jamais deux sélections contradictoires).
- Curseur de quantité de précipitations centré graphiquement sur la piste avec pastille nette.
- *Vérifier* : dans **Réglages > Démo**, activer un effet + une variante + la quantité de pluie, puis revenir sur **Automatique** ou changer de ville / toucher **Réel** sur l'écran principal.

### Lot 3 — Artefacts graphiques
- Image statique du fond d'écran et aperçu écran de verrouillage recalculés selon la vraie source choisie (`Personnalisée`, `Prédéfinie`, `Material You`, `Scène active` ou palette d'icône).
- Rendu nocturne réaliste (croissant de lune + étoiles, sans soleil jaune ni nuage blanc forcé) dès que la palette est sombre, fichier versionné par empreinte et purge préalable du cache système écran de verrouillage (`FLAG_LOCK`) sur Samsung One UI.
- Guirlande de Noël remontée le long du bord supérieur en mode app pour ne jamais croiser les icônes d'en-tête ; pastilles d'alerte bornées en hauteur dans les aperçus compacts ; opacité des cartes légèrement renforcée.
- *Vérifier* : dans **Réglages > Couleurs et palettes**, changer de palette (dont **Nuit** ou une couleur sombre personnalisée), vérifier que l'aperçu change instantanément puis réappliquer à l'écran de verrouillage.

### Lot 4 — Données et textes
- Calcul astronomique local complet de la lune (algorithmes Meeus sans réseau) : altitude, azimut, présence au-dessus de l'horizon, arc céleste, heures exactes de lever et de coucher dans le fuseau de la ville.
- Nouvelle tuile **Lune** dédiée (phase illustrée, nom complet, illumination, statut d'horizon, lever/coucher) et fiche détail enrichie ; la phase démo conserve les vraies heures locales.
- Lune affichée dans le ciel (app, fond d'écran animé et widget) uniquement lorsqu'elle est réellement au-dessus de l'horizon, y compris de jour lorsqu'elle y est visible.
- Probabilité `100%` / `Max : 100 %` empêchée de couper sur deux lignes dans les prévisions 10 jours et la tuile Précipitations.
- *Vérifier* : faire défiler jusqu'à la tuile **Lune**, toucher la tuile pour voir azimut/hauteur/lever/coucher, et vérifier la tuile **Précipitations** et la liste **10 jours**.

## Résumé des changements (`0.15.0` — correctifs test Ramus)

### Lot 1 — Haut des réglages lisible
- Correction de l'empilement vertical dans `SettingsRootView` : la carte « État actuel », la barre « Rechercher un réglage… » et les cartes de catégories (`Affichage et unités`, `Fond d'écran animé`, etc.) ne se chevauchent plus à aucune taille d'écran.
- Recherche immédiatement accessible et fonctionnelle sans cliquer sur la catégorie derrière, gestion propre du clavier (`imePadding`).
- Transitions entre catégories fluidifiées sans texte fantôme superposé.

### Lot 2 — Démo honnête et lisible
- Bandeau **`DÉMO active · aperçu local`** toujours visible en haut de l'écran principal dès qu'une simulation est active (catastrophe, variante, précipitations, nuit forcée, phase lunaire, effets ou fête), avec bouton **« Réel »** en un appui.
- Réinitialisation automatique des simulations démo dès un changement de ville (balayage, favoris, recherche, consultation temporaire, GPS).
- Avalanche simulée recalée sur la crête réelle du paysage (`phase = 0.6f`), avec ombre de front contrastée, volutes de poudreuse plus denses et panache au pied de la colline.
- Cartes d'alerte simulées (ex. tornade, inondation) toujours visibles même si plus de 2 vraies alertes sont actives.
- Familles de variantes météo mutuellement exclusives avec « Automatique » : toucher « Neige » ou « Orages » applique immédiatement une variante représentative et ouvre les sous-variantes ; curseur de précipitations redessiné avec pastille blanche bien visible sur la piste.

### Lot 3 — Artefacts graphiques
- Suppression du liseré blanc dur sur les crêtes (neige, givre, éclair de crête adoucis) qui traversait cartes, tuiles, aperçus démo et vignettes de nuit.
- Cartes translucides renforcées (`GlassCard`) et sapins ancrés dans le versant pour que le paysage reste proprement en fond sans silhouettes flottantes dans les cartes.
- Feux d'artifice déplacés dans le ciel médian, sous l'en-tête ville/icônes.
- Marge haute sécurisée et troncature propre pour les pastilles d'alerte dans l'aperçu démo ; suppression des libellés tronqués dans « Couleurs et palettes » et boutons de fond statique empilés verticalement.

### Lot 4 — Données et textes
- Dates d'alerte formatées avec séparateur clair (`01/01 à 16:08`), déduplication des alertes répétées d'une même source sur la même journée (hors séismes/tsunamis distincts) et icône vectorielle dédiée `ic_avalanche`.
- Prévisions 10 jours : icônes cohérentes quand la probabilité ou le cumul de pluie/neige est élevé (`effectiveDailyWeatherCode`), colonne de probabilité élargie sans retour à la ligne sur `100%`, et espace insécable avant `%` dans les tuiles et fiches de détail.
- Heure « Mis à jour à » formatée avec `DateTimeFormatter` dans le fuseau horaire de la ville (repli sur le fuseau local de l'appareil au lieu d'UTC).
- Bannière de source secondaire injoignable (ex. ReliefWeb) affichée sobrement une fois puis masquée automatiquement (état complet toujours visible dans `Réglages > Alertes`).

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

- **`0.17.0`** *(actuelle — bump `MINOR` unique depuis `0.16.0`)* : rapprochement de la scène avec le vrai ciel sans casser l'existant (soleil astronomique local, couches de nuages et vents 850/700/300 hPa Open-Meteo, vent/rafales sur herbe et arbres, saisons et physique du sol, ciel nocturne/météores réels, oiseaux, reflets eau côtière/lacustre et arc-en-ciel antisolaire). Auto-évaluation SimVer : `MINOR` car ajout de fonctionnalités visuelles et champs optionnels rétrocompatibles.
- **`0.16.0`** : correctifs issus du test Ramus (suite) — haut des réglages lisible, démo honnête, artefacts graphiques corrigés, calcul astronomique lunaire complet et tuile Lune.
- **`0.15.0`** : correctifs issus du test Ramus (haut des réglages sans chevauchement, démo honnête avec bandeau/reset 1 tap et arrêt au changement de ville, avalanche recalée sur la colline, suppression du liseré blanc et des artefacts visuels, dates/déduplication/icône avalanche, icônes 10 jours cohérentes, fuseau horaire local de « Mis à jour à » et notice ReliefWeb sobre une seule fois).
- **`0.14.0`** : arbre unique de réglages en 9 catégories avec recherche/état/démo isolée, luminosité des scènes pilotée par le rayonnement solaire Open-Meteo (pluie/brouillard/neige/couvert réalistes de jour), Material You synchronisé via `WallpaperColors` + image statique régénérée + icône monochrome propre, persistance du masquage des sources injoignables et polish accessibilité `48 dp`.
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
