# Météo

**Version actuelle : `0.14.0`** (`versionCode = 15`, versioning [SemVer / SimVer](https://semver.org/lang/fr/) synchronisé entre `build.gradle.kts`, `strings.xml`, les réglages de l'application et ce README).

Application Android météo moderne, conçue en **Kotlin + Jetpack Compose** (`minSdk 26`, `targetSdk 37`), visuellement inspirée de l'expérience Samsung Météo sans reprendre aucune image, icône ou fond propriétaire.

## Résumé des changements (v0.14.0)

### Lot 1 — Menus : un seul arbre clair
- Fusion complète des réglages de l'application et du fond d'écran animé dans un **arbre unique de 9 catégories** réutilisé à l'identique par `SettingsSheet` et `WallpaperSettingsActivity` :
  1. **Affichage et unités**
  2. **Fond d'écran animé**
  3. **Nuit et lever**
  4. **Couleurs et palettes**
  5. **Fêtes et événements**
  6. **Alertes**
  7. **Villes et favoris**
  8. **Démo** *(strictement isolée)*
  9. **À propos**
- En-tête d'état en haut des réglages (ville par défaut, fond d'écran animé actif/inactif, nuit forcée, nombre d'alertes actives), **recherche sans accents** dans les réglages, résumé dynamique d'une ligne par catégorie.
- **Aperçu en direct** intégré directement dans *Fond d'écran animé*, *Nuit et lever*, *Couleurs et palettes*, *Fêtes et événements* et *Démo* sans quitter l'écran.
- **Démo isolée** dans sa propre catégorie étiquetée **DÉMO**, avec bouton toujours visible **Revenir à la météo réelle** réinitialisant d'un geste toutes les simulations locales.
- Libellés français harmonisés (`Automatique` partout à la place de `Auto (date réelle)` / `Auto (réel)` / `Réelle (auto)`), accords corrigés, abréviations retirées.

### Lot 2 — Écran principal
- Hiérarchie renforcée (ville/température/condition → alertes → prévisions → tuiles) sans masquage des tuiles au défilement ; ville toujours visible au-dessus des alertes dépliées.
- Voile de lisibilité (`NativeSceneRenderer`) et opacité des cartes (`GlassWhiteSurface`, `TextTertiaryWhite`) renforcés pour les scènes claires, neige, brouillard et plein soleil.
- Détail horaire affichant désormais réellement les **48 heures** (au lieu de 24), calculs partagés entre tuiles et feuilles de détail pour **Pression** (tendance 24 h visible sur la tuile) et **Précipitations** (`Probabilité maximale`), boussole du **Vent** clarifiée avec repère `N` et formulation *« De … vers … »*.

### Lot 3 — Finition
- **Icône adaptative, icône monochrome et image statique Material You** : choix parmi **7 palettes intégrées** (Océan, Forêt, Ambre, Lavande, Ardoise, Corail, Nuit) ou **3 couleurs personnalisées (RVB)** pour orienter Material You et l'écran de verrouillage. Application de l'icône adaptative sans réinstallation via `<activity-alias>` (note honnête sur le redémarrage éventuel du lanceur selon le constructeur / One UI). Vraie **icône monochrome thématique** (`ic_launcher_monochrome.xml`) lisible (soleil / nuage / colline) avec aperçus écran de verrouillage et icônes thématiques.
- **Recherche de ville** : classement exact → pays de l'utilisateur / ville active → proximité (`Brest` France avant `Brest` Biélorussie). Dialogue **Consulter sans ajouter** / **Ajouter aux favoris** / **Annuler** : aucune ville recherchée n'est ajoutée en silence.
- **Widget** teinté avec la palette de la scène courante (`widget_hourly_row` et pastille d'alerte) et URI unique par widget/ville pour garantir l'ouverture de la bonne ville au tap.
- **ReliefWeb** (ou autre source secondaire injoignable) signalé sobrement une fois avec bouton de masquage, tout en gardant l'état détaillé dans **Réglages → Alertes** et un avertissement permanent si *toutes* les sources sont injoignables.
- Zones tactiles d'au moins **48 dp** et respect de la taille de police système.

### Où chaque ancien réglage a déménagé (v0.13.0 → v0.14.0)

| Ancien réglage (app ou fond d'écran) | Nouvel emplacement unique |
| :--- | :--- |
| Unité de température, unité de vent, animations dans l'app | **Affichage et unités** |
| Bouton *Appliquer*, animations du fond, infos discrètes, éléments superposés, intensité des particules | **Fond d'écran animé** |
| Rester en nuit jusqu'au lever, horaires semaine/week-end, étendre à l'app, Ne pas déranger / Silencieux / Sommeil, aperçu transition 10 min, 4 styles de nuit forcée | **Nuit et lever** |
| Source de couleurs, palettes prédéfinies, intensité, retour météo naturelle, accorder l'app / widgets *(+ nouvelles couleurs RVB personnalisées, icône adaptative/monochrome et image statique)* | **Couleurs et palettes** |
| Activer les fêtes, catégories actives, anniversaire local | **Fêtes et événements** |
| Pastille d'alerte fond d'écran, effets catastrophe (app et fond d'écran), état des sources | **Alertes** |
| Ville par défaut au démarrage, ville du fond d'écran, accès recherche / favoris | **Villes et favoris** |
| Démo catastrophe, variantes météo et phénomènes, phase lunaire, forcer la nuit, quantité de pluie, **démo des fêtes** *(retirée de Fêtes)* | **Démo** |
| Version, sources, confidentialité, licence MIT | **À propos** |

### Comment vérifier qu'aucun réglage n'a été perdu
Toutes les clés DataStore existantes (`pref_*` et `wp_*` dans `LocalMeteoStore`) sont conservées à l'identique ; 4 clés optionnelles ont été ajoutées (`wp_custom_primary_argb`, `wp_custom_secondary_argb`, `wp_custom_tertiary_argb`, `wp_static_icon_palette`). Lors d'une mise à jour depuis `0.13.0` : vos unités, villes, favoris, préférences de nuit/lever, fête, anniversaire et palette active restent automatiquement chargés. Vérifiez l'en-tête d'état en haut de **Réglages** et lancez `./gradlew :app:testDebugUnitTest`.

## Résumé conservé (v0.13.0)

1. **Couleurs Material You & palette depuis la scène** (`WallpaperPalette`, `SystemPaletteExtractor`, `GlassCard`, `MeteoWallpaperService`, `MeteoWidgetRenderer`)
   - Nouveau choix de source de couleurs pour le fond d'écran animé : **Couleurs météo par défaut**, **Palette depuis la scène** (extraction de la teinte dominante de la scène réelle, transmise à Android via `WallpaperColors` API 27+/31+ et réutilisée dans l'app/widgets), **Material You système** (Android 12+ avec repli propre) ou **Palette manuelle** (6 thèmes : Océan, Forêt, Ambre, Lavande, Ardoise, Corail).
   - Curseur d'intensité réglable (touche légère à recoloration franche), aperçu en direct, application immédiate, retour aux couleurs météo en un tap, et activation optionnelle sur l'application et par widget.
   - Vérité météo préservée : les alertes rouges/violettes restent vives, la neige reste blanche et la nuit reste sombre.
2. **Animations de fêtes et d'événements locales** (`HolidayCalendar`, `FestiveOverlayRenderer`)
   - Animations légères, économes en batterie et à particules bornées dessinées **par-dessus** la scène météo réelle : feux d'artifice (Nouvel An et fête nationale selon le pays de la ville, ex. 14 juillet en France), neige scintillante et guirlandes (Noël), citrouilles et chauves-souris (Halloween), cœurs (Saint-Valentin), œufs et lapin (Pâques, calcul astronomique local), confettis (anniversaire optionnel renseigné localement), pluies de météores renforcées de nuit (Quadrantides, Lyrides, Perséides, Géminides) et éclipses solaires/lunaires calculées localement selon la visibilité depuis la ville (2024–2030).
   - Aucun appel réseau, aucune fête ni éclipse inventée ; interrupteur global, choix par catégorie, coupure automatique pendant les alertes graves (**Rouge** / **Violette**), et **mode démo** pour forcer chaque animation immédiatement.
3. **Nuit forcée fidèle à la météo & 4 styles au choix** (`ForcedNightStyle`, `NightHoldResolver`, `AtmosphericSceneDrawer`, `NativeSceneRenderer`)
   - Quand la nuit est forcée (heure de lever, Ne pas déranger, silencieux, sommeil ou démo), la météo courante (pluie, vent, neige, orage, brouillard, nuages, lune réelle) reste affichée de nuit par défaut — jamais remplacée par un ciel clair générique.
   - 4 styles sélectionnables avec aperçus visuels 2×2 en direct dans les réglages : **Météo actuelle de nuit** (défaut), **Nuit claire étoilée avec lune réelle**, **Nuit profonde** (très sombre, économe OLED) et **Nuit douce bleu profond**.

### Comment tester en démo (v0.14.0)
- **Réglages unifiés** : ouvrir **Réglages**, tester la barre de recherche (`lune`, `icone`, `reliefweb`), ouvrir **Démo** et activer plusieurs simulations, vérifier que le bouton **Revenir à la météo réelle** les efface toutes d'un geste.
- **Couleurs, icône et écran de verrouillage** : ouvrir **Réglages → Couleurs et palettes**, tester **Personnalisée** (curseurs RVB) et les 7 palettes d'icône adaptative/monochrome, puis **Appliquer l'icône adaptative** ou **Verrouillage**.
- **Recherche de ville** : chercher `Brest`, vérifier que *Brest, Bretagne, France* apparaît en premier, puis tester **Consulter sans ajouter** (aucun ajout dans les favoris).


## Nouveautés conservées de la version `0.11.0`

1. **Collines et horizon plus présents** (`AtmosphericSceneDrawer`, `WeatherVariantRenderer`, `DisasterSceneRenderer`)
   - Horizon remonté (`FAR_RIDGE_Y = 0.705`, `MID_RIDGE_Y = 0.772`, `NEAR_RIDGE_Y = 0.842`) avec silhouette de ville et reliefs rehaussés proportionnellement dans l'app et dans le fond d'écran, sur toutes les variantes météo et catastrophes.
2. **Suppression des lignes blanches (crêtes et ciel)** (`AtmosphericSceneDrawer`, `WeatherVariantRenderer`, `DisasterSceneRenderer`, `NativeSceneRenderer`)
   - Crêtes propres sans liseré parasite : manteau neigeux, givre et flashs d'orage strictement découpés à l'intérieur des silhouettes de collines, antialiasing + `dither` activés partout.
   - Remplacement des lignes horizontales à dégradé par des bouffées radiale douces superposées pour les cirrus et traits de vent, et suppression de tous les stops `Color.TRANSPARENT` (remplacés par la même teinte à alpha `0`) pour éliminer les coutures horizontales dans le ciel, à vent faible comme à vent fort.
3. **Alertes multiples et scène Avalanche dédiée** (`DisasterSceneRenderer`, `DemoDisaster`, `AlertComponents`, `NativeSceneRenderer`, `MeteoWallpaperService`)
   - Ajout d'**Avalanche** dans les phénomènes démo (13 phénomènes) avec une icône dédiée (`Landslide`) distincte du séisme et une scène réaliste : versant enneigé, coulées de neige découpées dans la pente, panaches de poudreuse poussés par le vent et particules en suspension.
   - Affichage multi-alertes (`drawDiscreetAlertBadges`) : la plus grave pilote la scène catastrophe et **toutes les autres alertes actives** restent visibles en pastilles empilées en français (avec résumé de débordement au-delà de 3), sans jamais disparaître derrière la première alerte.
4. **Nuit forcée en mode Sommeil / Ne pas déranger & transition de 10 min** (`SystemQuietModeDetector`, `NightHoldResolver`, `NativeSceneRenderer`, `MeteoWallpaperService`, `WallpaperSettingsActivity`, `WeatherDashboardScreen`)
   - Option dédiée dans **Personnaliser le fond d'écran** : maintient la scène de nuit quand le téléphone est en mode Sommeil / Ne pas déranger / silencieux, et revient automatiquement à la vraie météo dès l'arrêt du mode ou l'heure de lever.
   - Transition continue de **10 minutes** (fondu lune ↔ soleil en passe unique sans surimpression) : la lune descend derrière la colline avec halo sur la crête pendant que le soleil se lève de l'autre côté, le ciel traverse les teintes d'aube et les étoiles s'effacent progressivement. Aperçu interactif (curseur `0 % → 100 %`) dans les réglages du fond d'écran.
   - Les alertes graves (**Rouge** / **Violette**) contournent immédiatement la nuit forcée et le mode scène pure : badge et scène catastrophe restent visibles en permanence.
5. **Précipitations proportionnelles au taux réel (`mm/h` et `cm/h`)** (`PrecipitationScale`, `NativeSceneRenderer`, `LandscapeAnimator`, `ParticleEngine`, `SettingsSheet`)
   - Densité, longueur, épaisseur, éclaboussures et ruissellement sur la colline pilotés par la donnée Open-Meteo de l'heure en cours :

| Taux pluie (`mm/h`) | Rendu visuel | Gouttes |
| :--- | :--- | :---: |
| `< 0,1 mm/h` | Bruine à peine visible | 6 – 14 |
| `0,1 – 0,5 mm/h` | Pluie très faible | 15 – 28 |
| `~ 1,0 mm/h` | Pluie nette | 46 |
| `~ 5,0 mm/h` | Averse franche | 112 |
| `>= 10,0 mm/h` | Déluge (plafond 220 à `20+ mm/h`) | 175 – 220 |

   - Même principe proportionnel pour la **neige** (`cm/h`, jusqu'à 120 flocons), la **grêle** (jusqu'à 90 grêlons) et le **grésil**.
   - **Donnée absente (`null`)** : repli exact sur les valeurs fixes par variante (`30` bruine, `46` faible, `70` modérée, `104` averse), jamais d'invention.
   - **Mode Démo** : sélecteur **Quantité de précipitations (Démo)** dans les réglages (`Auto (réel)`, préréglages `0,05` à `20 mm/h` et curseur continu).

## Nouveautés conservées de la version `0.10.0` (8 lots)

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

## Comment tester

### Tests unitaires
```bash
./gradlew :app:testDebugUnitTest
```
Couvre notamment :
- `WallpaperPaletteTest` (extraction dominante, protection neige blanche et obscurité nocturne, alerte rouge, teinte manuelle / Material You et drapeau nuit profonde),
- `HolidayCalendarTest` (Pâques 2024–2028, fête nationale par pays, pluies de météores nocturnes, anniversaire local, visibilité régionale des éclipses et désactivation sur alerte grave),
- `PrecipitationScaleTest` (échelle `0,05` à `20 mm/h`, neige `cm/h`, grêle, grésil et repli exact `null` sur `30 / 46 / 70 / 104`),
- `NightHoldResolverTest` (semaine/week-end, mode Sommeil / NpD, 4 styles de nuit forcée, fondu d'entrée/sortie, transition céleste de 10 min, contournement alertes graves),
- `AlertsTest` (13 phénomènes dont **Avalanche**, conservation et tri de plusieurs alertes actives),
- `NativeSceneRendererTest` (opacité et rendu de toutes les variantes, avalanche, neige, brouillard, nuit claire, vent faible/fort, transition d'aube `0 → 1`, bruine vs déluge et pastilles multi-alertes),
- `MoonCalculatorTest`, `LandscapeAnimatorTest`, `SunCalculatorTest`, `WmoWeatherTest`, `WeatherSceneTest`, `WindSyncTest`, `OpenMeteoParsingTest`.

### Vérification manuelle
1. **Collines plus hautes** : ouvrir l'app et le fond d'écran sur plusieurs variantes (nuit claire, pluie, brouillard, orage) et vérifier la présence de la silhouette de ville et des reliefs sans écraser les icônes ni les cartes.
2. **Lignes blanches (collines et ciel)** : tester en démo **Neige**, **Brouillard**, **Nuit claire**, **Vent fort** et **Tempête** ; observer les crêtes de collines (y compris pendant les flashs d'orage) et la zone des nuages/traits de vent.
3. **Avalanche & multi-alertes** : dans **Réglages → Développeur / Démo**, activer **Avalanche** (Orange ou Rouge) ; vérifier la coulée neigeuse, la poudreuse et le badge français. Avec 2 alertes actives simultanément (ex. vraie alerte + démo), vérifier que la plus grave pilote la scène et que la seconde reste affichée en badge/bandeau.
4. **Nuit forcée & transition 10 min** : ouvrir **Réglages → Personnaliser le fond d'écran**, activer **Nuit forcée en mode Sommeil / Ne pas déranger**, tester le mode silencieux / Ne pas déranger du téléphone, puis utiliser **Aperçu transition lever (10 min)** et faire glisser le curseur de `0 %` à `100 %` pour voir le coucher de lune, le halo sur la crête, les teintes d'aube et le lever du soleil. Vérifier qu'une alerte démo Rouge reste visible immédiatement.
5. **Pluie proportionnelle** : dans **Réglages → Variantes météo (Démo)**, choisir une variante pluie/neige/grêle puis tester **Quantité de précipitations (Démo)** de `0,05 mm/h` (bruine quasi invisible) à `1,0`, `5,0` et `12–20 mm/h` (déluge avec ruissellement intense), et revenir sur **Auto (réel)**.
6. **Fonctions 0.10.0** : tuile **Soleil & Lune**, mode scène pure, widgets 3 tailles, tuiles cliquables avec graphiques et transparence réseau en mode hors ligne.

## Sources des données

- **Open-Meteo Forecast & Geocoding** (sans clé API) : `https://api.open-meteo.com/v1/forecast`, `https://geocoding-api.open-meteo.com/v1/search`
- **Open-Meteo Air Quality** (sans clé API) : `https://air-quality-api.open-meteo.com/v1/air-quality`
- **MeteoAlarm (EUMETNET)** (sans clé API) : `https://feeds.meteoalarm.org/api/v1/warnings/feeds-{country}`
- **National Weather Service** (sans clé API) : `https://api.weather.gov/alerts/active?point={lat},{lon}`
- **GDACS** (sans clé API) : `https://www.gdacs.org/gdacsapi/api/events/geteventlist/SEARCH`
- **ReliefWeb (OCHA)** *(nécessite un `appname` pré-approuvé depuis nov. 2025 ; signalé honnêtement comme injoignable sinon)* : `https://api.reliefweb.int/v2/disasters`
- **USGS Earthquakes** (sans clé API) : `https://earthquake.usgs.gov/fdsnws/event/1/query`

## Versioning (SemVer / SimVer — auto-évaluation)

- **`0.13.0`** (`MINOR`, `versionCode = 14`) *(actuelle)* : ajout rétrocompatible des couleurs Material You / palette dynamique depuis la scène (`WallpaperColors`, app et widgets), des animations locales de fêtes et d'événements astronomiques (avec mode démo et coupure sur alerte grave), et des 4 styles de nuit forcée préservant la météo courante.
- **`0.12.0`** (`MINOR`, `versionCode = 13`) : version intermédiaire précédente du socle live wallpaper, collines, lune réelle et nuit forcée.
- **`0.11.0`** (`MINOR`, `versionCode = 12`) : ajout rétrocompatible des 5 chantiers (collines relevées, suppression des lignes blanches crêtes/ciel, scène avalanche + badges multi-alertes, nuit forcée Sommeil/NpD + transition céleste de 10 min, précipitations proportionnelles au taux réel `mm/h` / `cm/h` avec contrôles démo).
- **`0.10.0`** (`MINOR`, `versionCode = 11`) : ajout rétrocompatible des 8 lots (phases de lune réelles, bords de nuages/particules, interactions paysage, nuit jusqu'au lever, fond sans interface, widgets 3 tailles, tuiles/cartes cliquables avec graphiques, polissage contraste & transparence des sources injoignables).
- **`0.9.1` → `0.7.0`** : versions précédentes (moteur vent unifié, 82 variantes automatiques, rendu opaque, alertes multi-sources, Live Wallpaper, socle météo).

Règle d'auto-évaluation appliquée : `PATCH` pour correctifs/ajustements, `MINOR` pour fonctionnalités rétrocompatibles (cas de cette livraison), `MAJOR` pour `1.0.0` ou changement cassant de format.

## Limites connues

- **ReliefWeb** exige un `appname` pré-approuvé par OCHA depuis novembre 2025 ; en son absence, la source est affichée explicitement comme injoignable sans masquer les autres sources.
- Les courbes horaires de vent, humidité, pression et UV apparaissent après une actualisation réseau sur la ville (compatibilité préservée avec les anciens caches locaux).

## Licence

Distribué sous licence [MIT](LICENSE) — `Copyright (c) 2026 kanooob`.
