---
layout: default
title: Release et publication Play Console
parent: Guides
nav_order: 5
---

# Release et publication Play Console

Comment construire les artefacts signés et les publier sur le bon canal depuis GitHub Actions. **Depuis #304, un seul déclencheur : `workflow_dispatch` avec un input `channel` (`beta` | `dev`).** Plus de GitHub Release à publier à la main. Deux modèles de distribution distincts car **Play et F-Droid sont des stores indépendants** (artefacts séparés) :

- **Play** : **une seule app** (`fr.forumhfr.redface2`, un seul applicationId), distribuée via **tracks**. Le **label du lanceur** change par build (`-PappLabel`), pas l'applicationId.
- **F-Droid** : **un applicationId par canal** (`.beta`/`.dev`) → des **apps distinctes coexistantes** (F-Droid indexe par package, pas de tracks).

| Input `channel` | Play | F-Droid |
|---|---|---|
| **`beta`** | `fr.forumhfr.redface2`, label « Redface 2 β », track **open testing** | package `fr.forumhfr.redface2.beta` (« Redface 2 β ») |
| **`dev`** | `fr.forumhfr.redface2`, label « Redface 2 dev », track **internal testing** | package `fr.forumhfr.redface2.dev` (« Redface 2 dev ») |

Le canal **prod/stable** est **mis de côté pour l'instant** (#302/#304) : il n'est plus câblé dans le workflow. Sa conception (gate d'approbation `production` + track production) reste récupérable dans l'historique git.

**Chaque dispatch crée lui-même une Release pre-release `app-v<N>`** portant les artefacts signés (AAB Play + APK F-Droid du canal), pour que le publisher F-Droid ait une source. Comme le workflow n'a plus de trigger `on: release`, cette Release auto-créée ne re-déclenche rien.

### versionCode — registre canonique partagé (le cœur du modèle)

Le `versionCode` est un **compteur unique, monotone, partagé par beta ET dev** : l'ensemble des tags git **`app-v<N>`** EST le registre. À chaque ship, la CD calcule :

```
versionCode = max( plus grand tag app-v<N> , plancher versionCode de build.gradle.kts ) + 1
```

Conséquences :
- **Aucun bump manuel** : un dispatch beta ou dev alloue automatiquement le code suivant et tague `app-v<N>`.
- **Pas d'inversion beta↔dev** : les deux canaux tirent du **même** registre, donc la suite est globalement croissante quel que soit l'ordre des ships. (Play partage le namespace `versionCode` entre tracks d'une même app → c'est exactement ce qu'il faut.)
- **Plancher de sécurité** : le `versionCode` de `app/build.gradle.kts` sert de borne basse — si le fetch des tags échouait, on n'émet jamais un code inférieur au dernier shippé (qui ferait rejeter Play / bloquer F-Droid).
- Le `versionName` (`app/build.gradle.kts`) reste la version « marketing » humaine, **découplée** du `versionCode`.

Workflow source : [`.github/workflows/release.yml`](https://github.com/ForumHFR/redface2/blob/main/.github/workflows/release.yml).

## Conventions

- **Tag = registre** : chaque ship (beta ou dev) crée un tag `app-v<versionCode>` (ex: `app-v73`). Cet ensemble de tags est la source canonique du compteur. (Les `v0.x.0` du site/specs et les anciens `app-dev-v*` ne matchent pas `^app-v[0-9]+$` et sont ignorés du calcul.)
- **Routing (`resolve-target`)** : `channel=beta` → Play track `beta` + F-Droid `.beta` ; `channel=dev` → Play track `internal` + F-Droid `.dev`. Le **label** (`-PappLabel`) et le **versionCode** (`-PversionCodeOverride`, calculé depuis le registre) sont injectés au build des deux artefacts ; un **check CI** (`aapt2 dump badging`) vérifie package + label + **versionCode** de chaque APK avant publication.
- **Sérialisation** : le `concurrency: group: release` (sans `cancel-in-progress`) sérialise les runs pour que deux dispatches n'allouent jamais le même code.

### Garde Hilt des artefacts (#1581)

La garde tourne deux fois. Dans la CI d'abord : sur les PR qui déclenchent la
matrice `verify` et à chaque push sur `dev` ou `main`, l'entrée `assemble` de
`ci.yml` contrôle l'unique APK `prodDebug` dès la fin de `:app:assembleProdDebug`.
Au release ensuite, où elle reste nécessaire : `release.yml` construit d'autres
variantes, sans cache de build Gradle (`--no-build-cache`).

En CI, les sorties KSP des modules inchangés viennent du cache, et la perte vue
avec KSP 2.3.13 était intermittente. Un vert ne suffit donc pas à valider une
montée de KSP. Un rouge « absent du DEX » ne se relance pas à l'aveugle ; s'il
vient d'un push sur `dev` ou `main`, purger d'abord le cache Gradle d'Actions,
qui a pu garder la sortie incomplète.

Après le build signé et avant le staging ou toute publication (GitHub, Play, F-Droid),
`release.yml` exécute `scripts/release/verify-hilt-artifact.sh` sur tous les APK F-Droid
du canal et, si Play est activé, tous les APK et AAB prod. Un artefact manquant,
illisible ou dépourvu d'au moins un marqueur attendu arrête le job avant tout upload.

La garde lit `classes*.dex` dans les APK et `base/dex/classes*.dex` dans les AAB.
Les projets sont dérivés des `include(...)` littéraux de `settings.gradle(.kts)`,
hors commentaires. La garde applique une **liste fermée de noms exacts** aux
dossiers `src/<set>/` de chaque projet inclus :

- Dans `main`, les sources `.kt` et `.java` contribuent si elles déclarent
  `@HiltViewModel`, `@AndroidEntryPoint`, `@HiltAndroidApp` ou `@Module` accompagné
  de `@InstallIn` sur la même déclaration, hors commentaires et littéraux.
- `test`, `androidTest`, `testFixtures`, `debug` : ignorés pour l'analyse Hilt,
  mais soumis au refus des liens symboliques ci-dessous. Une contribution propre
  à `src/debug` peut donc manquer dans `prodDebug` sans faire échouer la garde.
- Tout autre dossier (`release`, `prod`, `prodDebug`, `internalDebug`,
  `screenshotTest`, `devRelease`, nom inconnu…) échoue, même vide ou sans Hilt :
  `::error::Hilt: source set <module>/src/<set> non supporté par la garde`.

**Justification des exclusions :** le contrôle des noms dans AGP **9.5.0**, vérifié
dans son JAR par l'orchestrateur de cette garde, interdit qu'un flavor porte le
nom d'un build type (« ProductFlavor names cannot collide with BuildType names »)
et interdit les préfixes `test` et `androidTest` (« … names cannot start with '%2$s' »).
`debug` exact désigne donc le build type debug, pas un flavor ; la release du
projet compile des variantes `<flavor>Release`. L'APK `prodDebug` de la CI, lui,
compile `src/debug`, que la garde ne lit pas. Les trois noms de test retenus
désignent des source sets de test. Ces garanties ne couvrent pas un suffixe
`Debug` : un flavor `internalDebug` peut participer à `internalDebugRelease`.
Aucun préfixe ni suffixe ne suffit à élargir la liste fermée.

La configuration inspectée comprend exclusivement :

- `settings.gradle` et `settings.gradle.kts` de la racine ;
- `build.gradle` et `build.gradle.kts` de la racine et de chaque projet inclus ;
- `build-logic/settings.gradle(.kts)` et `build-logic/build.gradle(.kts)` ;
- les fichiers `.kt`, `.kts` et `.java` de `build-logic/src/main/**`.

La liste des **fichiers Gradle est fermée** : tout autre fichier `*.gradle` ou
`*.gradle.kts`, même non chargé, échoue avec « fichier Gradle non couvert par la
garde ». Cela couvre aussi les builds de projets non inclus et les scripts placés
sous `build-logic/src/`. Un dossier `buildSrc/` à la racine est refusé, même vide.
Le dépôt actuel contient 22 fichiers Gradle, tous dans la liste couverte.

Dans un checkout Git, l'inventaire utilise `git ls-files` : fichiers suivis et
fichiers non suivis non ignorés. Les caches locaux ignorés ne participent donc
pas au contrôle. Sans Git, `find` parcourt le dépôt en excluant les dossiers
`.git`, `build`, `.gradle`, `.gradle-user`, `.gradle-tmp` et `.kotlin`, à toute
profondeur ; ces mêmes dossiers sont exclus de l'inventaire Git. Ce repli permet
de contrôler un export sans supposer que ses autres scripts seraient inoffensifs.

Tout lien symbolique, fichier ou dossier, relatif ou absolu, cassé ou non, est
refusé dans les arbres `src/` des projets inclus, dans `build-logic/src/main/`
et sur les chemins des fichiers de l'inventaire Gradle. Ce contrôle couvre aussi
les dossiers parents de ces chemins, notamment le module et son dossier `src`.
Le diagnostic est `::error::Hilt: <chemin relatif> : lien symbolique non supporté
par la garde` ; les liens ne sont pas suivis.

Hors fichiers Gradle soumis à cet inventaire, les autres source sets de
`build-logic`, dont `src/test` et `src/roborazziTest`, ne sont pas lus. Les sources
des projets non inclus ne participent pas à la dérivation.

Hors commentaires et chaînes, tout identifiant exact parmi `sourceSets`,
`getSourceSets`, `srcDir`, `srcDirs`, `setSrcDirs`, `getSrcDirs`, `setRoot`, `root`,
`directories`, `getDirectories`, `sources`, `getSources`, `addSource`,
`addStaticSourceDirectory`, `addGeneratedSourceDirectory`, `from`, `includeBuild`
et `buildSrc` échoue avec
« configuration de sources non supportée par la garde ». Dans les seuls fichiers
`settings.gradle(.kts)`, ce refus couvre aussi `projectDir`, `setProjectDir` et
`buildFileName`. La garde ne résout ni récepteur implicite, ni sélecteur, ni
variante Gradle.

Une **liste blanche explicite** dans le bloc `BEGIN` du script autorise seulement
ces cinq couples (chemin relatif, ligne exacte après suppression des blancs de
début et de fin) :

| Fichier | Ligne autorisée |
|---|---|
| `core/database/build.gradle.kts` | `sourceSets {` |
| `core/database/build.gradle.kts` | `assets.directories.add("$projectDir/schemas")` |
| `build-logic/src/main/kotlin/fr/forumhfr/redface2/buildlogic/RedfaceAndroidRoborazziConventionPlugin.kt` | `sourceSets.getByName("test").kotlin.directories +=` |
| `build-logic/settings.gradle.kts` | `from(files("../gradle/libs.versions.toml"))` |
| `settings.gradle.kts` | `includeBuild("build-logic")` |

Les deux premières lignes exposent les schémas Room aux tests ; la troisième
ajoute le helper Roborazzi au source set `test`. Les deux dernières chargent le
catalogue de versions et l'unique build inclus, dont la configuration est inspectée.
Les autres chargements (`apply(from = …)`, `apply { from(…) }`, `apply from: …`,
autre `includeBuild`) sont refusés. Une ligne modifiée, un commentaire
ajouté à cette ligne ou la même ligne dans un autre fichier ne bénéficie pas de
l'exception. Les lignes de continuation sont inspectées comme les autres lignes.

Pour étendre les listes, un humain doit vérifier la configuration réelle et sa
portée en release, modifier explicitement la liste concernée dans le script et
ajouter des régressions : cas autorisé, ligne ou nom modifié, même ligne dans un
autre fichier, archive synthétique sans le marqueur d'une contribution cachée.
Un faux rouge sur une configuration nouvelle est accepté ; la garde ne devine
pas qu'elle serait sans effet.

- Pour **chaque classe `@HiltViewModel`**, y compris dans `app`, la garde exige les
  octets du descripteur
  `Lhilt_aggregated_deps/_<package_avec_des_underscores>_<Classe>_HiltModules_KeyModule;`.
  Le package et le nom de classe sont lus dans les sources, après l'annotation.
- Pour un **module contributeur sans ViewModel**, elle exige au moins un descripteur
  commençant par `Lhilt_aggregated_deps/_<package_commun_avec_des_underscores>_`.
  Ce package commun est dérivé des déclarations `package` de ses sources, jamais
  de son chemin Gradle.
- Pour **chaque classe `@HiltAndroidApp`**, elle exige aussi `Hilt_<Classe>`
  (actuellement `Hilt_RedfaceApplication`).

Dans `main`, les annotations simples (nom court ou qualifié)
doivent viser une déclaration nommée au premier niveau du fichier. Les formes
Kotlin `internal class`, Java `public final class`, les arguments d'annotations
multilignes et les annotations intermédiaires sont reconnus. `@Module` et
`@InstallIn` peuvent précéder un `object`, une `class` ou une `interface` ; les
trois autres annotations exigent une `class`. La cible est la première déclaration
qui suit, même si plusieurs déclarations partagent une ligne ; seuls les
modificateurs reconnus et les autres annotations simples peuvent s'intercaler.

Le lexer retire les chaînes avec échappements, les chaînes Kotlin triples
multilignes (y compris leurs interpolations), les caractères, les commentaires
`//` et les commentaires `/* … */` (imbriqués en Kotlin uniquement ; en Java,
fermeture au premier `*/`). Le contenu des chaînes est conservé uniquement
pour lire les `include(...)` littéraux des settings racine.
Dans `main`, après analyse, chaque token `HiltViewModel`, `AndroidEntryPoint`, `HiltAndroidApp`
et `InstallIn` hors imports et littéraux/commentaires doit correspondre à une
contribution retenue. Les occurrences non appariées sont toutes signalées.

Les annotations Hilt groupées (`@[HiltViewModel …]`), les cibles Hilt imbriquées
(Kotlin ou Java), les alias d'import Hilt et les syntaxes non reconnues échouent
avec `::error::`, le fichier, la ligne et « forme non supportée ». La garde ne
déduit aucun nom de marqueur pour les classes imbriquées. Les noms de cibles
doivent être des identifiants ASCII simples ; les échappements Unicode et les
blocs texte Java sont refusés. Un humain doit réécrire la déclaration dans une
forme reconnue ou étendre le parseur et ses régressions ; la CI de la PR reste
rouge d'ici là.

**Hypothèse : DEX non minifié et non obfusqué.** La convention
`RedfaceConventionPlugins.kt` impose `isMinifyEnabled = false` en release.
Le projet n'active pas la minification en debug. Les fixtures
release v371 à v377 ne sont pas minifiées. Si la minification est activée, cette
garde devra être revue : revérifier la conservation des noms et des marqueurs dans
les APK et AAB finaux, puis rejouer les cas sains et les pertes totales et partielles.

**Limites :** la recherche porte sur des octets dans les DEX, sans vérifier les
définitions de classes ni leur intégration au graphe de composants généré. Les
autres liaisons `@Module` ne sont pas contrôlées individuellement ; une perte partielle
de ces liaisons peut donc passer. La lecture statique n'est pas un parseur Kotlin
ou Java complet. Les remappages explicites de projets dans les settings inspectés
sont refusés par les tokens ci-dessus.
Les init scripts Gradle (`init.gradle`, option `-I`, `~/.gradle/init.d`) restent
hors de portée, tout comme l'ajout de sources dans une convention par une API
de tâche non listée (par exemple `KotlinCompile.source(…)`). Ces chemins doivent
être couverts par la garde et ses régressions avant toute adoption dans le projet.
Les plugins tiers publiés (leur code n'est pas inspecté) et les sources générées
pendant le build restent hors de portée. Une source ajoutée par un de ces plugins
sans configuration de répertoire visible dans les fichiers inspectés peut donc
échapper à la dérivation ; cette lecture statique ne garantit pas sa couverture.
Utiliser un checkout correspondant au binaire.

Depuis un checkout du code correspondant au binaire, contrôle manuel sans Gradle
(Bash, `unzip`, `grep`, `find` et outils standard de l'image Android SDK du job) :

```bash
bash scripts/release/verify-hilt-artifact.sh /chemin/redface2.apk
# Plusieurs APK/AAB peuvent être passés à la même commande.

# Dérivation seule, sans APK/AAB (chemin du dépôt facultatif).
bash scripts/release/verify-hilt-artifact.sh --list-expected

# Régressions : dépôts et archives synthétiques dans mktemp -d, sans Gradle.
# Le test requiert aussi zip ; aucun APK réel n'est construit.
bash scripts/release/verify-hilt-artifact.test.sh
```

Le test compare les listes complètes et les diagnostics localisés, puis rejoue
les contournements avec des archives synthétiques sans le marqueur caché. Des
APK et AAB factices dont la dérivation est reconnue vérifient aussi le contrôle
DEX : perte d'un ViewModel parmi deux, préfixe d'un module sans ViewModel,
`Hilt_<Application>` manquant, et archive complète acceptée. Le test
s'arrête au premier écart et n'est pas branché dans un workflow.

### Compatibilité Room et rollback

Depuis le schéma Room **17**, `redface.db` contient les tables du substrat de cache des conversations
privées. Les migrations du projet sont uniquement ascendantes et aucun fallback destructif n'est
configuré : dès qu'un binaire 17 a ouvert la base, un ancien binaire limité au schéma 16 **ne peut
plus la rouvrir**.

Conséquence de publication : ne jamais publier directement un APK/AAB construit depuis un commit
antérieur au schéma 17 sur un track ayant déjà reçu ce schéma. Préparer un rollback compatible en
avant, puis le publier avec un nouveau `versionCode`, selon l'une de ces deux voies :

- rester en schéma 17 et conserver les deux entités MP, la préférence, le verrou commun aux accès et
  purges, la réconciliation au démarrage et la migration correspondante, même si l'UI est retirée ;
- passer en schéma 18 ou supérieur avec une migration ascendante explicite supprimant les deux tables,
  exporter et commiter le nouveau schéma, puis conserver la chaîne complète `16 → 17 → 18`.

Conserver seulement les entités sans les chemins de purge n'est pas un rollback valide après
activation : du contenu privé pourrait alors rester indéfiniment dans la base.

Le contenu supprimé par purge ou éviction peut rester dans les pages libres SQLite ou dans le WAL :
`DELETE` n'est pas un effacement physique. Le substrat reste inaccessible depuis l'UI tant que
l'arbitrage sécurité n'a pas retenu et documenté soit `PRAGMA secure_delete=ON` sur `redface.db`, soit
l'acceptation explicite de cette rémanence dans le modèle de menace. `allowBackup=false` et
`fullBackupContent=false` empêchent toutefois la base d'entrer dans les sauvegardes cloud Android.

## Pré-requis (à faire une fois)

### 1. Service account Play Console (côté GCP IAM + Play Console)

Le seul flux supporté en 2026 par Google pour les uploads CI est via **GCP IAM**. Il n'y a plus de "service account natif Play Console".

1. Créer un projet GCP dédié au repo (ou réutiliser celui du compte développeur Play).
2. **GCP Console → IAM → Service accounts** → créer `redface2-play-publisher`. Aucun rôle GCP n'est nécessaire — la création du compte de service suffit. Les droits applicatifs (publication AAB, gestion tracks) sont accordés exclusivement côté Play Console à l'étape 1.5. Le rôle GCP `Service Account User` n'est utile **que si** d'autres principals doivent impersonner ce SA via la CLI `gcloud` ; pour un upload CI direct depuis GitHub Actions avec la clé JSON, on peut le laisser vide.
3. Onglet **Keys → Add Key → JSON** → télécharger le fichier `redface2-play-publisher.json`. **Ne le commit nulle part.**
4. **Play Console → Settings → Developer API → API access** → **Link existing project** (le projet GCP de l'étape 1) → **Grant access** au service account.
5. Permissions Play Console — à accorder sur l'app **`fr.forumhfr.redface2`** (un seul applicationId, tous les tracks sont dessus) :
   - `View app information`
   - `Manage testing track and edit drafts`
   - `Manage testing track releases` (couvre `internal` + `beta` = open testing)
   - `Release apps to production` (pour le track production)

Référence Google : [Use the Play Developer API with a service account](https://developers.google.com/android-publisher/getting_started).

### 2. Premier upload manuel (obligatoire, une fois)

Play Console exige **un premier AAB uploadé manuellement** sur l'app avant que l'API service account puisse pousser (sinon l'API répond `Package not found` — l'applicationId n'est fixé qu'au premier upload). Comme on n'a **qu'une seule app**, c'est à faire **une seule fois** (déjà fait historiquement : l'app `fr.forumhfr.redface2` a reçu les builds alpha v14…v71). Pour mémoire, l'AAB prod se génère localement (keystore sous `.gradle-user/signing/`, gitignored) :

```bash
./scripts/docker-dev.sh ./gradlew :app:bundleProdRelease \
  --init-script .gradle-user/signing/signing.init.gradle
# AAB : app/build/outputs/bundle/prodRelease/*.aab
```

Puis Play Console : **App → Test → \<track\> → Create new release** → upload manuel. Ensuite la CD prend le relais sur tous les tracks.

### 3. Secrets GitHub Actions

À provisionner dans **Settings → Secrets and variables → Actions** du repo `ForumHFR/redface2` :

| Secret | Source / valeur |
|---|---|
| `UPLOAD_KEYSTORE_BASE64` | depuis le repo cloné : `base64 -w0 .gradle-user/signing/upload.jks` puis copier le contenu (sans retours à la ligne) |
| `UPLOAD_KEYSTORE_PASSWORD` | mot de passe du keystore configuré localement |
| `UPLOAD_KEY_ALIAS` | alias de la clé dans le keystore (`upload` par défaut) |
| `UPLOAD_KEY_PASSWORD` | mot de passe de la clé (souvent identique à celui du keystore) |
| `PLAY_SERVICE_ACCOUNT_JSON` | contenu intégral du fichier JSON téléchargé à l'étape 1.3 |

Le keystore (`.jks`) et son init-script Gradle vivent sous `.gradle-user/signing/`, **gitignored par construction** (cf. `.gitignore`). Ce dossier n'est pas versionné — chaque maintainer doit le posséder localement ou l'obtenir hors-repo (canal sécurisé).

Le workflow refuse de tourner si `UPLOAD_KEYSTORE_BASE64` est manquant (un build non signé n'a pas de sens pour la CD). En revanche `PLAY_SERVICE_ACCOUNT_JSON` peut être absent : la CD construira et signera l'AAB, l'attachera comme artefact GitHub, et **skippera l'upload Play** avec un warning. Pratique pour valider le workflow avant que la partie Play Console soit prête.

## Flux beta — open testing (public)

**GitHub → Actions → Release → Run workflow → `channel = beta`** (ou `gh workflow run release.yml -f channel=beta`). La CD :

- alloue le `versionCode` depuis le registre de tags (`max(app-v*, plancher)+1`) ;
- build `:app:bundleProdRelease -PappLabel="Redface 2 β" -PversionCodeOverride=<N>` (Play, base appId, label β) + `:app:assembleBetaRelease -PversionCodeOverride=<N>` (F-Droid, `fr.forumhfr.redface2.beta`) ;
- upload Play sur le **track `beta` (open testing)** en `completed` ;
- crée la Release pre-release `app-v<N>` avec AAB+APK Play **et** l'APK F-Droid `.beta` ;
- notifie F-Droid (package `.beta`).

Plus besoin de bumper `versionCode` à la main ni de publier une Release : le dispatch fait tout.

> ⚠️ **Toujours bumper `versionName` avant un ship beta (ou prod).** F-Droid affiche les versions par `versionName` (pas `versionCode`) : deux builds beta au même `versionName` apparaissent comme deux entrées « X.Y.Z » identiques (c'est arrivé avec `app-v84`/`app-v85`, tous deux `0.5.0`). Bumper `versionName` dans `app/build.gradle.kts` (patch au minimum) + ajouter l'entrée `app/CHANGELOG.md`, via PR, **avant** de dispatcher `channel=beta`. Un guard CI (`release.yml`, step « Guard — versionName must be bumped ») **refuse** un ship beta dont le `versionName` est identique à celui de la release beta précédente. Le canal `dev` est exempté : son flavor ajoute `versionNameSuffix = "-dev.<build>"` (le numéro injecté par `-PversionCodeOverride`), donc chaque build dev porte un versionName unique (ex. `0.10.0-dev.124`) — F-Droid `.dev` et le footer distinguent les builds sans bump manuel.

## Flux dev — Play internal + F-Droid `.dev` (rapide)

**GitHub → Actions → Release → Run workflow → `channel = dev`** (défaut ; ou `gh workflow run release.yml --ref dev -f channel=dev`). Identique au flux beta mais :

- Play : track **`internal`** au lieu de `beta`, label « Redface 2 dev ».
- F-Droid : `:app:assembleDevRelease` → package `fr.forumhfr.redface2.dev`.

Inputs : `channel` (`dev` par défaut) et `ref` (optionnel). **Pour `channel=dev`, le ref par défaut est désormais `dev`** (garde `resolve-target`), plus le ref courant ; un `ref` explicite ≠ `dev` est refusé. Pour `channel=beta`, le build vient de `main` (garde existante). Les artefacts sont aussi téléchargeables depuis le run Actions (30 j) pour le sideload.

> ✅ **`channel=dev` builde désormais `dev` par défaut** (garde `resolve-target`) : plus besoin de forcer `-f ref=dev`, et un `ref` explicite autre que `dev` est **refusé** — fini le piège `app-v105` (`channel=dev` depuis `main` buildait `main`). Commande : `gh workflow run release.yml -R ForumHFR/redface2 --ref dev -f channel=dev`. Vérifier le `headBranch` du run reste une bonne hygiène.

## Flux prod — production (différé)

**Mis de côté pour l'instant** (#302/#304). Le workflow ne propose plus que `beta`/`dev`. Pour rebrancher la production (gate d'approbation `production` + track `production` en `draft`), repartir de la conception conservée dans l'historique Git du workflow et consulter le draft archivé avec `git show 738c1ebe51613ca7ec4a923d81975a21524a9645:drafts/claude-cd-channels-labels-fdroid-design.md`.

## Bump de version : convention

Le `versionCode` est strictement croissant et **géré automatiquement** par le registre de tags `app-v<N>` (cf. § versionCode ci-dessus). Play Console rejette tout AAB dont le `versionCode` a déjà été uploadé (sur n'importe quel track) — le registre garantit qu'on n'en réutilise jamais un.

| Cas | Action |
|---|---|
| Ship beta ou dev | **rien à faire** côté `versionCode` : la CD alloue le suivant depuis le registre et tague `app-v<N>`. |
| Montée de version marketing (Phase N+1, milestone) | bumper le `versionName` dans `app/build.gradle.kts` + `app/CHANGELOG.md` via PR. Le `versionCode` reste piloté par le registre. |
| Plancher `versionCode` de `build.gradle.kts` | ne le baisser jamais ; il sert de borne basse de sécurité. Le bumper est inutile en régime normal (le registre est au-dessus). |

## Préparer une bêta : `dev` → `main` (séquence Git préalable)

> Le workflow `release.yml` reste la **source de vérité** du comportement ; cette section documente les **commandes sûres et les vérifications humaines** autour du dispatch, pas la logique du workflow.

Le step `resolve-target` **exige que `channel=beta` builde depuis `main`** (erreur sinon). Il faut donc d'abord amener le code de `dev` sur `main`, dans cet ordre :

1. **Bump `versionName` + entrée `app/CHANGELOG.md` sur `dev`** via PR (le guard CI refuse une bêta au même `versionName` que la précédente — cf. ⚠️ du § Flux beta).
2. **Sync `main` → `dev` d'abord** (merge, **pas** squash) pour récupérer d'éventuelles divergences de `main`. ⚠️ Piège vécu (0.10.0, PR #454) : `main` et `dev` avaient divergé (CHANGELOG + gradle) et la promotion a échoué tant que ce merge `main→dev` n'avait pas été fait. Le faire **avant** d'ouvrir la PR de promotion.
3. **PR `dev` → `main` en `--no-ff`** (pas de squash : on préserve l'historique des commits de `dev`). Le merge **`--admin`** est acceptable : `main` est protégée et, en mono-maintainer sous pseudonyme, il n'y a pas de 2ᵉ reviewer « sûr » (cf. règle de review d'`AGENTS.md`) — justifier l'`--admin` dans le message de merge.
4. **Dispatcher la bêta depuis `main`** : `gh workflow run release.yml -R ForumHFR/redface2 --ref main -f channel=beta -f ref=main`, puis **vérifier le `headBranch`** du run.
5. **Vérifier l'aval** : Play track `beta` « committed », notification F-Droid `.beta`, Release GitHub `app-v<N>`.

**Bêta cassée ?** Ne jamais réutiliser un `versionCode` (Play le rejette sur tous les tracks). Corriger sur `dev`, re-cut (étapes 1→5) : le registre alloue un `app-v<N+1>` et le `versionName` doit re-changer (guard).

> **Côté F-Droid** : le dépôt **séparé** `redface2-fdroid` a sa propre doc/outillage — notamment le pin `androguard==4.1.3` (`4.1.4` casse `fdroid update`). La référence vit dans ce dépôt, pas ici.

## Promotion entre tracks

Comme tout est l'app unique `fr.forumhfr.redface2`, **la promotion native Play fonctionne** entre ses tracks (internal → open testing → production). Le canal prod étant différé, en pré-1.0 on reste sur `internal` (dev) et `open testing` (beta), tous deux via dispatch.

- **Promote dans Play Console** (internal → open testing, ou open testing → production) reste possible *côté Play uniquement*, mais ⚠️ **bypasse l'automatisation** : **F-Droid n'est pas notifié** et la Release GitHub n'est pas mise à jour. À réserver à un cas Play urgent ; sinon re-dispatcher sur le bon canal garde Play + F-Droid + GitHub **alignés** (le binaire peut être identique — le registre alloue juste un nouveau `versionCode`).
- Le `workflow_dispatch` est désormais l'**unique** porte d'entrée de la CD (canal choisi par l'input `channel`).

## Pourquoi `r0adkll/upload-google-play` plutôt que `gradle-play-publisher`

[`gradle-play-publisher`](https://github.com/Triple-T/gradle-play-publisher) (GPP) a longtemps été l'option canonique pour intégrer la publication Play Console directement dans le build Gradle. La version `4.0.0` (janvier 2026) ajoute le support AGP 9 mais accumule des problèmes de compatibilité avec AGP 9.x plus récent ([issue #1185](https://github.com/Triple-T/gradle-play-publisher/issues/1185) closed not planned, projet déclaré en **maintenance mode** depuis avril 2026 — [issue #1188](https://github.com/Triple-T/gradle-play-publisher/issues/1188)). Sur le projet actuel (AGP 9.2.0 + Kotlin 2.3.21), appliquer GPP 4.0.0 lève `Could not create plugin of type 'PlayPublisherPlugin' > com/android/build/api/variant/ApplicationVariant`.

L'action [`r0adkll/upload-google-play`](https://github.com/r0adkll/upload-google-play) consomme directement l'AAB produit par `:app:bundleRelease` et parle à l'API Play Developer sans passer par un plugin Gradle. Elle ne dépend pas d'AGP, n'introduit aucune surface de friction sur les prochains bumps de stack, et garde Gradle focalisé sur ce qu'il fait bien (build + sign).

## Rotation du keystore

L'upload key (PKCS12 RSA 4096 stockée dans `upload.jks`) est ce que **nous** signons. Play Store re-signe avec la **App Signing key** côté Google, donc compromission de l'upload key ne casse pas les installs existants — il suffit de générer une nouvelle key et de la swapper dans Play Console + le secret `UPLOAD_KEYSTORE_BASE64`.

Procédure : voir [docs Play Console — Reset upload key](https://support.google.com/googleplay/android-developer/answer/9842756).

## Récupérer un AAB si l'upload Play Console échoue

Si l'étape `Publish to Play Console` du workflow échoue (auth Play, quota, track invalide…) **après** que la signature ait réussi, l'AAB et l'APK signés sont déjà stagés. Deux façons de les récupérer sans relancer le build :

1. **Workflow artefacts** : aller sur la page Actions → run en échec → en bas du job `build`, télécharger l'archive `redface2-<canal>-v<N>-<sha>` (rétention 30 jours). Chemin standard pour les deux canaux (beta/dev).
2. **GitHub Release** : le step `Create GitHub Release` crée la Release pre-release `app-v<N>` (`always()` + garde sur la signature) **même si l'upload Play a échoué** ensuite — les artefacts signés y sont attachés. Après avoir corrigé la cause (permissions Play, premier upload manuel du listing, etc.), l'upload manuel via la Play Console UI depuis l'AAB téléchargé évite de consommer un nouveau `versionCode`.

Si la signature elle-même échoue (`keytool -list` ou `jarsigner -verify`), aucun artefact n'est produit — refixer le secret keystore avant de retenter.

## Dépannage

| Symptôme | Cause probable | Fix |
|---|---|---|
| `versionCode XX has already been used` | Un build local/manuel a consommé un code hors registre, ou un tag `app-v<N>` a été supprimé | Vérifier le plus grand tag `app-v<N>` ; au besoin bumper le plancher `versionCode` de `app/build.gradle.kts` au-dessus du code consommé |
| `403 Service account does not have permission` | Permissions Play Console pas accordées | Refaire l'étape 1.5 du pré-requis |
| `INVALID_ARGUMENT: package fr.forumhfr.redface2 not found` | Premier upload manuel pas fait | Faire l'étape 2 du pré-requis |
| AAB non signé en sortie de CD | Secret `UPLOAD_KEYSTORE_BASE64` manquant ou corrompu | Re-provisionner avec `base64 -w0` (pas de retours à la ligne) |
| `keytool -list` échoue dans le job CI | Mauvais password ou base64 mangled | Vérifier `UPLOAD_KEYSTORE_PASSWORD` et regénérer le secret base64 |
| Upload Play KO mais AAB OK | Voir § « Récupérer un AAB si l'upload Play Console échoue » | Télécharger l'artefact GH Actions, finir l'upload depuis Play Console |

## Note sur la signing config locale

Le init-script Gradle `.gradle-user/signing/signing.init.gradle` (gitignored, hors arbre versionné) reste utilisable en local pour signer un AAB de test sans toucher aux secrets CI. Il ne s'active que quand on passe `--init-script` explicitement.

La CD, elle, lit les variables d'environnement `UPLOAD_KEYSTORE_PATH`, `UPLOAD_KEYSTORE_PASSWORD`, `UPLOAD_KEY_ALIAS`, `UPLOAD_KEY_PASSWORD` que le workflow remplit depuis les secrets GitHub. Ces variables sont prises en compte par `app/build.gradle.kts` qui pose alors un `signingConfigs.create("upload")` ad hoc — sans contaminer le flow dev local.
