---
title: Pattern MVI
parent: Spécifications
nav_order: 6
permalink: /specs/mvi
mermaid: true
---

# Pattern MVI
{: .fs-8 }

Model-View-Intent : le pattern d'architecture UI de Redface 2.
{: .fs-5 .fw-300 }

---

## Principe

MVI impose un **flux de données unidirectionnel** (UDF — Unidirectional Data Flow). L'utilisateur émet des Intents, le ViewModel produit un nouveau State, Compose dessine le State.

```mermaid
graph LR
    A["UI (Compose)"] -->|"Intent"| B["ViewModel"]
    B -->|"State"| A
    B -->|"Effect"| C["Navigation / Toast / ..."]
```

Trois concepts :

- **State** : l'état complet de l'écran. Immutable. Un seul objet `data class`.
- **Intent** : une action de l'utilisateur. `sealed interface`. Pur, sans logique.
- **Effect** : un événement one-shot (navigation, snackbar, vibration). Ne fait pas partie du state car il ne doit pas être rejoué à la recomposition.

### Note terminologique

Ce que ce document appelle "MVI" est techniquement du **MVVM + UDF** — le pattern recommandé par Google pour Compose. La distinction est principalement terminologique :

- **MVVM classique** : ViewModel expose des `LiveData`/`StateFlow`, la View observe. Le flux peut être bidirectionnel.
- **MVI / MVVM+UDF** : le flux est strictement unidirectionnel. Les actions passent par des Intents (ou Events), le ViewModel produit un nouveau State immutable. C'est ce que fait ce projet.

Le code est le même. On utilise le terme "MVI" dans ce projet par convention, mais un développeur habitué au MVVM Android retrouvera ses repères.

### Méthodologie MVI hybride

 Conformément à la [méthodologie triple-hybride]({{ site.baseurl }}/specs/methodology) (SDD + Prototype + TDD) :

- **Spec les contrats** (types `State`, `Intent`, `Effect`) — c'est le contrat public du ViewModel, utile pour le Screen et les tests. Ces types sont documentés ci-dessous pour chaque écran.
- **TDD les helpers purs** (`matchesFilter`, `comparatorFor`, mappers, reducers déterministes). Red → Green → Refactor, testables isolément.
- **Prototype le Screen Compose**. L'UI émerge du code, pas de la spec — l'exemple complet ci-dessous montre les *patterns* (`send(intent)`, `ObserveAsEvents`, `PullToRefreshBox`) mais la mise en page réelle est itérée à partir de la Phase 1.

Les exemples ViewModel ci-dessous sont **des squelettes illustratifs** — certains détails (timer 5 s, rollback, mutex) sont documentés parce qu'ils encodent des patterns non-triviaux, pas parce qu'ils sont figés dans la pierre.

---

## Écran Drapeaux (accueil)

> **Statut Phase 2 finish livré** : le `FlagsViewModel` réel expose plusieurs `StateFlow` séparés (auth, onglet courant `FlagTab`, liste de drapeaux du tab, `isRefreshing`, `removeFlagState`/`removeFlagEvent`) plutôt qu'un seul `FlagsState` agrégé. Onglets via `FlagTab` (Cyan/Red/Favorite + **Super**, placeholder « super favoris » sans backend, `flagType == null`). Le filtre « non-lus uniquement » est désormais **par type de drapeau** (#317, persisté en préférences, défaut type-aware : CYAN activé, RED/FAVORITE non) ; il se pilote par le **bottom sheet d'affichage** et, pour CYAN, par **re-tap de l'onglet** (raccourci « +lus » ; le `FilterChip` a été retiré). Le **retrait d'un drapeau** (#99, `delflag.php`, confirmation + pas d'undo optimiste) est livré. Le **pull-to-refresh** (`PullToRefreshBox` M3) a remplacé le bouton « Actualiser ». `logout()` ne vit plus ici (déplacé dans `AppAccountViewModel`, #198). Le squelette illustratif ci-dessous reflète la forme shippée.

### ViewModel — forme livrée

```kotlin
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FlagsViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val flagRepository: FlagRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private var observedPseudo: String? = null

    // Phase 2 finish — 4 onglets via FlagTab (Cyan/Red/Favorite/Super). FlagTab.flagType est
    // nullable : Super est un placeholder « super favoris à venir » sans backend (flagType == null
    // → aucun fetch). Les 3 autres mappent vers FlagType.
    private val _selectedTab = MutableStateFlow<FlagTab>(FlagTab.Cyan)
    val selectedTab: StateFlow<FlagTab> = _selectedTab.asStateFlow()

    // #317 — filtre « non-lus uniquement » par type de drapeau, persisté (DataStore) et résolu avec
    // un défaut type-aware (CYAN → true = sous-ensemble actionnable, RED/FAVORITE → false). Le toggle
    // est déclenché soit par le bottom sheet d'affichage, soit par un re-tap de l'onglet Cyan déjà
    // sélectionné (raccourci « +lus »). Aucun état en mémoire : la valeur vit dans les préférences.

    // Anchored over the existing list during the user-driven pull-to-refresh round-trip
    // (Material 3 PullToRefreshBox a remplacé le bouton « Actualiser »). Même pattern que ForumViewModel.
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    // #99 — retrait d'un drapeau : confirmation (RemoveFlagState Idle/Confirming/Removing) +
    // évènement one-shot (RemoveFlagEvent Success/Failure) consommé par l'écran pour un snackbar.
    val removeFlagState: StateFlow<RemoveFlagState> // = _removeFlagState.asStateFlow()
    val removeFlagEvent: StateFlow<RemoveFlagEvent?> // = _removeFlagEvent.asStateFlow()

    val authState: StateFlow<AuthState?> =
        authRepository.observeAuthState()
            .stateIn(viewModelScope, SharingStarted.Eagerly, initialValue = null)

    val flagsState: StateFlow<FlagsResult?> = authState
        .onEach(::clearFlagsCacheIfSessionChanged)
        .flatMapLatest { state ->
            when (state) {
                null, AuthState.Anonymous -> flowOf<FlagsResult?>(null)
                is AuthState.Authenticated -> selectedTab.flatMapLatest { tab ->
                    when (val type = tab.flagType) {
                        null -> flowOf<FlagsResult?>(null) // Super placeholder : pas de fetch
                        else -> combine(
                            flagRepository.observe(type),
                            userPreferencesRepository.observeFlagsViewSettings(type)
                                .map { it.unreadOnly }
                                .distinctUntilChanged(),
                        ) { result, unreadOnly -> filterUnreadOnly(result, unreadOnly) }
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialValue = null)

    // #317 — réglages d'affichage résolus pour l'onglet courant ; le re-tap y lit `unreadOnly`.
    // initialValue type-aware (CYAN → true) pour éviter un flash « +lus » au démarrage à froid.
    val flagsViewSettings: StateFlow<FlagsViewSettings> = selectedTab
        .flatMapLatest { tab ->
            tab.flagType?.let { userPreferencesRepository.observeFlagsViewSettings(it) }
                ?: flowOf(FlagsViewSettings())
        }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            FlagsViewSettings(unreadOnly = _selectedTab.value == FlagTab.Cyan),
        )

    // Re-tap Cyan déjà sélectionné → toggle du filtre via le setter (point de mutation unique).
    // NB prod : le VM réel lit un `cyanUnreadOnly` dédié (StateFlow CYAN-scopé, shim optimiste +
    // défaut eager `true`) plutôt que `flagsViewSettings.value`, pour éviter qu'un changement
    // d'onglet ou un double re-tap rapide ne lise une valeur en retard sur DataStore (cf. #309/#317).
    fun selectTab(tab: FlagTab) {
        if (tab == FlagTab.Cyan && _selectedTab.value == FlagTab.Cyan) {
            setFlagsUnreadOnly(!flagsViewSettings.value.unreadOnly)
            return
        }
        _selectedTab.value = tab
    }
    // Écrit la valeur per-type de l'onglet courant (toujours par type ; no-op sur Super).
    fun setFlagsUnreadOnly(enabled: Boolean) {
        val type = _selectedTab.value.flagType ?: return
        viewModelScope.launch { userPreferencesRepository.setFlagsUnreadOnlyForType(type, enabled) }
    }

    fun refresh() { // no-op sur Super (flagType == null)
        val type = _selectedTab.value.flagType ?: return
        viewModelScope.launch {
            _isRefreshing.value = true
            try { flagRepository.refresh(type) } finally { _isRefreshing.value = false }
        }
    }

    // requestRemoveFlag(flag) → Confirming ; confirmRemoveFlag() → Removing → flagRepository.removeFlag
    // → one-shot event ; consumeRemoveFlagEvent() après affichage du snackbar.
    // NB : logout() ne vit plus ici — déplacé dans AppAccountViewModel (#198, menu compte global).

    // #317 — filtre générique : ne garde que les sujets non lus quand `unreadOnly` est actif (tout
    // type ; CYAN l'active par défaut, RED/FAVORITE non — cf. défaut type-aware côté repository).
    private fun filterUnreadOnly(result: FlagsResult, unreadOnly: Boolean): FlagsResult {
        if (!unreadOnly) return result
        return when (result) {
            is FlagsResult.Success -> result.copy(flags = result.flags.filter { it.hasUnread })
            else -> result
        }
    }

    private fun clearFlagsCacheIfSessionChanged(state: AuthState?) {
        when (state) {
            null -> Unit
            AuthState.Anonymous -> {
                observedPseudo = null
                flagRepository.clearSessionCache()
            }
            is AuthState.Authenticated -> {
                if (observedPseudo != state.pseudo) {
                    flagRepository.clearSessionCache()
                }
                observedPseudo = state.pseudo
            }
        }
    }
}
```

> **Polish #154 → #198** — `MessagesRepository` n'est plus injectée dans `FlagsViewModel` : l'ancien `unreadMpCount` était surfacé dans le footer Drapeaux mais ce footer (pseudo, logout, version, signalement, Diagnostics) est passé par `MessagesScreen` (#154) avant d'être hoisté en Phase 2 finish (#198) dans le menu compte global (`RedfaceAccountMenu`, alimenté par `AppAccountViewModel`) accessible depuis chaque écran principal. Le compteur MP reviendra à côté de la liste réelle des MPs, pas en tant qu'overlay temporaire.

`FlagRepository` expose l’observation du cache et l’actualisation de l’inventaire (cf. `core/domain/.../FlagRepository.kt`).

```kotlin
interface FlagRepository {
    fun observe(type: FlagType): Flow<FlagsResult>
    fun observeCached(type: FlagType): Flow<FlagsResult>
    suspend fun refresh(type: FlagType): FlagsResult
    fun clearSessionCache()
}

sealed class FlagsResult {
    data object Loading : FlagsResult()
    data class Success(val flags: List<Flag>, val issue: FlagRefreshIssue? = null) : FlagsResult()
    data class Failure(val cause: Throwable) : FlagsResult()
}
```

`FlagRefreshIssue` (types définis dans `core/domain/.../FlagRepository.kt`) porte les catégories dont
le complément des épinglés manque et la pagination certainement tronquée (#984). Une collecte
d’inventaire remplace les partitions reçues et conserve les anciennes lignes des partitions en échec dans Room.
L'avertissement reste transitoire : le ViewModel expose un effet consommable vers le `SnackbarHost`,
avec « Réessayer » sur l'onglet d'origine ; Super agrège le lot Cyan → Rouge → Favoris sans l'interrompre.
La fraîcheur disque de 30 s est réservée aux instantanés complets. Les tentatives incomplètes
arment aussi la fenêtre automatique. L’ouverture depuis une ligne de drapeau arme le prochain
retour, même après avoir suivi un lien vers un autre sujet. Ce retour sert les drapeaux, le catalogue
et les libellés en cache pendant l’inventaire du type affiché, qui peut démarrer sans attendre
les deux minutes. Un détour via un bandeau de catégorie suit la cadence ordinaire. Le remontage et
le premier `ON_RESUME` partagent le même déclenchement et le défilement est conservé. La collecte ciblée D3 et le marquage local « lu » sont abandonnés, car
aucun champ REST ne prouve l’absence de nouveau message.
Les règles d’admission de l’inventaire sont dans l’[ADR-003 § 8]({{ site.baseurl }}/adr/003-api-rest-hfr-hybride).
Une page vide avant le compteur annoncé reste un indice diagnostique, sans avertissement utilisateur :
le compteur peut diverger sans prouver une perte de lignes. Le plafond de pagination produit l'avertissement.

Les noms de champs (`Flag.cat`, `Flag.topicId`, `Flag.type`, `Flag.replyCount`, `Flag.totalPages`, `Flag.lastReadPage`, …) suivent strictement [`models.md`]({{ site.baseurl }}/specs/models#drapeaux). Pas de `topic.postId` ni `topic.flagType` ni `topic.lastDate` — ces noms n'existent pas dans le modèle.

### Extension possible

Quand le besoin arrive, on pourra élargir le contrat :

- enrichissement du `filteredFlags` derived existant (filtre « non-lus uniquement ») avec un
  `SortMode` / `FlagFilter`.

Quand cette extension arrive, `FlagsState` agrégé peut redevenir préférable au triplet de `StateFlow` actuel ; ce sera un changement scope au moment du chantier, documenté ici à ce moment-là — pas avant.

### Screen (Compose) — forme livrée

`feature/flags/src/main/kotlin/.../FlagsRoute.kt` est l'entrée stateful (récupère `FlagsViewModel` via `hiltViewModel()`, collecte ses `StateFlow` via `collectAsStateWithLifecycle()`). Depuis le polish #154 et la refonte Phase 2 finish, `FlagsRoute` se concentre sur la liste : 5 onglets (Cyan / Lu / Favoris / **Super** — super-favoris locaux, ADR-017 / **DT** conditionnel), filtre « non-lus uniquement » par type (#317, via le bottom sheet d'affichage ou, pour CYAN, le re-tap de l'onglet), pull-to-refresh `PullToRefreshBox` (plus de bouton Actualiser), retrait d'un drapeau via le **sheet d'appui long** (`FlagActionsSheet`, confirmation #99 — le swipe horizontal change d'onglet depuis #660 et ne retire jamais rien ; la suppression réelle n'a lieu qu'après confirmation, quand le repo évince l'item du cache), branche login si anonyme, branche reconnect si `SessionExpiredException`. Pas de footer alpha — les actions compte (pseudo / logout) et outils (Diagnostics, signalement, version) vivent depuis #198 dans le menu compte global injecté via `topBarActions: @Composable (() -> Unit)? = null`. Le découpage `<Name>Screen` / `<Name>Content` reste l'objectif quand la complexité justifie le coût (filtre, tri, undo) — cf. cible Phase 2.

---

## Écran Topic (lecture)

> **Statut** : le `TopicUiState` réellement exposé est celui de `feature/topic/.../TopicUiState.kt` — **c'est lui qui fait foi**, il a beaucoup grandi depuis la Phase 1A (session authentifiée, pseudo, recherche intra-topic, drapeaux, blacklist…) et `TopicIntent` porte aujourd'hui une quinzaine de membres, pas seulement `Retry`. Cette page ne réénumère plus ses champs : une liste recopiée ici pourrit à chaque ajout (constat #1041). `Mode = Loading | Loaded(topic) | Error(message)` reste la charpente. Le ViewModel collecte `TopicRepository.observeTopicPage(...)` (cache-aside : émet le cache puis le fresh) et calcule `availablePages = (1..topic.totalPages).toList()` à chaque émission. Le contrat ci-dessous a été écrit comme une **cible Phase 1 fin / Phase 2** ; le pull-to-refresh, l'édition du premier post, les drapeaux et le viewer d'image plein écran sont **livrés**. Le viewer n'ajoute ni intent ni effet au `TopicViewModel` : `TopicScreen` remonte un `ImageViewerRequest` typé vers la route app. Le squelette ci-dessous reste illustratif : le source fait foi. La pagination est **in-ViewModel** depuis #895 étape 4 (12/07/2026 ; elle fut route-driven de #282 à #895) : le swipe gauche/droite #282 et les contrôles de pager appellent tous `onOpenPage(targetPage)`, qui alimente `TopicViewModel.switchToPage()` — la `TopicRoute` est figée à l'entrée (entrée nav unique, ViewModel retenu) et un changement de page ne traverse plus la navigation ; ce n'est pas non plus un intent du `TopicUiState`. Cohérent avec la méthodologie hybride (squelette illustratif, pas figé).
>
> **Statut Phase 1D-2 (#107) + Phase 2 (#200)** : `TopicEffect.ScrollToPost` (deep link + post-submit avec numreponse extrait) et `TopicEffect.ScrollToEndOfPage` (post-submit, cf. #200) sont livrés. `ScrollToPost` pilote le scroll one-shot vers un `numreponse` connu ; `ScrollToEndOfPage` est émis pour la plain reply (HFR anchor `#bas`, numreponse non extractible) afin que l'utilisateur voie son post en bas de la page rafraîchie ; depuis #974/#1243, un envoi qui portait des citations (cartes ou `[quotemsg]` inline dans le champ, quel que soit le réglage) atterrit sur le post cité de plus haut `numreponse` s'il est sur la page d'arrivée (`ScrollToPost`), sinon (post cité sur une autre page ou supprimé) aucun scroll n'est émis : le landing `PostOrBottom` est consommé silencieusement (`clearLanding()`), et le saut vers la page du post cité est suivi à part (#1224).
>
> **Accusés Topic (#1437/#1301/#1446)** : `TopicViewModel.submitAcknowledgements` conserve le succès accepté indépendamment de `refreshKind` (progression uniquement). Une confirmation unique « Message publié » ou « Message modifié » est prête à la fin du refresh ou après une seconde au plus. Quand la destination est déjà certaine à l'acceptation d'une publication (#1437, décision du 13/11/2026) — le pager canonique connu avant le refresh, hors recherche intra-topic, finit au-delà de la page visée, et l'envoi n'autorise pas la redirection de débordement —, la confirmation porte d'emblée l'offre « Dernière page » : un seul accusé, sans remplacement. Avant l'échéance, le refresh qui se termine fait foi et ajuste ou retire l'offre prédite ; après, il ne change que la destination de l'action en place (même identifiant, même révision : le succès n'est jamais présenté une seconde fois) et retire l'offre affichée si le refresh la contredit ; un pager qui a rétréci est résolu par la redirection du clic. Sans prédiction, la règle suivante s'applique telle quelle. L'échéance reste provisoire : le premier résultat terminal du refresh peut enrichir une publication une seule fois de l'offre « Dernière page », sur le même identifiant. Cette offre remplace la confirmation courte visible ou en attente ; si elle a déjà disparu, seule l'invitation « Aller à la dernière page » avec l'action « Dernière page » s'affiche, sans répéter le succès. Une édition n'offre jamais de destination. Un premier résultat terminal sans offre interdit tout enrichissement ultérieur ; un échec avant présentation est intégré à l'accusé, un échec tardif devient un avertissement distinct, sans destination déduite du cache. Les durées Material sont Short sans action, Long avec action, adaptées à l'accessibilité. L'offre « Dernière page » ne prétend pas localiser le nouveau message ; son identité, sa révision de présentation, son compte, sa destination, l'état provisoire ou terminal et son échéance sont sauvegardés dans le `SavedStateHandle` (anciens enregistrements acceptés). L'échéance accessible de l'offre part de sa première présentation effective et n'est pas renouvelée par une rotation ; les callbacks d'une ancienne révision sont sans effet sur la nouvelle. Un départ du sujet, un changement de compte, `clear()` ou un nouvel envoi invalide l'ancien accusé. Après mort du processus, une confirmation déjà présentée n'est pas rejouée ; une offre connue non expirée reste disponible, sans redémarrer le refresh en vol ni rejouer l'envoi. Le relais plein écran `TopicSubmitRelay` est lui aussi sauvegardable, porte l'opération et le compte, et se consomme par identifiant. La suppression utilise la même politique de snackbar.
>
> Les autres effets listés ci-dessous restent illustratifs et ne décrivent pas le câblage livré : la réponse et les éditions passent par les callbacks de `TopicScreen` vers la navigation. `NavigateToImage` est également illustratif : le viewer livré utilise le callback typé `onOpenImageViewer(ImageViewerRequest)` plutôt qu'un effet du ViewModel.

```kotlin
data class TopicUiState(
    val title: String = "",
    val posts: List<Post> = emptyList(),
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val isLoading: Boolean = false,
    val isFirstPostOwner: Boolean = false,
    val poll: Poll? = null,
    val error: String? = null,
)

sealed interface TopicIntent {
    data class LoadPage(val page: Int) : TopicIntent
    data object NextPage : TopicIntent
    data object PrevPage : TopicIntent
    data object Refresh : TopicIntent
    data class QuotePost(val numreponse: Int) : TopicIntent
    data class EditPost(val numreponse: Int) : TopicIntent
    data object EditFirstPost : TopicIntent
    data class FlagTopic(val type: FlagType) : TopicIntent
    data class OpenImage(val url: String) : TopicIntent
}

sealed interface TopicEffect {
    /** Phase 1D-2 (#107) — one-shot scroll demand consumed by `LaunchedEffect(Unit)`. */
    data class ScrollToPost(val numreponse: Int) : TopicEffect
    /** Phase 2 (#200) — scroll to the last post on the force-refreshed page when HFR anchored `#bas`. */
    data object ScrollToEndOfPage : TopicEffect
    data class NavigateToReply(val cat: Int, val post: Int, val quote: String?) : TopicEffect
    data class NavigateToEdit(val cat: Int, val post: Int, val numreponse: Int) : TopicEffect
    data class NavigateToEditFirstPost(val cat: Int, val post: Int) : TopicEffect
    data class NavigateToImage(val url: String) : TopicEffect
    data class Error(val message: String) : TopicEffect
}
```

---

## Écran Editor (post-level reply / edit) + formulaire de topic

Phase 2B-A (#86 + #144) a séparé l'éditeur en **deux familles** plutôt qu'en un mode unique. Phase 2C ajoute les deux mutations HFR principales : le submit reply (#145, via `bddpost.php`) et la quote MVP (#146, même endpoint POST mais GET form via `numrep={cited}&ref={N}`). Phase 2D ajoute deux écrans complémentaires : `PostEditorMode.Edit` (#147) édite un post arbitraire via `message.php?…&numreponse={N}` + POST `bdd.php` ; `TopicFormMode.EditFirstPost` (#148) édite le premier post d'un topic, exposant en plus `sujet` et `subcat` (le formulaire topic-level vit dans `TopicFormScreen`). Phase 2E (#149) ajoute la **création** d'un nouveau topic via `TopicFormMode.New` : FAB sur `ForumCategoryScreen` (visible en `AuthState.Authenticated` uniquement), composer `TopicFormScreen` mode `New` (sujet + dropdown sous-catégorie obligatoire + BBCode), POST `bddpost.php`. Le sondage à la création reste hors scope tant qu'une fixture POST sondage n'a pas été capturée.

```kotlin
// Post-level editor — réponse / édition ; le sujet MP dépend du formulaire servi
enum class PostEditorMode { Reply, Edit }

// Topic-level form — sujet + cat/subcat + contenu + sondage
enum class TopicFormMode { New, EditFirstPost }

data class PostEditorState(
    val mode: PostEditorMode,
    val cat: Int,
    val topicId: Int?,
    val numreponse: Int?,
    val page: Int?,                       // (Phase 2C) page topic en cours
    val subcat: Int?,                     // (Phase 2C) sous-cat HFR, requis pour reply
    val quotedNumreponse: Int? = null,    // (Phase 2C #146) numreponse cité ; null = reply, non-null = quote
    val quoteRef: Int? = null,            // (Phase 2C #146/#227/#986) rang 1-based dans la page (`0` pour le récapitulatif), transmis sans recalcul ; null accepté sur une citation topic obfusquée
    val draft: TextFieldValue = TextFieldValue(),
    val preview: PostContent = PostContent(blocks = emptyList()),
    val isPreviewVisible: Boolean = false,
    val validation: BbcodeValidation = BbcodeValidation.Idle,
    val isLoadingForm: Boolean = false,   // GET message.php avant submit
    val isSubmitting: Boolean = false,    // POST bddpost.php (reply/quote) ou bdd.php (edit) en cours
    val submitError: SubmitError? = null,
    val draftHydratedFromForm: Boolean = false, // (Phase 2C #146) draft initialisé une fois depuis ReplyForm.initialContent
)

sealed interface PostEditorIntent {
    data class ToolbarActionClicked(val action: BbcodeAction) : PostEditorIntent
    data object TogglePreview : PostEditorIntent
    data object SubmitClicked : PostEditorIntent       // Phase 2C (Reply / Quote) + Phase 2D (Edit)
    data object ErrorDismissed : PostEditorIntent      // (Phase 2C)
}

// Effets one-shot bypassant le state (jamais rejoués sur recomposition)
sealed interface PostEditorEffect {
    data class SubmitSucceeded(
        val targetPage: Int?,
        val scrollTo: Int? = null,
        val quotedNumreponses: List<Int> = emptyList(), // #974 — cited posts (cards + inline [quotemsg])
    ) : PostEditorEffect
}
```

> **Statut Phase 2C+2D+2E — Reply + Quote + Edit post + Edit FP + Create topic MVP livrés** : deux ViewModels coexistent — `PostEditorViewModel` (post-level : Reply via `ReplyRepository`, Edit post via `EditPostRepository`) et `TopicFormViewModel` (topic-level : Edit FP + Create via `TopicFormRepository`). Côté Create (#149) : `init` route sur `loadNewTopicFormIfPossible()`, `canSubmit` mode-aware, `subjectHydratedFromServer` + `draftHydratedFromServer` initialisés à `true` dès l'init (rien à hydrater côté serveur — l'utilisateur écrit du neuf) ; effet dédié `TopicFormEffect.NewTopicCreated(cat, subcat, newTopicId?, newNumreponse?)`. Le `<select name=subcat>` du form Create n'a aucune option `selected` (parser `parseNewTopic` accepte ce cas), l'utilisateur choisit dans le dropdown ; si `request.subcat` vient d'une chip catégorie, on présélectionne ce subcat dans le state. Tous trois repositories partagent `HfrClient`, le parser de réponse (`ReplySubmitResponseParser`), et la sémantique d'erreurs (`ReplyFailureReason`). Côté contrat : reply/quote POSTent `bddpost.php`, edit post et edit FP POSTent `bdd.php` ; `TopicFormScreen` ajoute en plus un champ `sujet` modifiable et exposera la sous-catégorie (re-catégorisation autorisée). Anti-clobber par champ : côté post-level `draftHydratedFromForm` / `optionsHydratedFromForm` ; côté topic-level `subjectHydratedFromServer` / `draftHydratedFromServer` / `optionsHydratedFromForm` (hydratation indépendante par champ pour qu'un fetch lent puisse compléter ce que l'utilisateur n'a pas touché). Ces flags empêchent aussi un refetch silencieux sur `InvalidHashCheck` d'écraser le travail utilisateur. Sur succès, `SubmitSucceeded(targetPage, scrollTo?, quotedNumreponses)` (#974 : `numreponse` des posts cités, cartes et `[quotemsg]` inline, vide pour une réponse simple ou une édition) — la navigation pop l'éditeur et recharge la page topic ; pour edit post et edit FP, `scrollTo = numreponse` cible le post édité. Sondage : Phase 2D #148 préserve les champs verbatim sans muter (édition active reportée à une future fixture). Création de topic (#149 Phase 2E) est livrée — voir le paragraphe au-dessus.
>
> **Édition MP (#1625)** : `PostEditorRequest` et `PostEditorState` portent une cible scellée publique ou privée. La cible privée charge et envoie par les surcharges `PrivateMessageEditContext` d'`EditPostRepository`, sans catégorie publique fictive. Le sujet du premier message n'est modifiable que si `ReplyForm.isSubjectEditable` ; le ton n'apparaît que si le formulaire porte `MsgIcon` (présent dans les trois fixtures MP d'édition). Le brouillon `EditorDraftKey.mpEdit(numreponse)` est privé, isolé par compte, purgé avec ses offres ; corps et sujet modifiable restent dans Room, seules les métadonnées de reprise entrent dans `SavedStateHandle`. Un formulaire dont le sujet est caché ne stocke aucun sujet dans le brouillon, même après invalidation du jeton ; le POST conserve le sujet caché servi. Tant qu’aucun formulaire n’a été chargé, un sujet restauré reste conservé. Pour le premier message, une restauration reprend le sujet offert si le sujet vivant est vide ou égal au sujet servi ; elle préserve un sujet saisi depuis. Restauration offerte, fusion ED-89, fermeture attendue ED-10 et tentative durable reprennent le parcours d'édition Topic. Le succès est la phrase d'édition Topic, capturée sur un MP le 2026-11-14 ; une réponse non reconnue conserve l'état incertain et son message existant, sans renvoi automatique.
>
> **Accusé d'édition MP** : `PrivateMessageSubmitResult.operation = Edit` atteint le ViewModel conservé une seule fois, après vérification du compte et du fil dans la navigation. `applySubmitResult` vérifie à nouveau le compte porté par le résultat selon le contrat [des modèles]({{ site.baseurl }}/specs/models#messages-privés) : un résultat d’un autre compte est consommé sans refresh ni confirmation ; si le compte est encore inconnu, la composition conserve le résultat et retente lorsque `connectedPseudo` change. La page éditée est rafraîchie sans saut de viewport ni destination « Dernière page ». Une confirmation unique « Message modifié », Material Short sans action, devient prête à la fin du refresh ou après une seconde au plus. Le succès accepté reste distinct d'un échec de refresh, qui garde son avertissement de lecture. L'identité, le compte, l'échéance et la présentation de la confirmation sont sauvegardés : une confirmation déjà présentée n'est pas rejouée après recréation ; une confirmation non présentée reprend son échéance, sans relancer le POST ni le refresh. Un changement de compte invalide l'accusé et ses callbacks.
>
> **Limite du relais MP (réponse et édition)** : le résultat de succès dans la navigation reste en mémoire seulement. Une mort du processus entre le succès et son acceptation par le fil peut perdre le rafraîchissement et, pour une édition, la confirmation « Message modifié » ; aucun POST n’est rejoué automatiquement. La sauvegarde de l’accusé décrite ci-dessus commence après cette acceptation.

> **Scellement des citations ED-88 (éditeur de post, réponse rapide et réponse MP)** : une livraison ne peut être scellée que si toutes les citations demandées sont encore présentes dans le champ ; sinon, lors du règlement d’une livraison après échec d’écriture (« Ignorer » dans les trois éditeurs, fermeture ou « Recharger » dans les éditeurs de post et de réponse MP), la requête est consommée sans sceau ni signal de livraison, le panier est conservé en entier et le texte saisi est sauvegardé normalement, sans réinsertion ni blocage de fermeture si l’écriture réussit.

> Les deux écrans partagent leurs **capacités** via composables `:core:ui` (`BbcodeTextField`, `BbcodeToolbar`, `BbcodePreview`, et plus tard `PollEditor`, `CatSubcatPicker`). `BbcodePreview` reçoit un `PostContent` déjà parsé — il **ne parse pas lui-même**, ce qui garde `:core:ui` libre de toute logique métier. Le parsing BBCode reste une responsabilité `:core:parser` (`parsePostContentFromBbcode`) exposée aux features via une interface `BbcodePreviewParser` (`:core:domain`) injectée par Hilt, afin de préserver la frontière `:feature:*` → `:core:domain` + `:core:ui` (les ViewModels appellent le use case et passent le `PostContent` résultant à `BbcodePreview`). Pas de duplication, juste deux contrats de formulaire distincts. Rationale : l'endpoint HFR n'est pas une bonne frontière UI (`Reply` et `NewTopic` passent tous deux par `bddpost.php` mais leurs formulaires diffèrent ; `EditFirstPost` et `NewTopic` partagent presque toute la structure malgré des endpoints différents). La frontière utile est **post-level** vs **topic-level**.

> **Phase 2B-B (#144) — polish toolbar** : `BbcodeAction` est devenu un `sealed interface` (au lieu d'`enum class`) pour porter `Color(colorHex)`. La toolbar expose désormais une palette couleur Material 3 (chip + `DropdownMenu` 5 swatches). Contrat HFR : `[#RRGGBB]…[/#RRGGBB]`, la balise fermante reprend le hex — pas de `[/color]`. Preview locale toujours synchrone et non bloquante ; preview serveur `apercu.php` reportée tant qu'aucune divergence HFR n'apparaît. Depuis #1620, l’aperçu transforme `[*]` en puce (`BbcodeBulletTest`) et conserve `[list]` et `[/list]` en texte brut (`BbcodeContentParserTest`, `full list block survives…`).

---

## Écran Messages

```kotlin
data class MessagesUiState(
    val mode: Mode = Mode.Loading,
    val page: Int = 1,
    val totalPages: Int = 1,
    val isRefreshing: Boolean = false,
) {
    sealed interface Mode {
        data object RequiresLogin : Mode
        data object Loading : Mode
        data class Content(val conversations: List<PrivateMessageSummary>) : Mode
        // #316 : aucun message brut — un IOException/SessionExpiredException peut embarquer
        // l'URL `forum2.php?cat=prive&post=<id>` et fuiter l'identifiant de conversation.
        data object Error : Mode
    }
}

sealed interface MessagesIntent {
    data object Refresh : MessagesIntent
    data class OpenThread(val threadId: Int) : MessagesIntent
    data object NewMP : MessagesIntent
    data object NewMultiMP : MessagesIntent
}
```

Le MVP Phase 3 #298 implémente uniquement la lecture des MPs classiques : liste
`PrivateMessageSummary` + conversation `PrivateMessageThread`. Les onglets MultiMP,
réponse, quote et création restent des intents de phase suivante.

---

## Convention

Chaque feature suit la même structure de fichiers (source set : `src/main/kotlin/`, cf. [`contributing.md`]({{ site.baseurl }}/guides/contributing#convention-par-feature) pour les règles de nommage détaillées) :

```
feature/topic/src/main/kotlin/fr/forumhfr/redface2/feature/topic/
  ├── TopicScreen.kt        // @Composable, collecte state + effects
  ├── TopicContent.kt       // @Composable stateless, previewable (si extrait)
  ├── TopicViewModel.kt     // MVI ViewModel (Hilt-injected via @HiltViewModel)
  ├── TopicUiState.kt       // État UI + Intents (consolidés tant que court)
  └── TopicRequest.kt       // Paramètre d'entrée du screen (DTO dérivé de TopicRoute)

feature/topic/src/test/kotlin/fr/forumhfr/redface2/feature/topic/
  └── TopicViewModelTest.kt // JUnit 4 + Turbine, fixture-driven
```

La `NavKey` (`TopicRoute`) ne vit **pas** dans le module feature : elle est déclarée côté `:app` dans `app/src/main/kotlin/.../navigation/RedfaceNavigation.kt` sous le sealed interface `RedfaceNavKey`. C'est la convention canonique pour Redface 2 — les routes `@Serializable` sont centralisées dans `:app` pour éviter les dépendances circulaires entre features. Détails dans [`contributing.md`]({{ site.baseurl }}/guides/contributing#convention-par-feature).

Cette convention garantit la cohérence et facilite l'onboarding des contributeurs.

---

## Utilitaire : ObserveAsEvents

Helper lifecycle-aware pour collecter les effects sans les traiter en arrière-plan. Vit dans `:core:ui` et est utilisé par tous les screens.

```kotlin
@Composable
fun <T> ObserveAsEvents(
    flow: Flow<T>,
    onEvent: (T) -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(flow, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            flow.collect(onEvent)
        }
    }
}
```

Sans ce helper, les effects émis pendant que l'app est en arrière-plan seraient traités immédiatement (navigation fantôme, snackbars invisibles). `repeatOnLifecycle(STARTED)` garantit que les effects ne sont consommés que quand l'écran est au premier plan.
