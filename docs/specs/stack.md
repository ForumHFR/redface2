---
title: Stack technique
parent: Spécifications
nav_order: 2
permalink: /specs/stack
---

# Stack technique
{: .fs-8 }

Chaque choix a été évalué, comparé et verrouillé. Voici le détail.
{: .fs-5 .fw-300 }

---

## Vue d'ensemble

| Brique | Choix | Alternative écartée | Raison |
|--------|-------|-------------------|--------|
| Langage | **Kotlin** | Java | Standard Android depuis 2019, null safety, coroutines |
| UI | **Jetpack Compose** (via compose-bom) | XML layouts | Direction officielle Google, déclaratif, plus maintenable |
| Design system | **Material 3** + **Material 3 Adaptive 1.2+** + **Material Color Utilities 5.0.1** | Material 2 | Standard 2026, dynamic color opt-in, presets/custom RGB seedés, canonical layouts (list-detail, supporting pane). Décisions design détaillées ci-dessous. |
| Architecture | **MVI** (MVVM+UDF) | MVVM classique | Flux unidirectionnel, état prévisible, idéal pour un forum reader |
| Navigation | **Compose Navigation 3** (1.1.0+, stable depuis 08/04/2026) | Circuit, Decompose, Navigation 2.x | Compose-first : back stack en state (`NavBackStack<NavKey>`), rendu single-pane via `NavDisplay(backStack, onBack, entryDecorators, entryProvider { entry<…> })`, multi-pane via `ListDetailPaneScaffold` (M3 Adaptive). Cf. [ADR-008]({{ site.baseurl }}/adr/008-compose-navigation-3). |
| DI | **Hilt (KSP)** | Koin | Erreurs à la compilation, intégration Jetpack, standard contributeurs |
| HTTP | **OkHttp 5** (5.3+) | Retrofit, Ktor | Stratégie hybride HTML + REST JSON ([ADR-003]({{ site.baseurl }}/adr/003-api-rest-hfr-hybride)) : 6 endpoints REST côté browsing, scraping HTML pour le reste. OkHttp brut suffit, pas de Retrofit. Stable depuis 07/2025 (`callTimeout` via `kotlin.time.Duration`, `mockwebserver3`). |
| Sérialisation JSON | **kotlinx.serialization** (`kotlinx-serialization-json`) | Moshi, Gson | Côté `:core:data` pour les DTO REST `@Serializable` (Phase 1C-A). Aucune dépendance KSP / annotation processor — Kotlin compiler plugin natif déjà câblé dans `gradle/libs.versions.toml`. |
| Parsing HTML | **Jsoup** | Regex, custom parser | Standard JVM, CSS selectors, battle-tested |
| Cache locale | **Room** | DataStore, SQLDelight | Standard Android, intégration Flow, migrations |
| Stockage cookies HFR | **DataStore non chiffré** + FBE plateforme + `allowBackup="false"` | EncryptedSharedPreferences (**déprécié**), Tink ou clé Keystore custom (overkill, redondant avec FBE puisque le password transite en clair côté HFR) | Décision Option A : re-login manuel à l'expiration session, pas de password stocké. Cf. [ADR-002]({{ site.baseurl }}/adr/002-credentials-option-a). |
| Images | **Coil 3+** | Glide | Natif Compose, coroutines, plus idiomatique Kotlin |
| Viewer d'images | **Telephoto 0.19+** (`zoomable-image-coil3`) | zoom maison | Pinch, pan, double-tap et sous-échantillonnage des grands bitmaps derrière `ZoomableRemoteImage` dans `:core:ui`; dépendance instanciée uniquement par l'écran plein format. |
| Async | **Coroutines + Flow** | RxJava | Standard Kotlin, plus léger, meilleure intégration Compose |
| Enforcement archi | **Konsist** | ArchUnit | Kotlin-first, voit les sealed/data/internal ; ArchUnit = bytecode-only, perd la finesse Kotlin |
| Style + deprecations | **Detekt** | ktlint | Plus riche, règles custom possibles |
| A11y + i18n + correctness | **Android Lint** (natif) | — | Déjà présent, config `lintOptions` |
| Screenshot testing | **Roborazzi adopté (Phase 4)** | [ADR-016]({{ site.baseurl }}/adr/016-roborazzi-screenshot-testing) | JVM via Robolectric, sans device ; **`verify` bloquant**, `record` explicite avec relecture en planche-contact (mode opératoire dans [contributing.md]({{ site.baseurl }}/guides/contributing#tests)) ; Compose Preview pour le design |
| minSdk | **29** | 26, 31 | Android 10 : Scoped Storage, TLS 1.3, dark thème natif, ~88-90% parc 04/2026 |

> **Versions précises** : le Gradle version catalog `gradle/libs.versions.toml` est la source de vérité unique. Ce tableau garde les versions **major.minor** quand elles sont structurelles (Material 3 Adaptive 1.2+ pour les canonical layouts, Compose Navigation 3 pour les back stacks en state, OkHttp 5 pour le client HTTP + `CookieJar`). Les patches stables 2026 sont à résoudre via Context7/Docfork quand on interroge les docs officielles (cf. [#19](https://github.com/ForumHFR/redface2/issues/19)).

---

## Détail des choix

### Kotlin

Pas de débat ici. Google a déclaré Kotlin "preferred language" pour Android en 2019. Java est toujours supporté mais toutes les nouvelles APIs, les exemples officiels et les bibliothèques modernes sont Kotlin-first.

Avantages concrets pour Redface 2 :
- **Null safety** : fini les NPE sur des champs HTML manquants
- **Coroutines** : async propre sans callback hell (adieu RxJava)
- **Extension functions** : enrichir les types Android sans sous-classes
- **Data classes** : modèles domaine en une ligne
- **Sealed classes** : MVI Intents et Effects type-safe

### Jetpack Compose

Le toolkit UI déclaratif de Google. Remplace XML layouts + `findViewById` + ButterKnife + les adapters RecyclerView.

```kotlin
// Avant (XML + Java)
TextView textView = findViewById(R.id.post_content);
textView.setText(post.getContent());

// Après (Compose)
@Composable
fun PostBody(post: Post) {
    PostRenderer(content = post.content)
}
```

Pour un forum reader, Compose apporte :
- **LazyColumn** : équivalent de RecyclerView mais déclaratif, gère des milliers de posts
- **Recomposition intelligente** : seuls les composants dont l'état change sont redessinés
- **Theming Material 3** : dark mode, dynamic colors opt-in, presets/custom RGB, typographie
- **Preview** : voir le rendu directement dans l'IDE

### MVI plutôt que MVVM

MVVM (Model-View-ViewModel) est le pattern Android classique. MVI (Model-View-Intent) ajoute une contrainte : **le flux de données est unidirectionnel**.

```
MVVM : View ↔ ViewModel ↔ Model  (bidirectionnel, état dispersé)
MVI  : Intent → ViewModel → State → View  (unidirectionnel, état centralisé)
```

Pour un forum reader, MVI est supérieur :
- L'état d'un écran "Topic" est complexe (posts, page, loading, erreur, scroll position)
- Les actions utilisateur sont bien définies (charger page, quoter, répondre, flag)
- Le debugging est simple : on inspecte l'état, on rejoue les intents
- Les tests sont des fonctions pures : intent + state actuel → nouveau state

### Décisions design (tranchées [#9](https://github.com/ForumHFR/redface2/issues/9))

Les choix design de base sont actés et étendus en Phase 4 :

| Décision | Valeur | Pourquoi |
|---|---|---|
| Accents HFR | `ROSE` par défaut, `ROUGE_REDFACE1`, six autres préréglages et RVB personnalisé | Rose (graine `#A62C2C`) et Rouge RF1 utilisent leurs palettes manuelles sur tous les fonds (#1898). Les six autres préréglages et tout RVB saisi, même identique à une graine historique, passent par `com.materialkolor:material-color-utilities`. |
| Ton clair par défaut | **Gris RF1** `#F0F0F0` | Aligne le fond avec Redface 1 (#883) tout en gardant `Blanc` et `Teinté M3` comme sorties utilisateur. |
| Dynamic color par défaut | **OFF** (libellé « Couleurs du système », Android 12+) | Préserve l'identité visuelle HFR constante ; Material You reste disponible via toggle utilisateur et laisse le ton du fond post-traiter les surfaces. |
| Font family | **Roboto** (système Android) | 0 KB APK impact. Roboto Flex / Inter = trendy sans bénéfice technique pour une app forum |
| Rendu de posts | **`PostContent` AST** + `AnnotatedString` inline + composables block | Contrat cible acté, implémentation Phase 1. HTML HFR et BBCode éditeur convergent vers la même AST, avec le parser BBCode différable jusqu'à l'éditeur Phase 2. Cf. [ADR-011]({{ site.baseurl }}/adr/011-postcontent-ast) et [#3](https://github.com/ForumHFR/redface2/issues/3). |
| Thèmes v1 | **Clair, Sombre, AMOLED** | AMOLED est un fond sombre noir pur qui conserve l’accent actif. Rose y garde sa palette dédiée. Le fond teinté M3 conserve les couleurs d’origine, y compris celles des liens et des signatures. |

**Couleur principale (#1898).** En clair, Rose garde `#8E1D24` sur tous les fonds. Rouge RF1 passe de
`#C62828` sur le fond d’origine à `#BE2626` sur le blanc et le gris RF1. En sombre, Rose garde `#FFB3B1`.
Rouge RF1 passe de `#FF8A80` sur le fond d’origine à `#FF988F` sur le noir AMOLED et les 35 crans du curseur.
Les boutons de réponse gardent leur fond (`primaryContainer`) pour chaque accent et chaque mode.

Sur les nouveaux fonds, la palette ajuste une seule fois `primary` vers le noir en clair ou vers le blanc
en sombre. Les textes opaques atteignent ainsi 4,5:1 dans la recherche, l’aperçu BBCode, les propositions
de brouillons, le bandeau des Drapeaux et les messages du lecteur. La correction est fixée en clair
par la recherche dans un sujet, en sombre par le fond d’erreur de connexion. En sombre, l’action des messages
éphémères (`inversePrimary`) suit la même règle et passe de `#C62828` à `#C12727`. La teinte et le miroir de
démarrage utilisent la même couleur principale.

**Fond sombre réglable (#1884).** Dans Réglages > Affichage > Couleurs, « Fond sombre » propose
« Noir » (0), « Gris foncé » (18) et « Gris RF1 » (34). Le curseur et les boutons − et + couvrent les 35 crans.
Le fond d’origine reste celui de Material 3. Aucun raccourci n’est alors sélectionné et le premier geste
part de sa clarté réelle, teinte activée. « Revenir au fond d’origine » rétablit ce mode.
Un ancien choix AMOLED reste intact à l’ouverture et apparaît comme « Noir », teinte désactivée.
Les raccourcis conservent la teinte, même au cran zéro où elle est sans effet.

Le champ affiche le fond réel en `#RRGGBB`. À la validation ou à la perte du focus, une saisie de six chiffres
hexadécimaux, avec ou sans `#`, donne le cran `min(34, arrondi(255 × encodage_sRGB(Y)))`, où Y est la luminance
relative. Le champ signale séparément la suppression de la couleur et le dépassement de la limite.
Une saisie invalide ne change rien. Le glissement modifie uniquement l’aperçu jusqu’au relâchement.
Les autres commandes enregistrent leur choix immédiatement. En cas d’échec, la dernière valeur confirmée revient.

L’aperçu montre un sujet non lu, un sujet lu et un message. Il reste fixe sauf s’il dépasse la moitié
de la hauteur disponible clavier fermé. En thème clair, régler le fond sombre bascule l’aperçu en sombre.
Le choix du fond clair, de l’accent, du mode de thème, des couleurs du système ou des grandes occasions le ramène
au thème actif.

Le cran zéro reprend la palette AMOLED de l’accent actif, y compris pour les couleurs du système.
Avec Rose, la barre de recherche dans un sujet garde alors la teinte AMOLED à 2 dp d’élévation (`#120D0C`).
Sans teinte, elle reste grise du cran 1 au cran 34. Les fonds des crans 18 et 34 valent alors `#121212` et
`#222222`. La teinte suit l’accent effectif avant la recoloration de saison et conserve le cran de gris après
arrondi. Le thème clair ignore le ton sombre. D’un cran à l’autre, un fond change de 2 unités sur 255 au plus.

Du cran 1 au cran 34, l’opacité de la signature augmente jusqu’à 90 %. Avec Rouge RF1, ses liens ont leur propre
encre, `#FFABA3`, pour y rester lisibles. Si une couleur du système est trop sombre, le thème l’éclaircit séparément
pour le texte opaque et pour la signature, avec les mêmes valeurs sur ces 34 crans. Rose et les autres préréglages
gardent `primary`. En clair, sur le fond sombre d’origine et sur le noir AMOLED (cran zéro compris),
les liens des signatures ordinaires gardent `primary` à 70 %. Leur contraste peut alors rester inférieur à 4,5:1.

DataStore et le miroir synchrone du premier affichage (#386) enregistrent `dark_surface_tone` sous la forme
`MATERIAL_TINTED`, `AMOLED` ou `ADJUSTABLE:<cran>:<teinte>` (0 sans teinte, 1 avec teinte). Les deux écrivent aussi
`amoled_enabled` pour les anciennes versions. Ce booléen vaut vrai pour AMOLED et pour le cran zéro, faux sinon.
Si le texte manque, est invalide ou contredit le booléen, le booléen prévaut. Une ancienne version a pu changer
ce seul réglage. Sans valeur utilisable, le fond reste « Teinté M3 ». À la première lecture de DataStore,
le miroir passe au nouveau format même si les couleurs restent identiques. Si le texte présent est périmé,
DataStore réécrit les deux clés ensemble. En cas d’échec, la valeur résolue reste affichée et la réparation
sera retentée au prochain démarrage. Deux changements opposés dans une ancienne version sans lecture intermédiaire
par la nouvelle restent indétectables. Le fond réglable peut alors revenir.

Dans le Forum et les Drapeaux, le style de texte « Normal » éclaircit progressivement les titres non lus et relève
si nécessaire l’opacité du texte lu. Le contraste visé est d’au moins 4,5 pour lire et 2,9 entre les titres
quand la couleur distingue les états. « Gras » conserve les mêmes couleurs pour les deux états. Le Forum
garde aussi les couleurs propres au sujet qui vient d’être créé.

Le draft `drafts/material3-ui-ux.md` contient les détails étendus (30 color roles, 15 typography styles, motion tokens, adaptive layouts) — c'est un document de référence pédagogique, pas une spec canonique.

### Material 3 Adaptive (tablettes, pliables, desktop Android)

Depuis Material 3 Adaptive 1.0 stable (oct. 2024, actuellement 1.2.0), Google expose trois **canonical layouts** + un scaffold adaptatif :

| API | Usage dans Redface 2 |
|---|---|
| `NavigationSuiteScaffold` (artifact `material3-adaptive-navigation-suite`) | Remplace conditionnellement `NavigationBar` (Compact) / `NavigationRail` (Medium) / `PermanentNavigationDrawer` (Expanded) en fonction de `WindowSizeClass`. Utilisé dans `MainActivity`. **Caveat** : ce scaffold ne consomme pas les status bars en mode edge-to-edge — les écrans contenus doivent ajouter `Modifier.statusBarsPadding()` **ou** un `Scaffold` interne (son `paddingValues` porte déjà status + navigation bars), jamais les deux : cumuler `.padding(innerPadding)` et `statusBarsPadding()` / `navigationBarsPadding()` double l'inset (corrigé sur le Topic en #285, sur la Vue Forum en #1149). Sans l'un des deux, le contenu passe sous la barre de statut. |
| `ListDetailPaneScaffold` | Écran Drapeaux → Topic : liste à gauche + détail à droite en Medium/Expanded, stack classique en Compact. |
| `SupportingPaneScaffold` | Éditeur Compact : contenu à gauche + preview BBCode à droite sur tablette. |
| `WindowSizeClass` | Breakpoints standards : Compact (< 600dp), Medium (600–840dp), Expanded (≥ 840dp). |

Tous ces composants sont annotés `@ExperimentalMaterial3AdaptiveApi` ou `@ExperimentalMaterial3Api` — à `@OptIn` explicitement.

### Edge-to-edge Android 15+

Sur API ≥ 35 (le projet vise `targetSdk = 36`, soumis à la même contrainte), Android impose l'edge-to-edge par défaut. Appeler `enableEdgeToEdge()` (artifact `androidx.activity 1.10+`) dans `MainActivity.onCreate()` avant `setContent`. Les composants M3 (`TopAppBar`, `NavigationBar`, `BottomAppBar`, `Scaffold`) consomment les insets automatiquement ; les écrans custom utilisent `Modifier.navigationBarsPadding()` / `imePadding()`.

### Predictive back

Android 14+ propose des animations de retour prévisuelles. En Compose :

- `PredictiveBackHandler` (Compose) pour gérer la progression custom
- `BackHandler` pour un callback standard
- Manifest : `android:enableOnBackInvokedCallback="true"` dans `<application>`

Les écrans de navigation standard n'ont pas besoin de custom — Compose Navigation 3 intègre nativement `PredictiveBackHandler` via `NavDisplay`.

### Compose Navigation 3 (pas Circuit, pas Decompose, pas Nav 2.x)

Quatre options évaluées :

| | **Navigation 3** | Navigation 2.x | Circuit (Slack) | Decompose |
|---|---|---|---|---|
| Paradigme | Compose-first, back stack en state | Fragment-inspired, graph DSL | Presenter pattern | Component tree |
| Deep linking | Parsing URI manuel → route typée | `NavDeepLink` DSL | Manuel | Manuel |
| Type safety | `@Serializable` + `NavKey` | `@Serializable` + `toRoute()` (2.8+) | Oui | Oui |
| Back stack | Explicite `NavBackStack<NavKey>` en `State` | Opaque (framework-managed) | Bon | Excellent |
| M3 Adaptive | Intégration native (`ListDetailPaneScaffold` proprement binding) | Bricolage | Manuel | Manuel |
| Shared Elements | Compatible avec `SharedTransitionScope` côté Compose ; pattern non encore exploité dans Redface 2 (Phase 5+) | Limité | Manuel | Manuel |
| Stabilité | **1.1.0 stable** (08/04/2026) | Mature | Stable | Stable |
| Courbe | Modérée, API plus simple qu'avant | Modérée | Raide | Raide |
| KMP | Runtime KMP ; UI Android-first | Non | Oui | Oui |

**Compose Navigation 3 gagne** pour Redface 2 :
- **Compose-first** : cohérent avec 100% Compose ; le back stack est du state observable normal, on peut le persist/restaurer trivialement
- **API stable simple** : `NavDisplay(backStack, onBack, entryDecorators, entryProvider { entry<…> })` couvre déjà single-pane + predictive back + lifecycle, sans DSL graph à apprendre
- **Plusieurs back stacks indépendants** : un par onglet de bottom nav (`rememberNavBackStack`), commutés via `NavigationSuiteScaffold` ; chaque onglet conserve son historique de navigation
- **M3 Adaptive** : `ListDetailPaneScaffold` (essentiel pour drapeaux/topic en tablette) se branche directement sur le même back stack que single-pane
- **Type safety** : les routes implémentent un sealed interface `RedfaceNavKey : NavKey` `@Serializable`, donc le back stack reste typé et sérialisable
- **Deep linking** : HFR ayant des fragments URI non supportés (`#t{numreponse}`) de toute façon, on parse la `Uri` entrante dans `RedfaceApp`, on identifie l'onglet cible, et on **réinitialise** le back stack de cet onglet via `resetStack(root, route)` pour que le retour ramène à la racine de l'onglet — voir `navigation.md` pour le code exact

Voir `docs/specs/navigation.md` pour les exemples concrets (`NavDisplay`, `entryProvider`, deep linking + `resetStack`, predictive back) et [ADR-008]({{ site.baseurl }}/adr/008-compose-navigation-3) pour la décision.

### Hilt plutôt que Koin

| | Hilt | Koin |
|---|---|---|
| Validation | **Compilation** (erreurs avant le runtime) | Runtime (crash en prod) |
| Build time | Bon avec KSP (plus de KAPT) | Léger |
| Integration Android | ViewModel, WorkManager, Navigation — tout cable | Manuel |
| Contributeurs | Standard reconnu, doc Google | Moins répandu |
| Cold start | Aucun overhead runtime | ~200ms sur grosse app |

Hilt avec KSP (pas KAPT) résout le problème historique de build time. La sécurité à la compilation et l'intégration native avec Jetpack font la différence pour un projet open-source.

Le version catalog épingle **Hilt 2.60.1** (état au 2 septembre 2026, avec Kotlin 2.4.10 et AGP 9.3.1) ; `gradle/libs.versions.toml` fait foi pour la version exacte.

**Note** : Koin a évolué significativement. Le [compiler plugin K2](https://insert-koin.io/docs/reference/koin-annotations/start) (1.0.0-RC1) permet la génération du graphe de DI à la compilation, éliminant le risque de crash runtime. Koin est également KMP-natif. Si le projet évolue vers KMP, Koin deviendra le choix naturel. Hilt reste le choix pour la v1 Android-only grâce à son intégration Jetpack et sa base de contributeurs plus large.

### Perspectives KMP

La stack actuelle est Android-only. Cependant, l'architecture est conçue pour faciliter une migration KMP future :

- `:core:model` et `:core:domain` sont purs Kotlin/JVM, sans dépendance Android
- `:core:parser` utilise Jsoup (JVM-only), mais [Ksoup](https://github.com/fleeksoft/ksoup) (v0.2.6, API compatible Jsoup, KMP-natif) est une alternative crédible à valider
- Le passage KMP serait un refactor de dépendances, pas une réécriture

La décision KMP est reportée post-v1, confirmée par les retours communautaires (Corran Horn, ezzz).

### OkHttp 5 direct (sans Retrofit)

Choix contre-intuitif. Retrofit est le standard Android pour le réseau. Mais Retrofit ajoute de la valeur quand on consomme une **API REST structurée** avec des endpoints types **et nombreux**.

HFR expose une API REST JSON partielle (`/webservices/rest_api.php`) découverte 2026-05-01 et formalisée par [ADR-003]({{ site.baseurl }}/adr/003-api-rest-hfr-hybride). Avec **6 endpoints** REST consommés en v1 + le scraping HTML pour le reste, Retrofit reste injustifié : générer 6 interfaces qui retournent `JsonElement` ou `ResponseBody` n'apporte rien face à OkHttp + `kotlinx.serialization` direct.

Le code Redface 2 fait donc du **scraping HTML** sur les domaines HTML-only **et** du **REST JSON minimal** sur les domaines browsing :
- `GET /forum1.php?cat=13&post=12345&page=3` → HTML brut à parser
- `POST /bddpost.php` → formulaire avec champs cachés

Avec Retrofit, on définirait des interfaces qui retournent `ResponseBody`... pour ensuite parser le HTML manuellement. Autant utiliser OkHttp directement avec une couche d'abstraction propre.

```kotlin
// Ce qu'on ferait avec Retrofit (inutilement verbeux)
@GET("forum1.php")
suspend fun getTopicPage(
    @Query("cat") cat: Int,
    @Query("post") post: Int,
    @Query("page") page: Int,
): ResponseBody  // ... puis parser le HTML

// Ce qu'on fait avec OkHttp (direct)
suspend fun getTopicPage(cat: Int, post: Int, page: Int): Document {
    val url = baseUrl.newBuilder()
        .addPathSegment("forum1.php")
        .addQueryParameter("cat", cat.toString())
        .addQueryParameter("post", post.toString())
        .addQueryParameter("page", page.toString())
        .build()
    return client.newCall(Request.Builder().url(url).build())
        .await()
        .use { Jsoup.parse(it.body.string()) }
}
```

OkHttp fournit aussi le **CookieJar** pour la gestion de session HFR — essentiel pour l'authentification.

**Version retenue (04/2026)** : **OkHttp 5.3+** — stable depuis 07/2025, avec des gains concrets vs 4.x : Happy Eyeballs (dual-stack IPv4/IPv6), DoH opt-in, `callTimeout()` via `kotlin.time.Duration`, `mockwebserver3` aligné avec le test runner. KMP reste reporté post-v1 ([#2](https://github.com/ForumHFR/redface2/issues/2)) pour des raisons de scope ; ce report n'est pas lié à une incompatibilité d'OkHttp 5, publié comme projet Kotlin Multiplatform. API Interceptor/CookieJar API-compatible avec 4.x — pas de dette de migration à prévoir puisqu'on démarre neuf. Décision formalisée dans [ADR-009]({{ site.baseurl }}/adr/009-okhttp-5-3-plus).

### Jsoup

Standard incontesté pour le parsing HTML sur la JVM. CSS selectors, manipulation DOM, robuste face au HTML malformed (et celui de HFR l'est).

```kotlin
// Extraire les posts d'une page HFR
val posts = document.select("table.messagetable").map { table ->
    Post(
        author = table.select(".s2 b").text(),
        content = table.select("div[id^=para]").html(),
        date = table.select(".toolbar .s2").last()?.text() ?: "",
    )
}
```

### Room

Base de données locale pour le cache et le stockage persistant :
- **Cache des topics** : relecture instantanée sans réseau
- **MPStorage** : cache locale des données synchronisées via le MP de stockage HFR (drapeaux MultiMP, bookmarks)
- **Bookmarks** : signets locaux sur des posts
- **Préférences** : réglages utilisateur

Room s'intègre nativement avec **Flow** pour des données réactives :

```kotlin
@Query("SELECT * FROM flagged_topics ORDER BY last_date DESC")
fun observeFlags(): Flow<List<FlagEntity>>
```

### Coil

Chargeur d'images conçu pour Compose et les coroutines. Plus léger et plus idiomatique que Glide pour un projet Kotlin-first.

Utilisé pour :
- Avatars des utilisateurs
- Images dans les posts
- **Smileys HFR** (cache agressif, ils ne changent jamais)
- Previews d'images en plein écran

### minSdk 29 (Android 10)

Analyse détaillée dans [l'issue #241 de Redface v1](https://github.com/ForumHFR/Redface/issues/241).

Pourquoi 29 et pas moins :
- **Scoped Storage** disponible (opt-in) — pas besoin de permission stockage
- **TLS 1.3 garanti** — sécurité réseau sans configuration
- **Dark thème natif** — `isSystemInDarkTheme()` fonctionne
- **Supprime multidex** — build plus simple
- **Biometric API** — pour sécuriser le login HFR

Pourquoi pas 31+ :
- 29 couvre **~88–90% des appareils actifs** en 2026 (source : [Android distribution dashboard](https://developer.android.com/about/dashboards), [apilevels.com](https://apilevels.com/))
- Pas de gain majeur entre 29 et 31 pour notre use case
- Monter à 31+ exclurait encore 8–10% d'appareils sans bénéfice technique tangible

---

## Objectifs de performance

| Métrique | Cible |
|----------|-------|
| Cold start | < 1.5s |
| Scroll FPS | 60fps constant (120fps sur appareils compatibles) |
| Chargement topic (cache) | < 100ms |
| Chargement topic (réseau) | < 2s |
| Taille APK | < 15MB |
| Mémoire max | < 200MB |

### Stratégie mémoire

Pour tenir les objectifs mémoire, en particulier sur les appareils bas de gamme :

- **Coil** : `ImageLoader` singleton applicatif avec les budgets mémoire/disque par défaut de Coil ; il ajoute le client HTTP anonyme et les décodeurs GIF/SVG, sans budget custom fictif
- **LazyColumn** : `key(post.numreponse)` et `contentType` sur chaque item pour optimiser le recyclage Compose
- **Cache Room** : LRU sur les pages de topic — max 50 pages en cache, éviction par date d'accès
- **Images dans les posts** : décodage borné à 2048 px dans la liste ; pleine résolution uniquement
  dans le viewer plein écran, où Telephoto sous-échantillonne les grands bitmaps publics. La
  miniature déjà rendue sert de placeholder via sa clé de cache mémoire. Telephoto 0.19 transformant
  en interne une politique disque `DISABLED` en `WRITE_ONLY` pour obtenir ses tuiles, le viewer MP
  utilise son moteur de gestes autour du painter Coil mémoire-only, sans sous-échantillonnage, afin
  de conserver l'invariant « aucun média privé sur disque ».

Profiling en debug avec **LeakCanary** et **StrictMode**. Optimisation du cold start avec **Baseline Profiles**.
