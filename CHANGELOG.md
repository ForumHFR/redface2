# Changelog

Toutes les évolutions notables des specs Redface 2.

Format inspiré de [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/). Les versions sont celles des specs (`docs/_config.yml` `footer_content`). À partir de v0.6.0, elles incluent les changements code/spec couplés : depuis Phase 1, les specs reflètent l'état réel du repo et sont bumpées en lockstep avec les PRs structurantes (cf. `/spec-reality` dans `AGENTS.md`).

---

## [Unreleased]

### Changed

- Interligne des messages au choix dans Réglages > Affichage ([#1897](https://github.com/ForumHFR/redface2/issues/1897)).
- `docs/specs/stack.md` : « Rouge RF1 » et Rose gardent leur palette réglée à la main sur tous les fonds ([#1898](https://github.com/ForumHFR/redface2/issues/1898)).
- Listes à puces alignées et lignes vides préservées ([#1830](https://github.com/ForumHFR/redface2/issues/1830)).
- Fond sombre réglable du noir au gris RF1 dans Réglages > Affichage > Couleurs, avec teinte facultative,
  aperçu en direct et prise en compte du choix dès le premier affichage
  ([#1884](https://github.com/ForumHFR/redface2/issues/1884)).
- Le Forum suit les deux réglages de texte des Drapeaux ([#1877](https://github.com/ForumHFR/redface2/issues/1877)).
- ADR-017 — Style du texte et graisse des titres non lus ([#1885](https://github.com/ForumHFR/redface2/issues/1885)).
- Interligne régulier des messages avec smileys et images ([#1830](https://github.com/ForumHFR/redface2/issues/1830)).
- Pages d'entrée (`README.md`, `AGENTS.md`, `docs/index.md`, `docs/guides/contributing.md`) : état du projet = bêta publique **0.78.3**.
- Capture des fixtures HTML (`AGENTS.md`, `docs/guides/contributing.md`, `docs/guides/references.md`, `docs/specs/protocol-hfr.md`) : la source est la réponse brute du serveur, copiée depuis l'onglet Réseau du navigateur. `hfr_read output=` de `hfr-mcp` écrit du texte mis en forme, pas du HTML ([#963](https://github.com/ForumHFR/redface2/issues/963)).

---

## [0.13.8] - 2026-12-24

**Promotion bêta 0.77.0** : les pages publiques passent à la nouvelle bêta, et les évolutions de specs depuis la bêta 0.76.0 sont tracées ci-dessous.

### Changed

- Pages d'entrée (`README.md`, `AGENTS.md`, `docs/index.md`, `docs/guides/contributing.md`) : état du projet = bêta publique **0.77.0**, canal dev aligné sur la bêta au 24/12/2026.
- `docs/specs/roadmap.md` : la plage de livraison de la refonte UI va jusqu'à la bêta **0.77.0**.
- `docs/specs/navigation.md` :
  - Topic : deux réglages dans Réglages → Affichage, « Emplacement des boutons » (En haut, En bas, Les deux) et « Style des boutons » (Texte, Icônes). Ils s'appliquent à « Citer », « + Citer » et « Modifier », dans les sujets et les MP. Par défaut, les boutons sont en bas, en texte ; l'ancienne bascule activée devient « En haut » et « Icônes ». « Editer » devient « Modifier », proposé sur un sujet où l'on peut répondre, avec le droit d'édition HFR ou sur un message du compte ; « Editer le FP » devient « Modifier le premier message » (menu `⋯`) ([#480](https://github.com/ForumHFR/redface2/issues/480), [#1753](https://github.com/ForumHFR/redface2/issues/1753), [#1781](https://github.com/ForumHFR/redface2/pull/1781)) ;
  - Messages : « Citer » est un bouton de la carte. L'ajout et le retrait du panier de citation sont sur la carte et dans le menu contextuel. Le bouton « Modifier » de la carte et le raccourci du menu `⋯` ouvrent le même éditeur ([#480](https://github.com/ForumHFR/redface2/issues/480), [#1781](https://github.com/ForumHFR/redface2/pull/1781)) ;
  - en-tête de message : format court de la date et ordre dans lequel la ligne se réduit à côté des icônes ([#480](https://github.com/ForumHFR/redface2/issues/480), [#1794](https://github.com/ForumHFR/redface2/pull/1794), [#1795](https://github.com/ForumHFR/redface2/pull/1795)) ;
  - panier de citations : « ❝N » prend la place du bouton pour répondre, réglage « Répondre avec les citations » ([#480](https://github.com/ForumHFR/redface2/issues/480), [#1794](https://github.com/ForumHFR/redface2/pull/1794), [#1795](https://github.com/ForumHFR/redface2/pull/1795)) ;
  - atterrissage depuis un drapeau : le repère « Dernier message lu » se place à mi-hauteur au plus bas, et un atterrissage arrêté par la fin de la page en cache est terminé avec la page réseau ([#1137](https://github.com/ForumHFR/redface2/issues/1137), [#1794](https://github.com/ForumHFR/redface2/pull/1794), [#1796](https://github.com/ForumHFR/redface2/pull/1796)) ;
  - MP : la référence `ref=0` servie par HFR pour la « Reprise du message précédent » est acceptée ; seule une référence absente ou négative masque « Citer » ([#1110](https://github.com/ForumHFR/redface2/issues/1110), [#1787](https://github.com/ForumHFR/redface2/pull/1787)). `docs/specs/models.md` et `docs/specs/protocol-hfr.md` suivent.
- `docs/specs/images.md` : amendement v1.6-14, taille native de sept smileys intégrés dans les posts et les aperçus de l'éditeur ([#989](https://github.com/ForumHFR/redface2/issues/989), [#1794](https://github.com/ForumHFR/redface2/pull/1794)).
- `docs/adr/015-iconographie-boutons-icones.md` : nouvelle section « Actions directes des messages », exception retenue le 21 décembre 2026 pour « Citer », « + Citer » et « Modifier ». Ces boutons utilisent les Material Symbols Outlined dessinés par remplissage sur la grille 960, teintés par `RedfaceVectorIcon` en 24 dp (`ic_ms_chat`, `ic_ms_chat_add_on`, `ic_ms_mark_chat_read` pour la citation multiple sélectionnée, `ic_ms_rate_review`). Un appui sur la coche retire la citation du panier ; l'éditeur garde `ic_editor_quote` ([#480](https://github.com/ForumHFR/redface2/issues/480), [#1753](https://github.com/ForumHFR/redface2/issues/1753), [#1781](https://github.com/ForumHFR/redface2/pull/1781)).
- `docs/specs/protocol-hfr.md` :
  - source BBCode d'un post public : nouvel endpoint `viewbbcode.php`, interrogé en GET anonyme, sans suivre les redirections, avec un délai de 3 s et un plafond de 256 Kio. Contrat observé le 20/12/2026 sur l'origine HFR et confirmé via Cloudflare : source servie, message absent, accès refusé en anonyme pour `cat=prive`, 404 sur une catégorie invalide. Le parseur déséchappe les entités une seule fois, convertit les CRLF en LF et rejette une structure HTML étrangère ou ambiguë ([#1751](https://github.com/ForumHFR/redface2/issues/1751), [#1778](https://github.com/ForumHFR/redface2/pull/1778)) ;
  - `addflag.php`, mesure du 18/12/2026 : HFR enregistre le message indiqué par `numreponse` dans `last_post_read_id` et son rang dans `last_position`, et les messages suivants restent non lus. Des valeurs erronées de `page` et `ref` donnent le même résultat. Le succès renvoie HTTP 200 sans en-tête `Location`, avec un `meta refresh`. Le fragment `#t{numreponse}` du lien de favori dans `forum1f.php` est remesuré : après une pose, il désigne le message du favori ; la note sur le premier non lu du legacy est retirée ([#297](https://github.com/ForumHFR/redface2/issues/297), [#1739](https://github.com/ForumHFR/redface2/pull/1739)) ;
  - favori depuis le listing : l'app vérifie par le REST si un favori existe et demande une confirmation avant de le déplacer. Elle lit au plus deux pages anonymes du sujet, avec une dernière page estimée à 40 messages par page puis vérifiée dans le pager. Juste avant la pose, elle compare la cible au dernier message lu dans l'état REST frais ; si elle ne peut pas exclure des non-lus, elle demande une confirmation. Un sujet que le REST montre jamais suivi peut recevoir le favori directement ([#297](https://github.com/ForumHFR/redface2/issues/297), [#1739](https://github.com/ForumHFR/redface2/pull/1739), [#1780](https://github.com/ForumHFR/redface2/pull/1780)) ;
  - « Citer » depuis une sélection : le client récupère le même formulaire en sujet et en MP, et remplace seulement le corps du bloc `[quotemsg]` externe du `numreponse` demandé, ou de ses blocs consécutifs à en-tête strictement identique, qu'HFR produit quand le message cite un autre message au milieu de son texte. Une coquille vide, mal fermée, d'un autre numéro, mêlant du texte ou d'autres en-têtes, ou contenant une balise `quotemsg` mal formée fait échouer la préparation avec réessai. En MP, l'envoi reprend le formulaire et le contexte de la première citation du lot ([#381](https://github.com/ForumHFR/redface2/issues/381), [#1750](https://github.com/ForumHFR/redface2/pull/1750), [#1779](https://github.com/ForumHFR/redface2/pull/1779)) ;
  - « Citer » depuis une sélection, en sujet : le clic peut d'abord déclencher le GET anonyme de la source BBCode. L'extrait garde les balises d'origine de la plage prouvée, les smileys entiers, les images entièrement couvertes, et `[fixed]` et `[code]` avec leur indentation ; il est limité à 16 384 octets UTF-8. Le GET de préparation a un budget de 2 s. Source indisponible, divergence, construction non prouvée ou contrôle en échec : repli sur l'extrait issu du rendu, s'il passe ses contrôles ([#1751](https://github.com/ForumHFR/redface2/issues/1751), [#1779](https://github.com/ForumHFR/redface2/pull/1779)) ;
  - recherche globale : `daterange` vaut 0 pour le jour indiqué, 1 à partir de ce jour inclus, 2 pour toutes les dates (par défaut). Les diagnostics consignent aussi la présence d'un pseudo, la portée du texte, le mode de date et la page ([#290](https://github.com/ForumHFR/redface2/issues/290), [#1738](https://github.com/ForumHFR/redface2/pull/1738)).
- `docs/specs/reading-parity.md` :
  - « Sélection et actions sur le texte » (ex-« Sélection / copie du texte ») : le menu natif ajoute « Partager » et « Recherche Web », plafonnés à 65 536 et 512 unités UTF‑16. Quand la citation directe est disponible, « Citer » passe devant, et aussi devant Copier et Tout sélectionner dans la barre tactile. L'extrait est inséré en BBCode éditable, sans passer par le panier ; en sujet, la source BBCode peut l'enrichir, en MP il vient du rendu. La sélection exclut les habillages du rendu et s'efface quand un volet s'ouvre ou se ferme, ou quand le corps change ([#929](https://github.com/ForumHFR/redface2/issues/929), [#381](https://github.com/ForumHFR/redface2/issues/381), [#1751](https://github.com/ForumHFR/redface2/issues/1751), [#1749](https://github.com/ForumHFR/redface2/pull/1749), [#1750](https://github.com/ForumHFR/redface2/pull/1750), [#1776](https://github.com/ForumHFR/redface2/pull/1776), [#1779](https://github.com/ForumHFR/redface2/pull/1779)) ;
  - « Citation simple », « Citation multiple » et « Édition d'un message » : les sujets et les MP partagent les réglages d'emplacement et de style de `navigation.md`. Par défaut, « Citer » est au pied, en texte ; la carte peut afficher ses actions dans l'en-tête, au pied ou aux deux endroits, en texte ou en icônes. `PostActionRow` remplace `MessageQuoteActions` ; l'ajout et le retrait de la citation multiple gardent un état commun aux deux emplacements. En MP 1:1 et DT, « Modifier » reste aussi dans `MessageMenuSheet`. Le « Menu contextuel de message » renvoie « Citer » aux actions directes de la carte ([#480](https://github.com/ForumHFR/redface2/issues/480), [#1737](https://github.com/ForumHFR/redface2/pull/1737), [#1781](https://github.com/ForumHFR/redface2/pull/1781)) ;
  - « Liste noire » et citation en MP : « Citer » reste masqué tant que le message est derrière le placeholder « Afficher », puis redevient disponible selon les droits habituels. Un message révélé peut entrer au panier. Masquer un auteur, même hors du lecteur, retire ses sélections sur toutes les pages, par comparaison de l'horodatage `addedAt` ; un message replié de nouveau sur sa page sort aussi du panier. Le panier en mémoire est limité à une conversation ; au clic sur « Citer N », les citations encore admissibles sont mises en file dans Room ([#1760](https://github.com/ForumHFR/redface2/issues/1760), [#1771](https://github.com/ForumHFR/redface2/pull/1771)) ;
  - notes retirées : `ScrollToTopOnPageChange` dans « Ancres de scroll par page » ([#1104](https://github.com/ForumHFR/redface2/issues/1104), [#1742](https://github.com/ForumHFR/redface2/pull/1742)) et l'accesseur `MultiQuoteBasket.numreponses` dans « Citation multiple » ([#1105](https://github.com/ForumHFR/redface2/issues/1105), [#1771](https://github.com/ForumHFR/redface2/pull/1771)).
- `docs/guides/known-issues.md` :
  - la liste vivante de l'issue y est reprise. Nouvelles entrées : taille des smileys personnels, ascenseur de lecture par message, balayage des pages à volets jointifs, numéro du message, raccourci « +lus » des Drapeaux, catégories vides en vue groupée, émoticônes de ponctuation dans l'aperçu, messages de débogage dans le journal Android. L'entrée des drapeaux globaux tronqués devient « Sujets épinglés dans les Drapeaux ». Nouvelle section « Hors de portée de l'app » : écran de démarrage système, photo locale absente de l'index MediaStore ([#419](https://github.com/ForumHFR/redface2/issues/419), [#1734](https://github.com/ForumHFR/redface2/pull/1734)) ;
  - six entrées corrigées pour suivre l'app : repère « Dernier message lu », état de lecture des MP, options « À venir » des sous-pages, hauteur de la barre du bas, préchargement des sujets et des MP, ouverture des liens HFR ([#1755](https://github.com/ForumHFR/redface2/pull/1755)).
- `docs/guides/release.md` : le draft de conception de la CD se consulte par `git show` dans l'historique Git ([#625](https://github.com/ForumHFR/redface2/issues/625), [#1742](https://github.com/ForumHFR/redface2/pull/1742)).

---

## [0.13.7] - 2026-12-17

**Promotion bêta 0.76.0** : les pages publiques passent à la nouvelle bêta, et les évolutions de specs depuis la bêta 0.74.0 sont tracées ci-dessous.

### Changed

- Pages d'entrée (`README.md`, `AGENTS.md`, `docs/index.md`, `docs/guides/contributing.md`) : état du projet = bêta publique **0.76.0**, canal dev aligné sur la bêta au 17/12/2026.
- `docs/specs/roadmap.md` : la plage de livraison de la refonte UI va jusqu'à la bêta **0.76.0**. La phase 1 coche le réglage « Précharger les images des pages voisines » (Jamais, Wi-Fi seulement par défaut, Toujours ; sujets et MP), avec un renvoi vers le contrat images ([#1712](https://github.com/ForumHFR/redface2/issues/1712), [#1718](https://github.com/ForumHFR/redface2/pull/1718)).
- `docs/specs/navigation.md` :
  - Drapeaux : swipe d'onglets à volets jointifs, avec la boucle des onglets, les aperçus tirés du cache sans requête réseau, les seuils de sélection, l'interruption et l'arrivée (position gardée quand un swipe rattrapé revient sur l'onglet de départ). La liste des onglets place DT avant Super, comme l'app le faisait déjà ([#1400](https://github.com/ForumHFR/redface2/issues/1400), [#1715](https://github.com/ForumHFR/redface2/pull/1715), [#1717](https://github.com/ForumHFR/redface2/pull/1717), [#1718](https://github.com/ForumHFR/redface2/pull/1718), [#1722](https://github.com/ForumHFR/redface2/pull/1722)) ;
  - Drapeaux : réglage « Revenir en haut au retour d'un sujet », désactivé par défaut, qui ramène l'onglet d'origine en haut dès la validation du retour ([#1418](https://github.com/ForumHFR/redface2/issues/1418), [#1727](https://github.com/ForumHFR/redface2/pull/1727)) ;
  - Topic : swipe de page à volets jointifs, réécrit en sections (capture et tolérance d'angle, aperçu de la vraie page depuis la mémoire ou le cache Room, page anonyme et page authentifiée, sélection, arrivée, enchaînement, défilement sous le volet, relais) ([#1712](https://github.com/ForumHFR/redface2/issues/1712), [#1715](https://github.com/ForumHFR/redface2/pull/1715), [#1717](https://github.com/ForumHFR/redface2/pull/1717), [#1718](https://github.com/ForumHFR/redface2/pull/1718), [#1719](https://github.com/ForumHFR/redface2/pull/1719), [#1722](https://github.com/ForumHFR/redface2/pull/1722)) ;
  - Messages : swipe de page à volets jointifs (aperçu alimenté par la seule RAM de session, sélection au lever du doigt, couverture jusqu'au premier contenu reçu, échec), pincement qui peut prendre le relais d'un swipe, saut vers le message cité décrit par son arrivée ([#1712](https://github.com/ForumHFR/redface2/issues/1712), [#1715](https://github.com/ForumHFR/redface2/pull/1715), [#1717](https://github.com/ForumHFR/redface2/pull/1717), [#1718](https://github.com/ForumHFR/redface2/pull/1718)) ;
  - Messages : en-têtes de mois et d'année dans la liste des conversations, selon le fuseau `Europe/Paris` ([#793](https://github.com/ForumHFR/redface2/issues/793), [#1726](https://github.com/ForumHFR/redface2/pull/1726)).
- `docs/adr/018-mp-cache-disque-opt-in.md` : décision 1 amendée le 12 décembre 2026. Le sujet et les MP partagent la capture du geste, les seuils, les ressorts et les volets ; le lecteur MP sélectionne au lever du doigt validé, que la page soit en cache ou non ; l'aperçu MP ne lit que la RAM de session ; avatars, smileys et images des voisines sont préchargés dans Coil, sans cache disque en MP ([#1712](https://github.com/ForumHFR/redface2/issues/1712), [#1715](https://github.com/ForumHFR/redface2/pull/1715), [#1717](https://github.com/ForumHFR/redface2/pull/1717), [#1718](https://github.com/ForumHFR/redface2/pull/1718)).
- `docs/specs/images.md` : même requête Coil pour les smileys rendus et préchargés, sans géométrie déduite du décodage ; nouvelle section « Préchargement des pages voisines » (`WarmNeighbourMedia` : 16 smileys et avatars puis deux images de contenu par côté, trois chargements partagés, réglage d'affichage pour les seules images de contenu, réseau relu avant chaque chargement, GIF, `PrivateImageHandoff` en MP) ([#1712](https://github.com/ForumHFR/redface2/issues/1712), [#1718](https://github.com/ForumHFR/redface2/pull/1718)).
- `docs/specs/protocol-hfr.md` :
  - préchargement anonyme des pages N−1 et N+1 d'un sujet ; une entrée Room existante évite le GET anonyme ; `ArchitectureKonsistTest` signale une fonction de préchargement d'un ViewModel qui appelle aussi un rafraîchissement ([#1712](https://github.com/ForumHFR/redface2/issues/1712), [#1717](https://github.com/ForumHFR/redface2/pull/1717)) ;
  - clé Room des messages étendue à `(cat, post, page, numreponse)` : chaque page garde sa copie du message repris en tête de la suivante ([#1723](https://github.com/ForumHFR/redface2/issues/1723), [#1724](https://github.com/ForumHFR/redface2/pull/1724)).
- `docs/specs/models.md` : la clé Room `(cat, post, page, numreponse)` sépare le dernier message d'une page de sa copie en tête de la suivante ([#1723](https://github.com/ForumHFR/redface2/issues/1723), [#1724](https://github.com/ForumHFR/redface2/pull/1724)).
- `docs/specs/reading-parity.md` : primitives du swipe partagées par les trois écrans ; lignes « Spoilers et citations repliables » (ex-« Pliage des longues citations » ; l'état déplié est gardé au retour sur une page, comme dans le code et `navigation.md`) et « Préchargement des images de contenu » ; swipe de page horizontal passé en « capture commune » ; zoom pincé et ascenseur mis à jour ; décompte de la matrice à 42 lignes ([#1712](https://github.com/ForumHFR/redface2/issues/1712), [#1715](https://github.com/ForumHFR/redface2/pull/1715), [#1717](https://github.com/ForumHFR/redface2/pull/1717), [#1718](https://github.com/ForumHFR/redface2/pull/1718)).

---

## [0.13.6] - 2026-12-08

**Promotion bêta 0.74.0** : les pages publiques passent à la nouvelle bêta, et les évolutions de specs depuis la bêta 0.70.0 sont tracées ci-dessous.

### Changed

- Pages d'entrée (`README.md`, `AGENTS.md`, `docs/index.md`, `docs/guides/contributing.md`) : état du projet = bêta publique **0.74.0**, canal dev aligné sur la bêta au 08/12/2026. La refonte de la vue Éditeur ([#1417](https://github.com/ForumHFR/redface2/issues/1417)) y figure parmi les livraisons de la phase 4, et la milestone courante devient *Vue · Éditeur 3* ([#1666](https://github.com/ForumHFR/redface2/pull/1666)).
- `docs/specs/roadmap.md` : la plage de livraison de la refonte UI va jusqu'à la bêta **0.74.0**. La refonte de la vue Éditeur est cochée, livrée en bêta 0.70.0, avec ses reliquats en *Vue · Éditeur 3* ; les couleurs configurables répondent à #296, l'aperçu en direct des autres réglages d'affichage reste suivi par #595 ([#1666](https://github.com/ForumHFR/redface2/pull/1666)).
- `docs/adr/003-api-rest-hfr-hybride.md` :
  - lectures de drapeaux limitées à 5 en parallèle par défaut et 10 au maximum, avec un budget de 12 s pour l'inventaire et un autre pour le balayage des épinglés ([#984](https://github.com/ForumHFR/redface2/issues/984), [#1667](https://github.com/ForumHFR/redface2/pull/1667), [#1676](https://github.com/ForumHFR/redface2/pull/1676), [#1684](https://github.com/ForumHFR/redface2/issues/1684)) ;
  - décision 8 : cadence d'actualisation des drapeaux, retour de lecture et pause REST après un refus de HFR ([#1684](https://github.com/ForumHFR/redface2/issues/1684), [#1699](https://github.com/ForumHFR/redface2/pull/1699)).
- `docs/specs/mvi.md` : `FlagRepository.observeCached`, partitions en échec conservées dans Room, retour de lecture qui arme l'actualisation du type affiché ([#1684](https://github.com/ForumHFR/redface2/issues/1684), [#1699](https://github.com/ForumHFR/redface2/pull/1699)).
- `docs/specs/protocol-hfr.md` :
  - profil lu avec la session, en exception bornée à la règle de préchargement anonyme, et table des cookies de session mise à jour ([#1689](https://github.com/ForumHFR/redface2/issues/1689), [#1694](https://github.com/ForumHFR/redface2/pull/1694)) ;
  - messages d'erreur du serveur HFR mieux lus ([#1696](https://github.com/ForumHFR/redface2/issues/1696)) ;
  - balayage des épinglés à un sujet ordinaire par page et pause REST après un refus de HFR ([#1684](https://github.com/ForumHFR/redface2/issues/1684), [#1699](https://github.com/ForumHFR/redface2/pull/1699)).
- `docs/specs/models.md` : `AuthorRoleRepository.getRole` lit le profil avec la session ([#1689](https://github.com/ForumHFR/redface2/issues/1689)).
- `docs/guides/diagnostics.md` : contexte réseau et premier plan d'une actualisation des drapeaux, classes d'erreur de connexion et famille de la liste MP dans le journal ([#984](https://github.com/ForumHFR/redface2/issues/984), [#1668](https://github.com/ForumHFR/redface2/pull/1668)).

---

## [0.13.5] - 2026-11-14

**Promotion bêta 0.70.0** : les pages publiques passent à la nouvelle bêta, et les évolutions de specs depuis la bêta 0.68.0 sont tracées ci-dessous.

### Changed

- Pages d'entrée (`README.md`, `AGENTS.md`, `docs/index.md`, `docs/guides/contributing.md`) : état du projet = bêta publique **0.70.0**, canal dev aligné sur la bêta au 14/11/2026.
- `docs/specs/roadmap.md` : la plage de livraison de la refonte UI va jusqu'à la bêta **0.70.0**.
- `docs/specs/mvi.md` :
  - champ de texte de l'éditeur de post porté par le ViewModel ([#1567](https://github.com/ForumHFR/redface2/pull/1567)) ;
  - accusé d'envoi unique avec offre « Dernière page » prédite, qui garde sa révision après l'échéance ([#1437](https://github.com/ForumHFR/redface2/issues/1437), [#1546](https://github.com/ForumHFR/redface2/pull/1546), [#1627](https://github.com/ForumHFR/redface2/pull/1627), [#1633](https://github.com/ForumHFR/redface2/pull/1633)) ;
  - édition MP ([#1625](https://github.com/ForumHFR/redface2/issues/1625)) ;
  - scellement d'une livraison de citations seulement si toutes les citations sont encore dans le champ ([#1644](https://github.com/ForumHFR/redface2/pull/1644)).
- `docs/specs/navigation.md` : parcours « Modifier » d'un message MP ([#1635](https://github.com/ForumHFR/redface2/pull/1635)) ; la feuille ↺ reste ouverte après « Ignorer » tant qu'il reste des brouillons ([#1645](https://github.com/ForumHFR/redface2/pull/1645)).
- `docs/specs/protocol-hfr.md` : contrat d'édition MP, avec le formulaire et la réponse capturés en réel ([#1634](https://github.com/ForumHFR/redface2/pull/1634), [#1637](https://github.com/ForumHFR/redface2/pull/1637)). Il couvre aussi le repli « Modifier » sur ses propres messages quand HFR ne fournit pas le lien ([#1647](https://github.com/ForumHFR/redface2/pull/1647)).
- `docs/specs/models.md` : modèles d'édition MP sans donnée privée persistée, résultat d'envoi lié au compte ([#1634](https://github.com/ForumHFR/redface2/pull/1634), [#1639](https://github.com/ForumHFR/redface2/pull/1639)).
- `docs/specs/reading-parity.md` : édition de ses messages en MP ([#1635](https://github.com/ForumHFR/redface2/pull/1635), [#1647](https://github.com/ForumHFR/redface2/pull/1647)).
- `docs/adr/016-roborazzi-screenshot-testing.md`, `docs/specs/methodology.md`, `docs/specs/stack.md`, `docs/guides/contributing.md` : Roborazzi en `verify` bloquant, avec des références versionnées, une tolérance nulle et un `record` explicite relu dans la PR ([#1571](https://github.com/ForumHFR/redface2/issues/1571), [#1575](https://github.com/ForumHFR/redface2/pull/1575), [#1636](https://github.com/ForumHFR/redface2/pull/1636), [#1638](https://github.com/ForumHFR/redface2/pull/1638)). Le cache Gradle de la CI est écrit depuis `dev` ([#1623](https://github.com/ForumHFR/redface2/pull/1623)).
- `docs/adr/015-iconographie-boutons-icones.md` : icônes de l'éditeur à 2 dp de trait, icône ↺ `restore_page` ([#1608](https://github.com/ForumHFR/redface2/pull/1608), [#1610](https://github.com/ForumHFR/redface2/pull/1610)).
- `docs/guides/release.md` : garde de la CD contre un APK ou un AAB auquel manquent des modules Hilt ([#1582](https://github.com/ForumHFR/redface2/pull/1582)).

---

## [0.13.4] - 2026-11-03

**Promotion bêta 0.68.0** : alignement des pages publiques sur la nouvelle bêta et traçabilité des évolutions de specs depuis la bêta 0.65.0.

### Changed

- Pages d'entrée (`README.md`, `AGENTS.md`, `docs/index.md`, `docs/guides/contributing.md`) : état du projet = bêta publique **0.68.0**, canal dev aligné sur la bêta au 03/11/2026.
- `docs/specs/roadmap.md` : plage de livraison de la refonte UI étendue jusqu'à la bêta **0.68.0**.
- `docs/specs/mvi.md` : accusé d'envoi unique dans la vue Topic, distinct du rafraîchissement, et offre « Dernière page » restaurable ([#1525](https://github.com/ForumHFR/redface2/pull/1525)).
- `docs/specs/navigation.md` : parcours « Signalement au projet », formulaire intégré accessible depuis les réglages et le menu compte, envoi par MP HFR à XaTriX (formulaire bloqué pour ce compte) et brouillon privé lié au compte ([#1531](https://github.com/ForumHFR/redface2/issues/1531), [#1532](https://github.com/ForumHFR/redface2/pull/1532), [#1534](https://github.com/ForumHFR/redface2/pull/1534)).
- `docs/legal/csae/index.html` : page française et anglaise alignée sur le formulaire intégré, la connexion HFR requise et le recours à l'application mail sans connexion ; distinction avec l'alerte aux modérateurs HFR ([#1532](https://github.com/ForumHFR/redface2/pull/1532)).

---

## [0.13.3] - 2026-10-31

**Promotion bêta 0.65.0** : alignement des pages publiques sur la nouvelle bêta.

### Changed

- Pages d'entrée (`README.md`, `AGENTS.md`, `docs/index.md`, `docs/guides/contributing.md`) : état du projet = bêta publique **0.65.0**, canal dev aligné sur la bêta au 31/10/2026.
- `docs/specs/roadmap.md` : plage de livraison de la refonte UI étendue jusqu'à la bêta **0.65.0**.

---

## [0.13.2] - 2026-09-22

**Promotion bêta 0.62.0** : alignement des pages publiques sur la nouvelle bêta.

### Changed

- Pages d'entrée (`README.md`, `AGENTS.md`, `docs/index.md`, `docs/guides/contributing.md`) : état du projet = bêta publique **0.62.0**, canal dev aligné sur la bêta au 22/09/2026.
- `docs/specs/roadmap.md` : plage de livraison de la refonte UI étendue jusqu'à la bêta **0.62.0**.

---

## v0.13.1 — 2026-09-20

**Parité de sélection et promotion bêta 0.60.0** : cette version consigne le relâchement de sélection partagé entre Topic et MP, puis aligne les pages publiques sur la nouvelle bêta.

### Changed
- `docs/specs/reading-parity.md` : la parité de sélection couvre désormais [#1391](https://github.com/ForumHFR/redface2/issues/1391) ; après un geste plausible, le tap extérieur re-keye le `SelectionContainer`, tandis que `movableContentOf` conserve l'état interne des spoilers, citations repliées et médias.
- Pages d'entrée (`README.md`, `AGENTS.md`, `docs/index.md`, `docs/guides/contributing.md`) : état du projet = bêta publique **0.60.0**, canal dev aligné sur la bêta au 20/09/2026.
- `docs/specs/roadmap.md` : plage de livraison de la refonte UI étendue jusqu'à la bêta **0.60.0**.
- `docs/guides/known-issues.md` : compromis de l'éditeur long explicité (sélection qui suit le doigt, hauteur contrainte en paysage avec clavier) et note ICU alignée sur le hotfix `0.59.4` ([#1414](https://github.com/ForumHFR/redface2/issues/1414)).
- `docs/_config.yml` : footer v0.13.1.

---

## v0.13.0 — 2026-09-13

**Contrat images v1.6 et promotion bêta 0.58.0** : cette version consigne l'entrée du contrat de rendu des images dans le dépôt (audit [#876](https://github.com/ForumHFR/redface2/issues/876), chapeau [#1334](https://github.com/ForumHFR/redface2/issues/1334), 12-13/09/2026) et la passe de fraîcheur des pages d'entrée à la promotion bêta 0.58.0, plus l'hygiène du 08/09 restée en « Unreleased ».

### Added
- `docs/specs/images.md` : contrat normatif du rendu des images dans les posts (topologie bloc/inline, sizing, états anti-CLS, décodage, smileys, interactions), v1.6 avec amendements v1.6-1 à v1.6-13 (plafond d'agrandissement par densité, option A ; dérives D1-D8 ; autorité géométrique et séquençage probe/painter ; Referer et https reho.st ; images http ; client image dédié). Source canonique depuis le 12/09/2026, les versions antérieures vivaient hors dépôt ; référencé depuis `docs/index.md`.

### Changed (promotion bêta 0.58.0, 2026-09-13)
- Pages d'entrée (`README.md`, `AGENTS.md`, `docs/index.md`, `docs/guides/contributing.md`) : état du projet = bêta publique **0.58.0**, canal dev aligné sur la bêta.
- `docs/specs/roadmap.md` : phase 4 requalifiée « bêtas 0.18.0 → 0.58.0 » ; [#1040](https://github.com/ForumHFR/redface2/issues/1040) : les huit lots sont clos (le détail du lot 7 le disait déjà).
- `docs/specs/images.md` : sous-titre aligné sur l'historique (v1.6-1 à v1.6-13, 12-13/09/2026).
- `docs/specs/reading-parity.md` : la sonde d'en-tête est un budget de timeout de 30 s hors terminaison du nettoyage, pas une borne dure.
- `docs/guides/contributing.md` : description réelle du filtre CI doc-only (filtre d'exclusion `every` puis filtre de ré-inclusion `some`), l'affirmation « la dernière règle qui matche gagne » retirée.
- `docs/_config.yml` : footer v0.13.0.

### Changed (hygiène 2026-09-08)
- Pages d'entrée (`README.md`, `AGENTS.md`, `docs/index.md`, `docs/guides/contributing.md`) : état du projet = bêta publique **0.55.0** (2026-09-07), canal dev aligné sur la bêta ; milestone *Vue · Forum 1* ajouté à la liste des milestones de vue.
- `docs/specs/roadmap.md` : phase 4 requalifiée « bêtas 0.18.0 → 0.55.0 » ; jalon « Dogfood rendu smileys (#131 / #175) » coché (clos depuis 05-06/2026, rendu adaptatif livré par #175).
- `docs/guides/known-issues.md` : le compromis F4 (#953) pointe vers son issue de suivi #1323.
- Templates d'issue : labels `feature` / `discussion` (inexistants) remplacés par `enhancement` / `spec, question`.

---

## v0.12.0 — 2026-09-02

**Reality pass** (audit README + docs 2026-09-02, bêta publique 0.50.2, dev 0.52.2) : cette version regroupe les alignements de specs restés en « Unreleased » depuis v0.11.0 et une passe de fraîcheur sur les pages d'entrée.

### Changed (reality pass 2026-09-02)
- `README.md` réécrit : pitch (client en bêta publique, plus « futur »), tableau d'installation par canal, état courant (bêta 0.50.2, dev 0.52.x, pilotage par milestones de vue), liens documentation/HFR, quickstart Docker, gardes machine, méthode, licence.
- `docs/index.md` : état du projet réécrit en quatre points (bêta 0.50.2 remplace 0.41.0, #1040 livré, milestones de vue) ; sommaire des guides complété (installation, release, limitations connues, profiling, icône, capture de fixture).
- `docs/guides/installation.md` réécrit : Play en test ouvert (plus « alpha closed-testing »), dépôt F-Droid avec ses deux apps `.beta` et `.dev`, artefacts GitHub Releases nommés, matrice de cohabitation des identifiants et signatures (seul conflit : Play ↔ APK `redface2-<canal>`).
- `docs/guides/known-issues.md` : entrée « citations en mode connecté » retirée (corrigée par #1092) ; écriture MPStorage requalifiée (opt-in livré, OFF par défaut, POST conditionné au réglage) ; référence de la navigation de recherche corrigée (#894, pas #546).
- `docs/guides/contributing.md` : section « Phase actuelle » remplacée par « Où en est le projet » (bêta 0.50.2, milestones de vue) ; Roborazzi 1.73 ; commentaires du tableau des modules.
- `AGENTS.md` : état du projet et versions, quickstart Docker + commande de validation CI, règle Konsist « material tokens » (types M3 interdits hors core/ui, tests compris, `--rerun` obligatoire), exemples d'attribution `Claude Fable 5.1` / `Claude Opus 5`, note Context7 rendue générique.
- `docs/specs/roadmap.md` : phase 4 requalifiée (refonte UI livrée, extensions non commencées, milestones de phase fermés en 06/2026), #1040 coché livré, participation alignée sur les milestones de vue.
- `docs/specs/stack.md` : Hilt 2.60.1, version catalog existant ; `docs/guides/rationale.md` : décompte réel des modules (18 inclus) ; `docs/guides/naming.md` : statut du nom.
- `docs/_config.yml` : description du site et footer v0.12.0.

### Changed (alignements depuis v0.11.0)

- ADR-013, architecture, roadmap et matrice de parité alignées sur le substrat Room dormant du
  contenu MP : schéma 17, ordre RAM → Room opt-in → réseau obligatoire, verrou commun aux accès et
  purges, éviction cinq pages, réconciliation au démarrage et prérequis sécurité avant activation UI.
- `protocol-hfr.md` et `models.md` alignés sur les sondages réels : formulaire de vote transitoire,
  contrats `vote.php` et `close_sondage.php`, vote blanc, expiration et clôture irréversible.
- Rôles du staff et compte « Modération » documentés depuis leurs deux sources HFR publiques, avec
  rendu partagé Topic/MP et rôles distincts (modérateur, admin, supadmin, développeur, architecte).
- `navigation.md` aligné sur les deep links HFR entrants : résolution dans `RedfaceApp` et identifiant
  monotone par livraison pour accepter un nouveau tap sans rejouer l'intent lors d'une recréation.
- Migration Room 17 → 18 documentée avec la persistance du marqueur structurel « Modération » dans
  les caches de posts Topic et MP.
- Matrice de parité Topic ↔ MP complétée pour les marqueurs Modération et rôles staff : 31 fonctions
  livrées sur 34, 2 non applicables par nature et 1 encore absente faute de preuve serveur.

---

## v0.11.0 — 2026-07-05

**Reality pass** (audit repo 2026-07-05) + rattrapage du lockstep : cette version regroupe les évolutions de specs restées en « Unreleased » depuis v0.10.8 (entrées Phase 2 ci-dessous) et les corrections d'état Phase 3/4.

### Changed (reality pass 2026-07-05)
- État courant corrigé partout (README, `docs/index.md`, `AGENTS.md`, `contributing.md`) : bêta **0.18.0**, refonte Drapeaux #603 **livrée**, refonte Topic #604 en cours (vagues 1-4 livrées en dev 0.19.x→0.24.x).
- `navigation.md` / `mvi.md` : vue Drapeaux post-#603 — retrait par **appui long** (`FlagActionsSheet`), le **swipe horizontal change d'onglet** (#660, l'ancien swipe-to-remove documenté était devenu faux), Super = super-favoris **locaux** (ADR-017, plus un placeholder), sheet « Affichage » ouvert depuis la top bar / config rapide ; notes d'état #603/#604 en tête des sections Drapeaux et Topic.
- `contributing.md` : couverture Roborazzi réelle (`:core:ui` uniquement — la mention `:feature:topic` était fausse), Kover **non branché** (proposé par la RFC #761), module `:feature:profile` ajouté à l'arborescence.
- `AGENTS.md` : MockK/Robolectric « pas encore consommés » corrigé (consommés partout), localisation des tags `[enforced]`/`[advisory]` (methodology.md, pas contributing.md), arborescence `docs/guides/` complétée, ligne d'attribution Claude rendue générique (`Claude <modèle>`).
- ADR-001 : amendement — le décompte omettait `:feature:flags` ; réel = **17 modules** (8 core + 9 features).
- `roadmap.md` : cases #603 (livrée) et #605 (hygiène exécutée, requalifiée en ombrelle) cochées.

### Contexte Phase 2 (entrées accumulées, inchangées)

Phase 2 finish (#206/#214) — create-topic : succès correctement classé et sujet créé mis en évidence dans la liste d'arrivée. Phase 2G-B (#150 suite) — recherche HFR alignée sur le formulaire réel : choix Titres+messages/Titres/Messages, parsing du lien « Dernier message correspondant » quand HFR fournit un `numreponse`, pivot catégories rendu comme un scope secondaire. Phase 2G-A (#150 partiel) — recherche HFR réelle dans les titres de topics (`forum1.php?recherches=1&...`), parser pivot/single/multi/no-results, écran Recherche fonctionnel avec navigation vers le topic. Phase 2F-C (#11 partiel) — picker smileys symétrique sur `TopicFormScreen` (Edit FP + New topic). Phase 2F-B (#11 partiel) — picker smileys dans l'éditeur (bottom-sheet Material 3, onglet Standard 25 builtins HFR + onglet Wiki live via `message-smi-mp-aj.php`). Phase 2E (#149) création de topic + follow-up Phase 2B-B (#144) déjà mergés décrits plus bas.

### Added (Phase 2 finish #206/#214)
- `ReplySubmitResponseParser` reconnaît le succès create-topic réel « Votre message a été posté avec succès ! » via la fixture live `write_create_topic_success_response.html`. Cette réponse refresh vers `liste_sujet-1.htm` et ne contient aucun topic id : `NewTopicSubmitResult.Success(newTopicId = null, newNumreponse = null)` est le comportement normal.
- Le workaround #206 remplace la navigation directe impossible : après création, `TopicFormEffect.NewTopicCreated.subject` est propagé jusqu'à `CategoryRoute.highlightTitle`, puis `ForumCategoryScreen` met en évidence la ligne dont le titre correspond exactement au sujet posté sur la page/sous-catégorie d'arrivée.
- `ReplySubmitResponseParser` continue d'extraire `topicId`, page et `numreponse` depuis les refresh URLs `sujet_{topicId}_{page}` des flux reply / quote / edit, avec `SUJET_SEGMENT_REGEX` ancré (`(?<![a-z_])sujet_(\d+)_(\d+)`).

### Added (Phase 2G-B #150 suite)
- `SearchTextScope` (`TitlesAndPosts`, `TitlesOnly`, `PostsOnly`) plumbé de `SearchUiState` jusqu'à `HfrClient.searchTopics(...)`. Le défaut mobile devient `titre=3` (titres + messages), avec `orderSearch=0` pour trier par date du message correspondant.
- `SearchResultParser` lit le second lien HFR `forum2.php?...page=N&numreponse=M` et l'extrait `.citation` « Dernier message correspondant » quand une recherche contenu le fournit. Les résultats titre restent honnêtement `page=null`, `numreponse=null`, `matchedExcerpt=null`.
- Écran Recherche : chips de scope textuel, pivot catégories horizontal avec texte d'aide, lieu du résultat (`cat/subcat`) dans chaque carte, extrait du message correspondant quand disponible, placeholder sur les filtres auteur/date/pagination à venir.

### Fixed (Phase 2G-B #150 suite)
- Le pivot catégories HFR n'est plus présenté comme une liste principale verticale : il est explicité comme un sélecteur de périmètre qui relance la même recherche dans une catégorie.
- Le contrat fixtures 2G-B est corrigé : la fixture HTML était bonne, mais son `.source.txt` niait à tort le `numreponse` présent dans le second lien.
- Les libellés et KDoc ne parlent plus de « recherche titre seulement » quand le comportement 2G-B couvre aussi les résultats contenu et le scroll vers `numreponse`.
- Le changement de mode Titres + messages / Titres / Messages conserve la catégorie HFR déjà sélectionnée via le pivot.

### Added (Phase 2G-A #150 partiel)
- Modèles `:core:model/search/` : `SearchRequest`, `SearchCategoryScope` (sealed All|Category), `SearchResultPage`, `SearchPivotCategory`, `SearchTopicResult`. Honest schema : `numreponse`/`page` `null` quand HFR ne porte pas le post précis.
- `SearchResultParser` (`:core:parser/search/`) : 4 shapes supportées (no-results `.hop`, pivot single, pivot multi, explicit cat), strip NBSP du `lastReplyAt`, regex `\d+\*hfr.inc` pour les options pivot (forward-compat), détection lock via `td.sujetCase3 img[src$=lock.gif]`, fallback `topicId` via `title="Sujet n°…"`.
- `HfrClient.searchTopics(...)` : endpoint **anonymous** vers `/forum1.php?recherches=1&...`, paramètres exhaustifs (`titre`, `orderSearch`, `daterange=2`, etc.) avec date injectée pour testabilité, pas de cookies auth.
- `SearchRepository` (`:core:domain`) + `DefaultSearchRepository` (`:core:data`) + module Hilt. `Clock` injecté pour le `LocalDate.now(clock)`. `withContext(ioDispatcher)` autour de l'IO + parse. Catch `IOException` qui rebrande l'erreur pour stripper l'URL HFR (qui contiendrait `search=<query>` en clair).
- `:feature:search` devient un vrai écran MVI : `SearchUiState`, `SearchIntent` (QueryChanged/Submit/Retry/CategorySelected), `SearchViewModel` (cancel-previous-job, retry avec dernière query soumise, pas la valeur courante du champ), `SearchScreen` Compose (champ + bouton + IME Search + AssistChip pivot + Card résultats + loading/error/empty/idle).
- Navigation : `SearchRoute` câblé sur `TopicRoute(cat, post, page, scrollTo)` ; les résultats titre ouvrent page 1, les résultats contenu utilisent le `numreponse` si HFR le fournit.

### Tests (Phase 2G-A)
- `SearchResultParserTest` : 7 cas sur les 4 fixtures (no-results, pivot single, pivot multi, explicit cat) + NBSP normalisation + ParseException quand aucun cat exploitable + `requestedPage` ignorée si pager présent.
- `DefaultSearchRepositoryTest` : 5 cas sur MockK — cat=null encode vide, `Category(10)` passe 10, date du `Clock`, no-results sans throw, `IOException` rebrandée sans leak query.
- `SearchViewModelTest` : 8 cas — QueryChanged, Submit blank no-op, Submit success, no-results sans erreur, IOException → Network kind, Retry réutilise la dernière soumission (pas la field value), CategorySelected re-scope, cancel-previous-job sur submit concurrent.

### Added (Phase 2F-C #11 partiel)
- `TopicFormState` reçoit `smileyPicker: SmileyPickerState` et `userId: Int?` (mêmes types sealed que `PostEditorState`, pas de fork).
- `TopicFormIntent` ajoute `SmileyPickerOpened`, `SmileyPickerDismissed`, `SmileySearchQueryChanged(query)`, `SmileySelected(token)`.
- `TopicFormViewModel` injecte `SmileyRepository`, applique le même debounce 300 ms / gate `query.length > 2` / identity guard que `PostEditorViewModel`, hydrate `userId` depuis `TopicForm.userId` (anti-clobber sur refetch silencieux).
- `TopicFormScreen` affiche le bouton « Smileys » à côté de la toolbar BBCode et monte `SmileyPickerSheet` en sibling du contenu scrollable, pour les deux modes (`Edit FP`, `New topic`).
- Insertion via `insertBbcodeToken(...)` partagé avec le post-level editor ; preview re-parse si visible ; sheet se ferme automatiquement.

### Tests (Phase 2F-C)
- `TopicFormViewModelTest` : nouveaux cas pour le picker — open transition, dismiss + cancel in-flight, threshold gate (≤ 2 → no call), debounce + userId hydraté, fallback `user_id=0`, Error path, insertion + preview refresh + fermeture, race-condition guard sur deux queries successives, same-query identity guard, anti-leak diagnostics, couverture mode `New` pour vérifier le câblage symétrique.

### Added (Phase 2F-B #11 partiel)
- Nouveau modèle `EditorSmiley(token, imageUrl, source)` + enum `EditorSmileySource.BUILTIN/WIKI` dans `:core:model`. Traverse parser → repository → ViewModel → UI sans transformation.
- Constante `BUILTIN_HFR_SMILEYS` (25 entrées dérivées de la fixture `write_reply_form_open_topic.html`) pour l'onglet Standard. Pas d'invention de codes, source = capture HFR réelle.
- `SmileySearchParser` (`:core:parser/smiley/`) qui parse le fragment HTML retourné par `GET /message-smi-mp-aj.php`. Dédup par `(token, url)`, accepte fragment, tolère `title` fallback quand `alt` absent. Fixture `smiley_search_jap.html` capturée 2026-05-22 (anonyme, `user_id=0`) — couvre les variants critiques : tokens avec espaces (`[:haha jap]`), underscores (`[:menkahoure_4]`), tirets (`[:55-]`), variantes `:N` (`[:eneytihi:5]`).
- `SmileyUserIdExtractor` regex sur `find_smilies_timer('hfr.inc', N)` côté `ReplyFormParser` + `TopicFormParser`. Plumb dans `ReplyForm.userId: Int?` et `TopicForm.userId: Int?` (default `null` = anonyme, fallback `0` côté repo).
- `HfrClient.getSmileySearch(userId, query)` GET sur l'endpoint wiki — route via le client **anonymous** (l'endpoint accepte `user_id=0` et le query du user n'a pas à fuir dans les cookies authentifiés).
- `SmileyRepository` (`:core:domain`) + `DefaultSmileyRepository` (`:core:data`) + module Hilt `SmileyRepositoryModule`. `withContext(ioDispatcher)` autour de l'appel HFR + parsing. Diagnostics anti-leak : pas de `query` complet en clair, seulement la longueur.
- `insertBbcodeToken(token, text, selectionStart, selectionEnd, surroundWithSpaces = true)` helper pur dans `BbcodeFormatter.kt`. Reproduit la convention `putSmiley` JS du composer HFR (`" $token "`). Caret après le fragment inséré. Cas testés : insertion simple `:jap:`, `;)`, perso avec espace `[:haha jap]`, variante `[:eneytihi:5]`, autour d'une sélection (remplacement), `surroundWithSpaces = false`, hors-range clamp.
- `PostEditorState.smileyPicker: SmileyPickerState` (Hidden / Open(query, WikiSearchState.Idle|Loading|Results|Error)) + `userId: Int?` propagé depuis `ReplyForm.userId`. Anti-clobber sur `userId` (non écrasé par un refetch).
- `PostEditorIntent` ajoute `SmileyPickerOpened`, `SmileyPickerDismissed`, `SmileySearchQueryChanged(query)`, `SmileySelected(token)`. `PostEditorViewModel` debounce 300 ms aligné sur `find_smilies_timer` (`/compressed/message.js`), cancel-on-next-query, gate `query.length > 2`.
- `SmileyPickerSheet` (`ModalBottomSheet` Material 3) : onglet Standard via `LazyVerticalGrid` sur `BUILTIN_HFR_SMILEYS`, onglet Wiki avec champ recherche + lifecycle `Idle/Loading/Results/Error/Empty`. `AsyncImage` Coil pour le rendu. Tap smiley → `insertBbcodeToken` → fermeture du sheet. `contentDescription` localisée par smiley (« Insérer :jap: »).
- Bouton « Smileys » à côté de la toolbar BBCode dans `PostEditorScreen` (Reply/Quote/Edit). Le `TopicFormScreen` (Edit FP / New topic) reste sans picker pour cette PR — câblage symétrique à faire dans une PR suivante.
- Strings localisées FR (`feature/editor/src/main/res/values/strings.xml`) : `editor_smiley_*` (open / title / tab_standard / tab_wiki / search_label / search_hint / search_loading / search_empty / search_error / insert_description).

### Tests (Phase 2F-B)
- `SmileySearchParserTest` : 8 cas sur la fixture réelle + 2 cas synthétiques (drop entries sans alt/src, fallback title, fragment vide).
- `BbcodeFormatterTest::insertBbcodeToken` : 7 cas (builtin, perso espacé, variant `:N`, autour de sélection, sans surround, clamp hors-range).
- `PostEditorViewModelTest` : 7 cas pour le picker (open transition, dismiss, threshold court-circuit, debounce + appel repo, Results, Error, SmileySelected insertion + close).
- Acquis cumulés intacts : `withContext(ioDispatcher)`, redaction `hash_check`, anti-clobber draft.

### Hors scope (différé)
- Favoris / récents / sync MPStorage.
- Upload nouveau smiley perso.
- GIFs externes / providers.
- Catalogue offline 34k.
- WebView contournement.
- Smiley picker dans `TopicFormScreen` (Edit FP / New topic) — symétrique mais non livré ici pour limiter le scope.
- Bump version, tag, release.

---

Phase 2E (#149) — création de topic : un compte authentifié peut créer un sujet depuis Redface 2 sans navigateur. Et follow-up Phase 2B-B (#144) déjà mergé décrit plus bas.

### Added (Phase 2E #149)
- Nouveau contexte topic-level `NewTopicContext(cat: Int, entrySubcat: Int?)` (`:core:model/write/`). `entrySubcat` = chip d'arrivée (`null` sur « Toutes ») ; le subcat final part au submit via un paramètre distinct (dropdown).
- Nouveau résultat `NewTopicSubmitResult.Success/Failure` distinct de `ReplySubmitResult` (la création renvoie `newTopicId`/`newNumreponse` plutôt qu'un `targetPage`). Les deux ids restent `null` tant que la fixture succès dédiée n'est pas capturée — le classifier reply est réutilisé sans inventer un parser d'URL hypothétique.
- `TopicFormParser` expose désormais `parseEditFirstPost(html)` (contrat strict #166 préservé) ET `parseNewTopic(html)` (accepte un `<select>` sans option `selected`, ce que HFR sert pour un nouveau topic). Le cœur `parseTopicForm(html, actionSelector, requireSelectedSubcat)` est factorisé. `TopicForm.selectedSubcat` devient nullable.
- `HfrClient.getNewTopicForm(cat, entrySubcat)` GET `message.php?...&sondage=0&owntopic=0&new=0` ; `HfrClient.submitNewTopic(formBody)` POST `bddpost.php?config=hfr.inc`.
- `TopicFormRepository` enrichi de `fetchNewTopicForm` + `submitNewTopic`. Body POST : `sujet`, `subcat=<selectedSubcat>`, `content_form`, `cat`, `from_subcat=<hiddenFields["from_subcat"] ?: context.entrySubcat>`, `post=""`, `numreponse=""`, `numrep=""`, `page=1`, `verifrequet=1100`, `hash_check`. Filtres `password`, `delete`, poll keys (single source of truth `TopicPollForm.fields`, contrat #166). Diagnostics anti-leak : pas de `hash_check`, pas de contenu, pas de sujet complet, pas de `refreshUrl` complet.
- `TopicFormViewModel` mode-aware : `init` route vers `loadNewTopicFormIfPossible()` en mode New ; `canSubmit` mode-aware (FP / New) ; `subjectHydratedFromServer` et `draftHydratedFromServer` initialisés à `true` dès l'init en mode New (l'utilisateur écrit du neuf — un refetch silencieux ne doit jamais clobber sa saisie) ; override `selectedSubcat = request.subcat` quand `form.selectedSubcat == null` (cas New) ; nouvel effect `TopicFormEffect.NewTopicCreated`.
- `TopicFormScreen` mode New fonctionnel : sujet writable, dropdown sous-catégorie Material 3 (l'option « Aucune » est filtrée — la wire submit refuse `subcat=""`), draft BBCode + toolbar #144, options signature/smileys/email, bannière d'erreur. Toast `editor_new_topic_created` quand la création réussit sans `newTopicId` extractible.
- `ForumCategoryScreen` reçoit un nouveau paramètre `onCreateTopic: (cat, subcat?) -> Unit` et expose un FAB Material 3 « Nouveau topic » uniquement en `AuthState.Authenticated` (observé via `AuthRepository.observeAuthState()` injectée dans `CategoryViewModel`).
- Navigation : `CategoryRoute` pousse `TopicFormRoute(mode = New, cat, subcat)`. La capture live #214 prouve que HFR ne renvoie pas d'id sur un create réussi ; `NewTopicCreated` revient donc sur `CategoryRoute(cat, subcat = subcat-final, page = 1, highlightTitle = sujet-posté)` pour refresh la liste et mettre en évidence le sujet créé. La branche `newTopicId != null` reste défensive si HFR changeait un jour son refresh.

### Tests (Phase 2E)
- `TopicFormParserTest` (+3 cas) : `parseNewTopic` happy path sur `write_create_topic_form_android_cat.html`, `parseNewTopic` accepte la variante anonyme (`isAnonymous = true`), `parseEditFirstPost` refuse la fixture create (split d'action `bddpost.php` vs `bdd.php` pinné).
- `DefaultTopicFormRepositoryTest` (+5 cas) : GET URL avec / sans `entrySubcat`, POST body complet (sujet/subcat/from_subcat/post=""/numreponse=""/numrep=""/options), options absentes quand toggle off, refus form anonyme avec `LoginRequired`, diagnostics anti-leak hash_check/sujet/contenu/refreshUrl.
- `TopicFormViewModelTest` (+7 cas New) : hydratation choices sans toucher sujet/draft, fallback `selectedSubcat = request.subcat`, submit désactivé sans subcat, forwarding subject/draft/subcat/options, `NewTopicCreated` avec ids, refetch `InvalidHashCheck` sans clobber, refus form anonyme.
- `CategoryViewModelTest` : injection `AuthRepository` ajoutée à 16 tests existants (fake retournant `Anonymous` par défaut — `canCreateTopic = false`).
- Fixtures `write_create_topic_form_android_cat.html` + `write_create_topic_anonymous_form.html` + `write_reply_success_response.html` dupliquées dans `core/data/src/test/resources/fixtures/` avec leur `.source.txt` (les tests `:core:data` ne lisent pas `:core:parser/test/resources`).

### Hors scope (différé)
- Sondage actif à la création (`have_sondage` + answers + dates).
- Upload images / médias / picker smileys (#11).
- Capture d'une fixture succès Create dédiée : tant qu'elle manque, `Success.newTopicId / newNumreponse` restent `null` et la navigation tombe sur le rafraîchissement de catégorie + Toast.

---

## Phase 2B-B (#144) — polish toolbar BBCode (déjà mergé via PR #168, gardé ici pour le prochain bump)

Action couleur livrée, listes documentées hors scope, preview locale gardée non bloquante.

### Added
- `BbcodeAction.Color(colorHex)` (sealed interface, remplace l'ancien `enum class BbcodeAction`). Contrat HFR `[#RRGGBB]…[/#RRGGBB]` — la balise fermante reprend le hex, jamais `[/color]`.
- Palette couleur dans `BbcodeToolbar` (chip Couleur + `DropdownMenu` Material 3, swatches MVP : rouge / bleu / vert / orange / gris). Pas de picker hex libre (différé pour limiter la validation côté UI).
- Labels localisés dans `core/ui/src/main/res/values/strings.xml` (`bbcode_action_color`, `bbcode_action_color_menu_description`, `bbcode_color_{red,blue,green,orange,grey}`).

### Tests
- `BbcodeFormatterTest` : Color wrap sur sélection non vide / sélection vide / texte au milieu, validation hex (reject malformé + reject sans `#`), accept lowercase hex.
- `BbcodeContentParserTest` : `[list][*]a[*]b[/list]` survit verbatim sans crash (les listes ne sont pas modélisées dans l'AST en Phase 2B-B).
- `BbcodeColorRoundTripTest` (placé dans `:app/test` parce que c'est le seul module dont le graphe Gradle réunit `:core:ui` et `:core:parser` — `:core:ui` ne dépend pas de `:core:parser` et vice-versa) : la palette toolbar émet du BBCode que `BbcodeContentParser` reparse en `PostInline.Color` avec le hex normalisé.

### Changed
- `BbcodeAction` : `enum class` → `sealed interface` avec `data object` pour chaque action fixe et `data class Color(colorHex)` pour la couleur. Les call-sites `BbcodeAction.Bold`, etc., restent source-compatibles.
- `docs/specs/mvi.md` : précise que la preview locale reste synchrone et non bloquante en Phase 2B-B ; preview serveur `apercu.php` reportée tant qu'aucune divergence HFR n'apparaît.
- `docs/specs/roadmap.md` : Phase 2 toolbar — couleur cochée ; listes reportées (parser ne modélise pas `[list]/[*]` mais les garde lisibles).

### Hors scope (différé)
- Listes BBCode dans l'AST + bouton liste : nécessite parser + renderer + fixtures coordonnés (re-évalué en Phase 4).
- Picker smileys / smileys perso / upload images : #11.
- Preview serveur `apercu.php` : reportée tant qu'aucune divergence HFR ne le justifie.
- Tests Compose UI instrumentés : `ui-test-junit4` non câblé en CI ; couverture comportementale assurée par JVM purs (formatter + parser + round-trip).

---

## v0.10.8 — 2026-05-21

App patch 0.3.8 (build v48) — follow-up Codex review de #165 (Phase 2D-B Edit FP) : trois risques résiduels durcis avant de poursuivre Phase 2E. Pas de nouvelle feature utilisateur ; build alpha de stabilisation.

### Changed
- `TopicFormViewModel` hydrate désormais `subject` et `draft` indépendamment via `subjectHydratedFromServer` + `draftHydratedFromServer` (au lieu d'un unique `formHydratedFromServer` all-or-nothing). Sur un fetch lent, modifier un seul des deux champs avant la réponse n'empêche plus l'autre d'être hydraté depuis le form HFR. Anti-clobber `InvalidHashCheck` toujours préservé.
- `TopicFormParser` refuse désormais le parse quand aucune option `<option selected …>` du `<select name=subcat>` n'a un id > 0 — y compris quand l'option « Aucune » est l'unique `selected`. Auparavant le parser tombait sur la première option valide, ce qui pouvait re-catégoriser silencieusement le topic au submit.
- `TopicFormParser.collectInputs` exclut désormais les noms du bloc sondage (`have_sondage`, `textreponse0..10`, `allowvisitor`, `max_votes`, `jour`/`mois`/`annee`/`heure`/`minute`) : `TopicPollForm.fields` devient l'unique source de vérité, et quand `have_sondage` est absent ou non coché aucun champ poll ne sort vers le wire. Quand le sondage est actif, `parsePoll` réémet lui-même `have_sondage=1` dans `fields`.

### Tests
- `TopicFormViewModelTest` : trois cas ajoutés via `formGate` — saisie sujet pré-fetch, saisie draft pré-fetch, et refetch silencieux après `InvalidHashCheck` qui ne clobber ni le sujet ni le draft.
- `TopicFormParserTest` : pin l'absence des noms poll dans `hiddenFields` sur la fixture sans sondage ; deux cas synthétiques pour le subcat fail-safe (aucune option `selected`, « Aucune » sélectionnée) ; un cas synthétique pour le passthrough poll actif via `TopicPollForm.fields`.
- `DefaultTopicFormRepositoryTest` : pin l'absence de tout champ poll sur le wire quand `have_sondage` est unchecked ; nouveau cas synthétique qui prouve qu'un sondage actif est forwardé exactement une fois (pas zéro, pas deux).

---

## v0.10.7 — 2026-05-21

App patch 0.3.7 (build v47) — Phase 2D-B : édition du premier post d'un topic owned (#148). Le `TopicFormScreen` placeholder devient un écran fonctionnel pour `TopicFormMode.EditFirstPost` ; `TopicFormMode.New` (Phase 2E #149) reste en attente. Édition active du sondage : reportée — Phase 2D #148 préserve les champs sondage verbatim sur le wire mais l'UI signale honnêtement qu'aucune mutation poll n'est implémentée tant qu'on n'a pas de fixture avec sondage existant.

### Added
- Nouveau modèle `EditFirstPostContext(cat, subcat, topicId, page, numreponse)` avec guards `page == 1`, `subcat > 0`, `topicId > 0`, `numreponse > 0`.
- `TopicForm` topic-level (sujet + select subcat + poll + options) et `TopicFormSubcategoryChoice` / `TopicPollForm` companion classes.
- Interface `:core:domain/write/TopicFormRepository` + impl `:core:data/write/DefaultTopicFormRepository` qui réutilise `HfrClient.getEditPostForm` + `submitEditPost` ; le contrat divergent (sujet, subcat changeable, poll préservé) justifie la séparation côté repository.
- Nouveau parser `:core:parser/write/TopicFormParser` qui extrait `sujet`, `subcat` selected + choix complet du `<select>`, `MsgIcon` checked, options, et préserve les champs sondage (`textreponse0..10`, `allowvisitor`, `max_votes`, `jour`/`mois`/`annee`/`heure`/`minute`) sans les muter. Filtre dur : `password` et `delete` (le checkbox « Effacer l'intégralité du sujet ») ne sortent jamais.
- `TopicPageParser` calcule maintenant `Topic.isFirstPostOwner = (page == 1 && firstPost.isEditable)` — le bouton FP ne s'affiche que là où HFR a réellement rendu le lien edit.
- `TopicScreen.onEditFirstPost` callback propagé jusqu'à `RedfaceNavigation` ; bouton OutlinedButton « Modifier le premier message » sobre dans `TopicHeaderCard` quand l'action est autorisée.
- `TopicFormRoute` étendu avec `page` + `numreponse` ; nouveau `TopicFormRequest` feature/editor.
- `TopicFormViewModel` + `TopicFormScreen` Compose complet : sujet writable, subcat affichée (re-catégorisation in-place forwardée mais UI sans dropdown pour le MVP), draft BBCode avec toolbar + preview, 3 toggles signature/smileys/email comme `PostEditorScreen`, banner d'erreur, anti-clobber `formHydratedFromServer` + `optionsHydratedFromForm`.
- `SubmitSucceeded(targetPage, scrollTo)` : edit FP émet `scrollTo = numreponse` pour que la navigation scrolle vers le post édité après refresh.

### Changed
- `docs/specs/models.md` documente `EditFirstPostContext` + `TopicForm` + `TopicFormSubcategoryChoice` + `TopicPollForm`.
- `docs/specs/navigation.md` met à jour `TopicFormRoute` + signature `TopicScreen` (ajout `onEditFirstPost`) + `TopicFormScreen` (request + onSubmitSucceeded).
- `docs/specs/mvi.md` statut Phase 2D devient « Reply + Quote + Edit post + Edit FP MVP livrés » ; `TopicFormScreen` n'est plus placeholder pour `EditFirstPost`.
- `docs/specs/roadmap.md` coche Edit FP MVP (#148).

### Tests
- `TopicFormParserTest` : extraction sujet, subcat selected + 3 choix attendus (Android 562 non sel, Divers 388 sel), MsgIcon=1, signatureEnabled=true / smileyDisabled=false / emaill=false, `delete`+`password` absents, hash_check parsé.
- `DefaultTopicFormRepositoryTest` : GET URL contient `numreponse`, POST sur `bdd.php` avec `sujet`/`subcat`/`content_form`/`numreponse`/`numrep=""`, `delete`/`password` jamais transmis, poll fields préservés.
- `TopicPageParserTest` : `isFirstPostOwner = true` sur synthétique page=1 + premier post editable ; `false` sur page=2 même avec edit link.
- `TopicFormViewModelTest` : init hydrate sujet + draft + options ; refetch silencieux ne clobber pas saisie utilisateur ; submit appelle repository avec valeurs courantes ; success émet `SubmitSucceeded(targetPage, scrollTo = numreponse)`.

---

## v0.10.6 — 2026-05-20

App patch 0.3.6 (build v46) — Phase 2D-A : édition d'un post existant appartenant au compte authentifié. Réutilise le socle Phase 2C (parser de formulaire, options par post, `SubmitSucceeded`) avec un `EditPostRepository` distinct du `ReplyRepository`. Edit FP (#148), suppression, création de topic (#149) restent en attente.

### Added
- `PostEditorMode.Edit` est désormais fonctionnel. `PostEditorViewModel` injecte `EditPostRepository` en plus de `ReplyRepository` et route `loadEditFormIfPossible` + `editPostRepository.submitEditPost` quand le mode est Edit.
- Nouveau modèle `EditPostContext(cat, subcat, topicId, page, numreponse)` avec guards `subcat > 0`, `topicId > 0`, `numreponse > 0`.
- Interface `:core:domain/write/EditPostRepository` + impl `:core:data/write/DefaultEditPostRepository`. Partage `ReplyForm`, `ReplyFormOptions`, `ReplySubmitResult` et les deux parsers avec `ReplyRepository`.
- `HfrClient` ajoute `getEditPostForm(cat, subcat, post, page, numreponse)` (GET `message.php?…&numreponse={N}`) et `submitEditPost(formBody)` (POST `bdd.php?config=hfr.inc`).
- `TopicPageParser` détecte `Post.isEditable` et `Post.isOwnPost` depuis la toolbar HFR (`<a href="…message.php?…&numreponse={N}">`). Scope strict à `POST_TOOLBAR_LEFT` — un lien `message.php?…&numreponse=…` dans le body d'un post ne promeut pas le post à éditable.
- `ReplyFormParser` accepte désormais `action*=bdd.php` en plus de `action*=bddpost.php`. `ReplySubmitResponseParser` reconnaît le succès edit (« Votre message a été édité avec succès »).
- `PostEditorScreen` : bouton « Modifier » sur chaque post éditable (à côté de « Citer »), masqué sinon. Callback `onEdit(subcat, page, numreponse)` propagé depuis `TopicScreen` → `RedfaceNavigation`.
- `PostEditorEffect.SubmitSucceeded(targetPage, scrollTo)` étendu : edit shippe `scrollTo = numreponse` pour que la nav refresh la page topic et scrolle vers le post édité. Reply / quote restent à `scrollTo = null` (refresh ancré `#bas`).

### Changed
- `ReplyRepository.submitReply` et `EditPostRepository.submitEditPost` exposent `options: ReplyFormOptions = ReplyFormOptions()` avec valeur par défaut — compat ascendante préservée.
- `DefaultEditPostRepository.buildEditFormBody` filtre explicitement le champ `delete=1` que HFR expose sur le formulaire edit. Suppression hors scope du MVP — un futur slice destructive devra l'activer explicitement.
- `docs/specs/mvi.md`, `docs/specs/navigation.md`, `docs/specs/roadmap.md` : statut « Reply + Quote + Edit post MVP livrés ».

### Tests
- `ReplyFormParserTest` : nouveau test `accepts edit form whose action targets bdd_php` (extraction `numreponse`, `delete` absent).
- `ReplySubmitResponseParserTest` : nouveau test `edit success uses the matching French sentence and surfaces the refresh URL`.
- `TopicPageParserTest` : 2 nouveaux tests synthétiques (`isEditable` détecté depuis la toolbar, ignoré quand le lien `numreponse=…` vit dans le body).
- `DefaultEditPostRepositoryTest` (nouveau fichier) : GET edit form URL, POST `bdd.php` body, options POST, `delete` jamais transmis.
- `PostEditorViewModelTest` : 4 nouveaux tests Edit (init fetch + hydratation draft, submit appelle `EditPostRepository`, success surface `scrollTo = numreponse`, reply success conserve `scrollTo = null`).

---

## v0.10.5 — 2026-05-19

App patch 0.3.5 (build v45) — fix radio/checkbox parser + UI options post.

### Fixed
- `ReplyFormParser` respecte la sémantique browser : `<input type="radio|checkbox">` sans `checked` est ignoré. Avant ce fix, le POST shippait `MsgIcon=16` (`:heink:`) au lieu du défaut HFR `1` (icône normale) parce que l'itération laissait la dernière radio gagner. Et les 3 checkboxes options (`signature`, `smiley`, `emaill`) étaient transmises avec `value=1` quel que soit leur état coché.
- `ReplyForm.msgIcon: String?` + `ReplyForm.options: ReplyFormOptions` exposent les défauts HFR lus depuis les attributs `checked`. Le `MsgIcon` UI picker reste hors scope (Phase 2D si demande utilisateur).

### Added
- 3 toggles « Options du message » dans `PostEditorScreen` : « Activer votre signature », « Désactiver les smilies », « Activer la notification par email du sujet ». Hydratés depuis `ReplyForm.options` (lecture `checked` HFR) au premier load. Un refetch silencieux après `InvalidHashCheck` n'écrase pas un toggle utilisateur — même règle anti-clobber que `draftHydratedFromForm`, mémorisée via `optionsHydratedFromForm`.
- 3 nouveaux `PostEditorIntent` : `ToggleSignature(enabled)`, `ToggleSmileyDisabled(disabled)`, `ToggleEmailNotification(enabled)`.
- `DefaultReplyRepository.buildFormBody(options: ReplyFormOptions)` POSTe `signature=1` / `smiley=1` / `emaill=1` uniquement quand le toggle correspondant est ON (sinon le champ est entièrement omis, comme un browser le ferait). `emaill` (double `l`) est la typo HFR conservée verbatim.
- Variante fixture `write_reply_form_signature_checked.html` (patch local de `write_reply_form_open_topic.html` : ajout `checked="checked"` sur l'input signature) pour pinner le cas nominal HFR « signature pré-cochée » que la fixture originale (compte sans signature configurée) ne couvrait pas.

### Changed
- `ReplyRepository.submitReply(options: ReplyFormOptions = ReplyFormOptions())` étendu — la valeur par défaut préserve la compatibilité avec les anciens call-sites internes.

---

## v0.10.4 — 2026-05-18

App patch 0.3.4 (build v44) — Phase 2C boucle complète : quote MVP (#146) en plus du reply (#145). Bouton « Citer » sur chaque post, GET du formulaire HFR avec `numrep` + `ref`, hydratation du draft depuis le `[quotemsg=…]` prérempli sans écraser une saisie en cours, POST sur le même `bddpost.php` que le reply. Aucun `QuoteRepository` ajouté — c'est une variante de `ReplyRepository`.

### Added
- `ReplyContext` étendu avec `quotedNumreponse: Int?` + `quoteRef: Int?` (opaque, parsé depuis le href HFR jamais reconstruit côté app), helper `isQuote`.
- `ReplyForm.initialContent: String` — `""` pour reply simple, BBCode `[quotemsg=…]` verbatim pour quote.
- `TopicPageParser` extrait `Post.quoteRef` depuis l'attribut `href` du lien « quote » de chaque post. Champ nullable, transitoire (non persisté Room — recalculé à chaque parse).
- `HfrClient.getReplyForm(quotedNumreponse, quoteRef)` ajoute les query params optionnels dans l'ordre canonique HFR (`numrep`, `ref` entre `post` et `page`).
- `DefaultReplyRepository.buildFormBody` route `numrep` selon `context.quotedNumreponse` (vide pour reply, valeur cited pour quote) ; `numreponse` reste vide dans les deux cas.
- `PostEditorViewModel` hydrate le draft depuis `ReplyForm.initialContent` une seule fois (`draftHydratedFromForm` mémoise), jamais après une saisie utilisateur — protège contre l'écrasement par un refetch silencieux post `InvalidHashCheck`.
- Navigation : `PostEditorRoute` reçoit `quotedNumreponse` + `quoteRef` ; `TopicScreen.onQuote` poussé depuis chaque `TopicPostCard` qui a un `quoteRef` non-null et un topic avec `hasSubcat`. Bouton « Citer » masqué sinon (locked topic, pages anonymes).

### Changed
- `docs/specs/models.md` : `ReplyContext` + `ReplyForm` mis à jour avec les nouveaux champs.
- `docs/specs/navigation.md` : `PostEditorRoute` étendu, callback `onQuote` documenté dans l'`entryProvider`.
- `docs/specs/mvi.md` § Editor : statut Phase 2C devient « Reply + Quote MVP livrés ».
- `docs/specs/roadmap.md` : Quote (#146) cochée.

### Fixed
- `ReplyFormParser` lit `<textarea name="content_form">` via `wholeText()` plutôt que `text()` — préserve le BBCode verbatim que HFR ship dans la quote prefill (la décodage HTML d'entités appliquée par `text()` cassait `[quotemsg=N,X,user]` sur certaines captures).

---

## v0.10.3 — 2026-05-18

App patch 0.3.3 (build v43) — fix `NetworkOnMainThreadException`
sur le flow Phase 2C reply, identifié grâce à l'instrumentation
diagnostics v42.

### Fixed
- `DefaultReplyRepository.fetchReplyForm` et `submitReply` n'utilisaient pas le dispatcher IO injecté — les appels `hfrClient.getReplyForm` / `hfrClient.submitReply` tournaient donc sur `Dispatchers.Main.immediate` (le défaut de `viewModelScope.launch`), et OkHttp `.execute()` (blocking) levait `NetworkOnMainThreadException` avant même que la requête parte. Les autres repositories (`DefaultForumRepository`, …) wrappent déjà leurs appels HfrClient avec `withContext(ioDispatcher)` ; alignement maintenu.
- L'erreur se manifestait côté utilisateur par « HFR a renvoyé une réponse inattendue » à l'ouverture de l'éditeur ET à chaque clic « Envoyer », sans aucun GET ni POST réellement émis vers HFR.

---

## v0.10.2 — 2026-05-18

App patch 0.3.2 (build v42) — élargit l'instrumentation alpha au cas où
l'exception est levée **dans** `HfrClient` (HTTP non-2xx, IO, session
expirée) plutôt que dans le parser. Sur v41 le test alpha n'a vu que les
`INFO` du GET sans aucun `WARN` derrière → l'exception sortait avant le
parse. Cette version log la classe + le message à la frontière transport,
puis logue à nouveau le mapping `SubmitError` côté ViewModel.

### Added
- `DefaultReplyRepository` wrappe les appels `hfrClient.getReplyForm` et `hfrClient.submitReply` dans un try/catch qui enregistre un `WARN` `GET reply form FAILED: <ClassName>: <message>` (resp. `POST reply FAILED…`) avant de propager l'exception. `SessionExpiredException` est tracée séparément, `CancellationException` passe sans log.
- `PostEditorViewModel.handleFetchFailure` / `handleSubmitFailure` enregistrent un `WARN` `PostEditorVM` indiquant l'exception reçue et le `SubmitError` dans lequel elle a été mappée (`Network` / `SessionExpired` / `Hfr(Unknown)`).

---

## v0.10.1 — 2026-05-18

App patch 0.3.1 (build v41) — instrumente le flow Phase 2C reply via le canal `DiagnosticsLog` existant pour permettre aux testeurs alpha de remonter les détails d'un échec à un mainteneur sans capturer la session.

### Added
- `DefaultReplyRepository` injecte `DiagnosticsLog` et enregistre `INFO` sur chaque GET `message.php` (cat / subcat / post / page) et POST `bddpost.php`, `DEBUG` sur le parsing réussi du formulaire, `WARN` sur tout échec parser ou retour `Unknown`.
- Sur échec parser, dump d'un extrait HTML (max 600 chars) avec `hash_check=…` masqué via regex, plus la liste des `<form action="…">` détectés — utile pour diagnostiquer un changement de structure HFR sans capturer la session.
- Visible dans l'écran Diagnostics (Messages → Outils alpha → Diagnostics).
- `hash_check` jamais sérialisé dans un message log natif Android.

---

## v0.10.0 — 2026-05-18

Premier flux de mutation HFR réelle livré : depuis un topic, l'utilisateur peut composer un BBCode et le poster via `bddpost.php`, avec gestion typée des 5 erreurs HFR observées et anti-double-submit. App bump à `0.3.0` (semver MINOR pour la première mutation HFR). 2 rounds de reviews croisées (4 flavors × 2 = 8 rapports) ont validé l'absence de blocker critique et corrigé 2 bugs latents avant tag : (1) le filtre `password` du `ReplyFormParser` était documenté mais inopérant car `<input type="password">` n'est pas hidden — corrigé en itérant sur `input[name]` avec deny rules explicites ; (2) `Topic.hasSubcat` acceptait `subcat = 0` (wire shape moderator-space HFR `cat=0` family) sans fixture utilisateur qui prouve la validité — durci à `subcat > 0`. Migration Room v3 → v4 ajoute `subcat` à `topic_pages` avec sentinel `-1`.

### Added
- Phase 2C — Reply MVP (#145) : première mutation HFR réelle livrée. `PostEditorViewModel` reçoit `ReplyRepository` (interface `:core:domain/write/`, impl `DefaultReplyRepository` dans `:core:data/write/`). En mode Reply, le ViewModel fetch `message.php` au démarrage pour obtenir `hash_check`, puis sur `SubmitClicked` POSTe `bddpost.php?config=hfr.inc` avec le formulaire HFR complet (`verifrequet=1100`, `content_form`, `cat`, `subcat`, `post`, `page`, etc.).
- `:core:parser/write/ReplyFormParser` extrait les hidden fields HFR (sans `password`, sans `pseudo` anonyme) ; `ReplySubmitResponseParser` classifie les 5 retours observés (succès, `empty_message`, `invalid_token`, `antiflood`, `locked_topic`).
- `:core:network/HfrClient` ajoute `getReplyForm()` (GET `message.php`) et `submitReply()` (POST `bddpost.php`). Cookies réutilisés via l'`AuthenticatedClient` existant ; `hash_check` jamais loggué.
- Navigation : `PostEditorRoute` reçoit maintenant `page` et `subcat` ; `TopicScreen.onReply` capture ces deux valeurs depuis le topic chargé. `PostEditorScreen` expose `onSubmitSucceeded(targetPage)` qui pop l'éditeur et recharge la page topic cible (la nav `NavBackStack` remplace l'entrée `TopicRoute` par `topicEntry.copy(page = targetPage ?: topicEntry.page)`).
- Anti-double-submit : `submitJob.isActive` bloque les clics répétés pendant le POST.
- `Topic.subcat: Int` + `TopicEntity.subcat: Int` (sentinel `-1` = `SUBCAT_UNKNOWN`) parsés depuis `input[name=subcat]` du HTML topic. Migration Room v3 → v4 (`ALTER TABLE topic_pages ADD COLUMN subcat INTEGER NOT NULL DEFAULT -1`). Le bouton « Répondre » est désactivé si `topic.hasSubcat == false` (cache pré-v4) — la valeur `-1` n'est jamais transmise à HFR.

### Changed
- `docs/specs/mvi.md` § Editor : actualisé pour le state submit + effets one-shot.
- `docs/specs/navigation.md` : `PostEditorRoute` étendu, callbacks de TopicScreen et signature `PostEditorScreen` mis à jour.
- `docs/specs/roadmap.md` : Phase 2 Reply MVP cochée.

---

## v0.9.0 — 2026-05-18

Phase 2A clôturée et Phase 2B-A livrée : le client a désormais une cartographie complète du protocole d'écriture HFR, un inventaire de l'écosystème, et un socle éditeur local utilisable. Le naming app passe au semver pur (`versionName = 0.2.0` côté `app/build.gradle.kts`) après plusieurs cycles `0.1.0-phaseN.X` qui mélangeaient version applicative et phase produit. Le footer Jekyll spec passe à `v0.9.0` ; les deux numérotations restent distinctes (specs vs app) mais bumpent ensemble sur les jalons structurants.

### Added
- Fixtures Phase 2A pour le protocole d'écriture HFR : formulaires réels reply, quote, edit, création topic, anonyme, topic fermé, réponses succès et erreurs HFR, capturés avec `hash_check` et données sensibles sanitizés.
- Fixtures Phase 2A ownership : création d'un topic temporaire, édition du premier post, suppression d'un post, suppression du topic et réponse 404 post-suppression.
- Fixtures Phase 2A BBCode riche : formulaire d'édition et formulaire quote contenant `b/i/u/strike/url/fixed/spoiler/img`, plus réponse succès quote dédiée.
- `docs/guides/references.md` — nouvelle page Phase 2A inventoriant l'écosystème HFR : doc MesDiscussions archivée (user / modo / admin / SDK sur Wayback Machine), clients Android / iOS / autres plateformes, parsers, userscripts, et outillage compagnon Redface 2 (`hfr-mcp`, `hfr-redflag`, `hfr-redkit`). Closes #32.
- Phase 2B-A éditeur local (#86, refs #144) : routes `PostEditorRoute` / `TopicFormRoute` et enums associés `PostEditorMode { Reply, Edit }` / `TopicFormMode { New, EditFirstPost }`. `PostEditorScreen` + `PostEditorViewModel` (Hilt assisted) livrent un éditeur post-level avec toolbar BBCode (gras / italique / souligné / barré / quote / cpp / fixed / spoiler / url / image — HFR n'expose pas `[code]` dans sa toolbar, le parser le tolère néanmoins pour le copier-coller), preview locale via `PostRenderer` et sélection préservée. `TopicFormScreen` reste un placeholder explicite jusqu'à Phase 2D / 2E.
- Composables `:core:ui` `BbcodeTextField`, `BbcodeToolbar`, `BbcodePreview` et helper pur `applyBbcodeAction` testable JVM.
- `:core:parser` `BbcodeContentParser` + `HfrParser.parsePostContentFromBbcode(bbcode: String): PostContent` — parser BBCode tolérant qui couvre `[b]`, `[i]`, `[u]`, `[strike]`, `[quote]`, `[quotemsg=numreponse,opaque,userId]`, `[fixed]`, `[code]`, `[cpp]`, `[spoiler]`, `[url]`, `[url=…]`, `[email]`, `[img]`, et la couleur `[#RRGGBB]…[/#RRGGBB]`. Tags inconnus dégradent en texte ; balises non fermées préservent l'open tag brut au lieu d'émettre un bloc vide (Codex review fix sur PR #161) ; récursion bornée à `MAX_NESTING_DEPTH = 64` pour éviter `StackOverflowError` sur input pathologique ; schemes `[url]` / `[img]` filtrés comme le parser HTML (`http(s)` + chemins HFR absolus).
- Interface `BbcodePreviewParser` dans `:core:domain/editor` exposée aux features via Hilt binding dans `PlatformBindingsModule`. `BbcodeValidation` (sealed `Idle` / `EmptyDraft`) et `validateBbcodeDraft(...)` également dans `:core:domain/editor` pour que le futur `TopicFormViewModel` (#148 / #149) puisse réutiliser le même vocabulaire sans coupling cross-feature.

### Changed
- **Naming app** : convention `versionName` passe de `0.1.0-phaseN.X` à du semver pur (`MAJOR.MINOR.PATCH`). Cette version 0.2.0 marque le passage de Phase 1 → Phase 2. Le suffixe pré-release vit côté Play Console (track `alpha`) et GitHub Release, pas dans le `versionName`. Voir `app/build.gradle.kts:29-37` pour le commentaire de convention.
- `app/build.gradle.kts` : `versionCode = 39`, `versionName = "0.2.0"`.
- `docs/_config.yml` : footer Jekyll passe à `Specs v0.9.0`.
- `docs/specs/protocol-hfr.md` aligne le contrat d'écriture sur HFR réel : `numrep` pour quote, `numreponse` pour edit, champ titre réel `sujet`, endpoints GET `message.php`, POST `bddpost.php` / `bdd.php`, suppression via `delete=1`, et messages d'erreur `content_form` vide / `hash_check` invalide / anti-flood / topic fermé.
- `docs/guides/contributing.md` met à jour la matrice des fixtures d'écriture Phase 2A.
- `docs/specs/protocol-hfr.md` § Sources pointe désormais vers `references#documentation-mesdiscussions` au lieu d'un lien Wayback générique.
- `docs/index.md` et `docs/guides/index.md` référencent la nouvelle page Références.
- `docs/specs/mvi.md` § Editor : remplace l'encart placeholder Phase 1 par l'état réel Phase 2B-A — `PostEditorMode { Reply, Edit }` / `TopicFormMode { New, EditFirstPost }`, state MVI `PostEditorState`, intents `PostEditorIntent`. Mentionne explicitement qu'il n'y a pas encore d'envoi HFR.
- `docs/specs/navigation.md` : `EditorRoute(EditorMode)` remplacé par `PostEditorRoute(PostEditorMode, cat, topicId?, numreponse?)` + `TopicFormRoute(TopicFormMode, cat?, subcat?, topicId?)`. Le call-site `TopicScreen.onReply` ouvre désormais `PostEditorRoute(Reply, route.cat, topicId = topicId)`.
- `docs/specs/roadmap.md` § Phase 2 : 2A et 2B-A cochés, items individuels précisés.

### Fixed (PR #163 round 2 review)
- `Post.quoteRef` est désormais persisté en Room v5 (`MIGRATION_4_5` : `ALTER TABLE posts ADD COLUMN quoteRef INTEGER` nullable). Avant ce fix, un cache hit frais perdait tous les `quoteRef` et le bouton « Citer » disparaissait jusqu'au prochain refresh réseau. Test repository `observeTopicPage fresh cache preserves quoteRef without network refresh` + migration test `migrate_4_to_5_adds_nullable_quoteRef_to_posts` (chaîné dans tous les builders de tests `.addMigrations(...)`).
- `PostEditorViewModel` recalcule la preview AST lors de l'hydratation quote si la preview était visible pendant `isLoadingForm` — avant, l'utilisateur voyait un panneau de preview vide sous un draft prérempli. Test dédié `quote hydration refreshes preview when preview was already visible`.
- Test de non-régression `submit with InvalidHashCheck silently refetches without clobbering quote draft` — vérifie que `draftHydratedFromForm` bloque bien la ré-hydratation du draft édité après un refetch silencieux.
- `parseQuoteRef` scopé à la toolbar HFR (`POST_TOOLBAR_LEFT`) — un lien quote inline dans le body d'un post n'est plus interprété comme l'action « Citer » du post lui-même. Test dédié.
- KDoc et commentaires nettoyés : `PostEditorState`, `PostEditorScreen`, `Post.quoteRef` ne disent plus « Quote arrive plus tard » ni « non persisté Room ».

### Fixed
- Parser BBCode : `[quote]hello` / `[fixed]hello` / `[img]url` (et autres tags block-level) sans close ne fabriquent plus de bloc vide ou ne perdent plus l'URL. Le KDoc d'en-tête promet « degrade to plain text » — désormais vrai. 7 tests dédiés.
- Parser BBCode : récursion `[quote]` × N (ou `[b]` × N) ne crash plus l'app via `StackOverflowError`. Cap à 64 niveaux ; au-delà, dégradation en texte. 2 tests dédiés sur N = 256.
- Parser BBCode : alias `[s]` retiré (HFR n'émet que `[strike]` et `findMatchingClose` était asymétrique). 1 test pinning le comportement.
- Parser BBCode : `[url=javascript:…]` et `[img]javascript:…[/img]` ne produisent plus de liens/images rendables ; le BBCode brut reste visible dans la preview. Les chemins absolus HFR (`/hfr/...`, `/images/...`) sont normalisés en `https://forum.hardware.fr/...`.

---

## v0.8.4 — 2026-05-10

Itération CD : la pipeline `release.yml` rendait obligatoire l'activation manuelle du draft Play Console après chaque upload (`status: draft` câblé en dur). Cette PR rend le statut configurable et choisit un défaut intelligent selon le track ciblé. Le `versionCode = 35` ayant été consommé sur Play, le build final passe en `v36 / 0.1.0-phase1.5`.

### Changed
- `.github/workflows/release.yml` ajoute un input `play_release_status` au `workflow_dispatch` (`completed` / `draft` / `inProgress` / vide) et un défaut intelligent : `completed` (publish immédiat) pour les tracks de test (`alpha`, `beta`, `internal`, closed track), `draft` (activation UI obligatoire) pour `production`. Sur tag push, le défaut s'applique aussi → `git tag app-v36 && git push --tags` envoie directement aux testeurs alpha sans intervention UI.
- `app/build.gradle.kts` bump `versionCode = 36`, `versionName = "0.1.0-phase1.5"`. Le slot `v35` est marqué `closed` (uploadé manuellement sur le track alpha avant la mise en place du push API).
- `docs/specs/roadmap.md` et footer Jekyll alignés sur specs v0.8.4 / AAB `0.1.0-phase1.5`.

### Notes
- Pas de modification fonctionnelle de l'app — c'est un patch de tooling release.
- La garde-fou production reste actif par défaut : un éventuel dispatch sur `production` sans override explicite continuera à produire un draft.

---

## v0.8.3 — 2026-05-08

Patch dogfood guidé par le crawl exhaustif `wikismilies.php` : le bucket carré `56×56` rendait les micro-smileys lisibles, mais ne respectait pas la forme dominante réelle des smileys perso HFR (`70×50`, puis variantes `W×50`). Le build final passe en `v35 / 0.1.0-phase1.4`; `v34` est considéré brûlé.

### Changed
- `:core:ui` — `PostMediaDisplayPolicy.persoSmiley` passe de **56×56** à **70×50**. `ContentScale.Fit` reste utilisé pour les smileys : les micro-sprites `15×15` montent à `50×50`, les `50×50` restent natifs, les `70×50` ne sont plus réduits à `56×40`, et le ratio est préservé.
- `docs/specs/protocol-hfr.md` documente la distribution issue du crawl wikismilies : **34 139** smileys perso, top tailles `70×50` (8047), `50×50` (2811), `67×50` (1142), plus micro-smileys `15×15`, `19×19`, `16×16`.
- `app/build.gradle.kts` bump `versionCode = 35`, `versionName = "0.1.0-phase1.4"`.
- `docs/specs/roadmap.md` et footer Jekyll alignés sur specs v0.8.3 / AAB `0.1.0-phase1.4`.

### Tests
- `PostMediaDisplayPolicyTest` pin le bucket 70×50, l'invariant `≤ 2.5 × bodyMedium.lineHeight`, et les résultats `Fit` sur les tailles dominantes du crawl.
- `PostRendererInlineTest` vérifie que les smileys perso utilisent le bucket 70×50 et restent séparés du bucket builtin 18×18.

---

## v0.8.2 — 2026-05-05

Rebuild administratif du patch smileys perso : `versionCode = 33` est brûlé côté dogfood, donc le build passe en `v34 / 0.1.0-phase1.3` sans changement fonctionnel par rapport au correctif `56sp / Fit`. Ce slot `v34` est ensuite remplacé par v35 / specs v0.8.3 après analyse exhaustive wikismilies.

### Changed
- `app/build.gradle.kts` bump `versionCode = 34`, `versionName = "0.1.0-phase1.3"`.
- `docs/specs/roadmap.md` et footer Jekyll alignés sur specs v0.8.2 / AAB `0.1.0-phase1.3`.

---

## v0.8.1 — 2026-05-05

Patch de stabilisation Phase 1 après dogfood des smileys perso sur smartphone.

### Changed
- `:core:ui` — `PostMediaDisplayPolicy.persoSmiley` passe de **40×40** à **56×56**. Le bucket 40sp corrigeait le chevauchement de lignes, mais rendait trop petits les perso courants sur écran de smartphone. Le nouveau compromis utilise `ContentScale.Fit` pour les smileys : les mini-sprites 15×15 redeviennent visibles, les 70×50 descendent à 56×40, et le ratio est préservé.
- `docs/specs/protocol-hfr.md` et `docs/specs/roadmap.md` alignent le contrat réel : smileys perso **56×56 / Fit**, images inline **240×180 / Inside**, Phase 1 marquée livrée.
- `app/build.gradle.kts` bump `versionCode = 33`, `versionName = "0.1.0-phase1.2"` pour produire un AAB de dogfood corrigé. Ce slot est finalement considéré brûlé et remplacé par v34 / specs v0.8.2.

### Tests
- `PostMediaDisplayPolicyTest` pin le bucket 56sp, l'invariant `≤ 2.8 × bodyMedium.lineHeight`, et les résultats `Fit` sur le corpus HFR réel.
- `PostRendererInlineTest` vérifie que les smileys perso utilisent le bucket 56sp et restent séparés du bucket builtin 18sp.

---

## v0.8.0 — 2026-05-05

Phase 1 close-out. Toutes les cases du Definition-of-Done ([#87](https://github.com/ForumHFR/redface2/issues/87)) sont cochées : parser `PostContent` complet avec `[fixed]` / `[code]` ([#79](https://github.com/ForumHFR/redface2/issues/79), [#123](https://github.com/ForumHFR/redface2/pull/123)), rendu Compose des images et smileys avec Coil ([#109](https://github.com/ForumHFR/redface2/issues/109), [#126](https://github.com/ForumHFR/redface2/pull/126)) et hotfix visuel sur les perso smileys inline ([#129](https://github.com/ForumHFR/redface2/pull/129)). L'umbrella `HfrParser` ([#15](https://github.com/ForumHFR/redface2/issues/15)) est fermée par la même occasion. AAB final `0.1.0-phase1.1` (versionCode 32) prêt pour ouverture du canal Play Console internal testing ([#72](https://github.com/ForumHFR/redface2/issues/72)).

### Phase 1 — Rendu médias post (#109, [#126](https://github.com/ForumHFR/redface2/pull/126), [#129](https://github.com/ForumHFR/redface2/pull/129))

Décision **B+** retenue après arbitrage Codex sur trois stratégies (taille fixe / buckets / mesure async + cache) : **buckets simples + `InlineTextContent` + autoplay GIFs**, sans cache de tailles intrinsèques mesurées async (qui causait un "size pop" visible au premier scroll), sans prefetch agressif (le HTTP cache OkHttp suffit en Phase 1). À ré-évaluer Phase 2/4 si le downscale des perso devient un problème UX en pratique.

Trajectoire en deux PRs : #126 livre la policy initiale (bucket perso 64×64 + `ContentScale.Fit`), #129 corrige un bug visuel reproduit en dogfood sur le post HFR [#74625731](https://forum.hardware.fr/forum2.php?cat=13&post=78667&page=15880#t74625731) où trois perso smileys oversize intrudaient les lignes de texte adjacentes dans une citation.

#### Added
- `:core:ui` — `PostMediaDisplayPolicy` (pure JVM) : 4 buckets fixes (builtin smiley 18×18, perso smiley **40×40**, inline image 240×180, block image `min 160dp / max 480dp`). **`ContentScale.Inside`** (downscale only, **jamais d'upscale**) pour les médias inline — un perso 70×50 est ramené à un ratio préservé (≈ 40×29 à density 1), un perso 15×15 reste à 15×15 centré avec padding visible (pas de pixelisation par 4× upscale). `Modifier.fillMaxSize()` côté `AsyncImage` enfant : l'image suit le placeholder en `sp` même quand `fontScale ≠ 1` (accessibility).
- `:app` — `RedfaceApplication` implémente `SingletonImageLoader.Factory` avec `AnimatedImageDecoder.Factory()` (autoplay GIFs builtin + perso, API 28+, minSdk 29 = pas de fallback legacy).
- `:core:ui` — `PostRenderer.ImageBlock` migré sur `SubcomposeAsyncImage` avec slots loading / error visibles (rehost.diberie.com, super-h.fr offline). `defaultMinSize(160dp)` réserve la hauteur du placeholder pour éviter un layout jump à la résolution de la bitmap (review Codex PR #126).
- Strings FR `post_image_loading`, `post_image_error`, `post_image_error_with_alt` dans `:core:ui`.
- Aliases `coil-core`, `coil-gif`, `coil-network-okhttp` dans `gradle/libs.versions.toml`.
- Fonction pure `insideScaledMediaSize(source, bucket)` miroir de `ContentScale.Inside`, exposée pour tester le corpus HFR réel sans Compose runtime. `coerceAtLeast(1)` sur les sorties pour éviter qu'un ratio extrême (1×100) ne collapse une dimension à 0.

#### Fixed
- **Perso smileys inline oversize** (#129) : trois facteurs cumulés diagnostiqués via arbitrage Codex et corrigés ensemble. (1) Bucket perso 64sp dans un paragraphe `bodyMedium` (`lineHeight = 20.sp` explicite) → placeholder 3.2× la hauteur de ligne, le `LineHeightStyleSpan` figé contraignait l'expansion du `PlaceholderSpan` → débordement vertical ; bucket réduit à 40sp avec invariant `placeholderHeight ≤ 2.5 × bodyMedium.lineHeight` pinned dans les tests. (2) `ContentScale.Fit` upscalait les petits sprites (15×15 → 64×64 = 4× upscale pixelisé) → remplacé par `ContentScale.Inside`. (3) `Modifier.size(64.dp)` figé en dp côté `AsyncImage` divergeait du placeholder en sp sous `fontScale ≠ 1` → remplacé par `Modifier.fillMaxSize()`.

#### Changed
- `docs/specs/protocol-hfr.md` § Smileys : section réécrite. Source de vérité côté lecture = `<img src=…>` (jamais reconstruction d'URL depuis le nom). Builtins ET perso peuvent être animés ET de tailles hétérogènes (corpus échantillonné live : majorité 50×50 à 70×50, fraction <30 px, rares grands formats). Politique de buckets explicite avec `ContentScale.Inside` + `Modifier.fillMaxSize()` + invariant `2.5 × bodyMedium.lineHeight`.
- `docs/specs/roadmap.md` Phase 1 — case "Images + smileys" cochée.

#### Tests
- `PostMediaDisplayPolicyTest` (pure JVM, `:core:ui`) : pin les 4 buckets, invariant typographique `persoSmiley.placeholderHeight ≤ 2.5 × bodyMedium.lineHeight` (lecture dynamique via `RedfaceTypography`), invariant `inlineMediaContentScale === ContentScale.Inside`, garde-fou anti-collapse builtin/perso. Test corpus HFR réel `[(15,15), (39,15), (40,40), (50,50), (70,50), (200,150)]` via `insideScaledMediaSize`. Test ratios extrêmes `1×100` / `100×1` (garde anti-collapse via `coerceAtLeast(1)`).
- `PostRendererInlineTest` (pure JVM, `:core:ui`) : invariant `appendInlineContent` IDs ↔ `collectInlineMedia` keys vérifié pour les 6 conteneurs `PostInline` (Strong/Emphasis/Underline/Strike/Color/Link). Vérif buckets builtin vs perso vs inline image avec asserts `PlaceholderVerticalAlign.Center` sur les trois chemins.

### Phase 1 — Parser blocs monospace (#79, [#123](https://github.com/ForumHFR/redface2/pull/123))

#### Added
- `:core:parser` — `PostBlock.Fixed(text)` et `PostBlock.CodeBlock(text, language?)` produits depuis `<table class="fixed">` / `<table class="code">`, y compris à l'intérieur des citations imbriquées.
- Hint langue depuis `<pre class="<lang>">` (`cpp`, `java`, …) exposé via `CodeBlock.language`. Coloration syntaxique HFR volontairement aplatie en texte brut en Phase 1.
- `:core:ui` — `PostRenderer.MonospaceContainer` : `Card` monospace avec scroll horizontal, `softWrap = false`, ordre modifier `padding(12.dp).horizontalScroll(rememberScrollState())` (padding avant scroll, pas de `fillMaxWidth()` interne — sans quoi le contenu se clamp avant scroll).

#### Fixed
- Le parser ne fait plus de `trim()` global sur les blocs `[fixed]` / `[code]` : seules les lignes vides structurelles en bordure sont retirées (l'indentation interne est préservée — c'est le point de monospace).

### Builds AAB Phase 1

| versionCode | versionName | Commit | Statut | Note |
|---|---|---|---|---|
| 30 | `0.1.0-phase1d.2` | `2a3b2b5` (post #123) puis `80f5ece` (post #126) | livré | AAB intermédiaire après merge `[fixed]` / `[code]`, avant que les médias #109 ne soient sur `main`. |
| 31 | `0.1.0-phase1.0` | `7e79bd3` | **burnt** | preview locale Phase 1 close-out (bucket perso 64×64 + `ContentScale.Fit` issu de #126). Bug visuel reproduit en dogfood sur le post HFR #74625731 (perso smileys oversize, lignes intrudées) → jamais distribuée. |
| 32 | `0.1.0-phase1.1` | à venir | livré | Phase 1 close-out — toutes les cases #87 cochées, hotfix smileys de #129 inclus, prêt pour Play Console internal testing #72. |

---

## v0.7.0 — 2026-05-03

Phase 1D livrée : drapeaux REST, lecture longue topic, cache Room (TTL + persistance + isolation par compte), prefetch anonyme. AAB final `0.1.0-phase1d.1` (versionCode 29, commit `af66363`) couvrant Phase 1D-1 → 1D-4, le hotfix Room v3 (PR [#119](https://github.com/ForumHFR/redface2/pull/119)) et l'audit de gel des `@SerialName` (PR [#120](https://github.com/ForumHFR/redface2/pull/120)).

### Builds AAB Phase 1D

Trajectoire des builds Phase 1D — Play Console n'accepte pas un `versionCode` déjà uploadé, donc chaque tentative consomme un slot ; les builds preview/dogfood listés ci-dessous explicitent ce qui a été émis localement même quand la PR associée n'a pas atteint `main`.

| versionCode | versionName | Commit | Statut | Note |
|---|---|---|---|---|
| 25 | `0.1.0-phase1c.3` (preview) | `3d068e4` | preview dogfood | rebase Phase 1C-B avant pull-to-refresh, jamais sur `main` |
| 26 | `0.1.0-phase1c.2` | `4fb376a` | livré | Phase 1C-B post review fixes (PR [#106](https://github.com/ForumHFR/redface2/pull/106) déjà mergée à `8be7a0d`) |
| 27 | `0.1.0-phase1d.0` (preview) | `d44ccfd` puis `be8c712` | preview dogfood | Phase 1D-1 → 1D-3 en cours de stabilisation, jamais sur `main` |
| 28 | `0.1.0-phase1d.0` | `c6c580c` | **burnt** | PR [#118](https://github.com/ForumHFR/redface2/pull/118) **fermée** : Room v2 retravaillé sans bump → `IllegalStateException: Room cannot verify the data integrity` au démarrage (cf. hotfix ci-dessous) |
| 29 | `0.1.0-phase1d.1` | `be8c712` puis `af66363` | livré | AAB stamp `be8c712` = Room v3 only ; AAB stamp `af66363` = Room v3 + serialization hardening (PR [#120](https://github.com/ForumHFR/redface2/pull/120)) — c'est ce dernier qui est canonique |

### Tooling — Gradle wrapper 9.5.0 ([#103](https://github.com/ForumHFR/redface2/pull/103))

#### Changed
- `gradle/wrapper/gradle-wrapper.properties` bump `9.4.1` → `9.5.0` ; aligne le wrapper repo sur le Gradle stable consommé par AGP 9 / Kotlin 2.3 build chain.

### Hardening — Audit `@SerialName` post-Room ([#120](https://github.com/ForumHFR/redface2/pull/120))

Audit déclenché après le crash identityHash : recherche systématique de bugs analogues sur tout objet sérialisé sur disque ou via DataStore, où un rename Kotlin sans `@SerialName` ferait silencieusement crasher la lecture du cache.

#### Changed
- `core/model/PostContent.kt` : tous les sealed cases (`PostBlock.*`, `PostInline.*`, `SmileyKind.*`) et toutes les data class properties figées avec `@SerialName` au FQN historique. Le discriminator polymorphique kotlinx.serialization ne dépend plus du package — déplacer une classe dans un autre fichier ou module ne casse plus les rows `posts.content` déjà persistées.
- `core/data/topic/TopicMappers.PollDto` : `@SerialName` ajouté sur toutes les properties + defaults pour absorber un row legacy sans champ. Decode best-effort entouré de `runCatching` qui dégrade en `Poll = null` plutôt que crasher tout le topic.
- `core/data/auth/DataStoreCookieStore.CookieDto` : `@SerialName` ajouté sur toutes les properties + defaults. Un rename Kotlin ne déclenche plus un logout silencieux (le `runCatching` upstream attrapait déjà le `MissingFieldException`, mais préférable de figer la forme on-disk).
- Lectures défensives sur les colonnes `FetchMode` / `FlagType` dans `:core:database` : un row écrit avec une valeur enum inconnue (rare) est désormais rejeté de la liste plutôt que de crasher la query.
- `PostContentSerializerTest` (nouveau, dans `:core:database`) bloque la régression : il décode des fixtures historiques byte-identiques produites avant l'audit, et échoue si le discriminator JSON ne match plus la valeur figée.

### Hotfix Phase 1D — Room schema v3

Pendant la séquence de PRs Phase 1D, les fixes superpowers sur `flag_topics` (drop `views`, `firstUnreadPostId NOT NULL` → `lastPostReadId INTEGER nullable`) ont été appliqués sans bumper la version Room. Les builds intermédiaires (versionCode 25-28) ont donc écrit la table avec la forme legacy, et au passage à un build avec l'entité corrigée, Room throw `IllegalStateException: Room cannot verify the data integrity` (identityHash mismatch). Fix : bump @Database à v3 + `MIGRATION_2_3` qui drop-recrée `flag_topics` à la forme REST. Sûr car drapeaux = cache pur (re-fetch à l'observe suivant). `topic_pages` / `posts` non touchés.

### Phase 1D-4 — Prefetch anonyme (#108)

#### Added
- `TopicRepository.prefetch(cat, post, page)` : fetch topic en client anonyme, persistance `ANONYMOUS`, erreurs swallowed. Le cache auth plus riche reste protégé par l'anti-écrasement `authMode`.
- `ForumRepository.prefetchTopicList(cat, subcat, page)` : warm-up anonyme du listing suivant, payload jeté volontairement pour ne pas exposer de données sans champs per-user.
- `TopicViewModel` et `CategoryViewModel` lancent un prefetch `page + 1` best-effort après émission `Content`, avec un seul prefetch en vol et annulation à la sortie d'écran.
- Tests ViewModel/repository + règle Konsist : les chemins prefetch doivent utiliser les APIs dédiées et ne pas appeler les méthodes `refresh*` authentifiées.

#### Changed
- `docs/specs/architecture.md` explicite l'asymétrie : topic prefetch persiste une row `ANONYMOUS`, listing forum prefetch réchauffe seulement HFR/CDN.

### Phase 1D-3 — Cache Room (#26)

#### Added
- `CachePolicy` centralise les TTL Phase 1D : pages topic 60 s, listings topics 30 s, drapeaux 30 s, catégories 24 h, sous-catégories 6 h.
- Room schema v2 : `topic_pages.authMode`, `posts.authMode` et nouvelle table `flag_topics` scopée par `userId` + `FlagType`, avec migration `MIGRATION_1_2` et schema JSON exporté.
- `CacheInvalidator` observe les transitions de session HFR et purge les drapeaux Room + cache mémoire au logout ou changement de compte.

#### Changed
- `TopicRepositoryImpl.observeTopicPage` applique la sémantique fresh/stale : cache fresh = pas de réseau, cache stale = cache affiché puis refresh, cache absent = fetch direct.
- `DefaultFlagRepository` persiste les drapeaux REST dans `flag_topics`, relit un cache Room fresh sans re-fetch et remplace atomiquement le cache d'un onglet après chaque fetch réussi.
- Le prefetch anonyme de topic ne peut pas écraser une row `AUTHENTICATED` plus riche.

### Phase 1D-2 — Lecture longue topic (#107)

#### Added
- `TopicEffect.ScrollToPost(numreponse)` : nouveau side-effect one-shot consommé par `LaunchedEffect(Unit)` côté `TopicScreen`. Le ViewModel garde un flag `scrollEffectEmitted` pour empêcher un re-emit après refresh ; nouvelle TopicRoute (page différente) crée un nouveau ViewModel, le flag se réinitialise naturellement.
- Pagination UX : Précédent / Suivant désactivés aux bornes, indicateur `page X/Y`, champ "Aller à la page" qui n'accepte que `1..totalPages`. Rangée 1..N conservée en complément ≤ 40 pages.
- `TopicUiState.canGoPrevious` / `canGoNext` exposés pour piloter l'UI sans dupliquer la logique côté Compose.
- Tests : scroll effect émis pile une fois, ignoré quand le post cible n'est pas dans la page chargée, jamais re-émis sur refresh ; bornes Précédent/Suivant.

#### Changed
- `TopicScreen` : suppression du `LaunchedEffect(state.mode, request.scrollTo)` qui re-scrollait à chaque transition state, remplacé par la consommation de `viewModel.effects` via `LaunchedEffect(Unit)`.
- Strings drapeaux `topic_page_previous` / `topic_page_next` / `topic_page_indicator` / `topic_page_jump_label` / `topic_page_jump_action` ajoutés.

### Phase 1D-1 — Drapeaux REST (#110)

#### Added
- `core/network/HfrRestFlagBucket` (enum `PARTICIPATED`/`READ`/`FAVORITES`) + `HfrApiClient.getCategoryFlagTopics(cat, bucket, …, useAuth=true)` (per-cat, seule voie consommée par la prod). La voie globale REST `forums/hardwarefr/topics/{bucket}/` n'est pas exposée — son format groupé par catégorie n'a pas été capturé live (cf. `protocol-hfr.md`).
- `core/data/flags/RestFlagMappers` : mapping `RestListEnvelope<RestTopic>` → `List<Flag>`, `cat` dérivé soit de `fallbackCat` (per-cat REST) soit de `links.category.href` (synthétique pour la forme globale future).
- `core/data/flags/RestFlagMappersTest` : assertion contractuelle sur la fixture capturée `rest_cat23_participated.json` + cas défensifs synthétiques (champs absents, bucket inconnu, href malformé).
- `core/data/flags/DefaultFlagRepositoryTest` : tests sur la fixture capturée + mock `ForumRepository` pour la liste des catégories ; couvre fan-out per-cat, pagination multi-page (synthétique), `Failure` propagé depuis le réseau ou la liste de catégories.

#### Changed
- `core/data/flags/DefaultFlagRepository` consomme désormais `HfrApiClient.getCategoryFlagTopics(...)` + JSON lenient (`@FlagsJson`) au lieu de `HfrClient.getFlagsPage(...)` + `FlagsListParser`. Le repository injecte aussi `ForumRepository` pour récupérer la liste des catégories publiques ; la voie globale REST `forums/hardwarefr/topics/{bucket}/` n'est pas consommée car son format groupé n'a pas été capturé live (cf. `protocol-hfr.md`). Pagination multi-page implémentée par catégorie. Sémantique observe / refresh / clearSessionCache inchangée.
- `core/data/forum/RestForumDtos.RestTopic.lastPostReadId` : `Int?` → `Long?` pour absorber sans crash un `numreponse` HFR au-delà de `Int.MAX_VALUE`. `core/model/TopicSummary.lastPostReadId` aligné en `Long?` ; `app/RedfaceNavigation` ajoute le narrowing `Long → Int` borné côté category route, déjà présent côté flag.
- `core/model/Flag` : champ `views: Int` retiré (REST ne l'expose pas, aucun consumer UI). `firstUnreadPostId: Long` renommé `lastPostReadId: Long?` pour refléter la sémantique REST `last_post_read_id` (id du dernier post lu, pas du premier non lu).
- `core/domain/flags/FlagRepository` : KDoc rafraîchie Phase 1B.4 → Phase 1D-1.
- `docs/specs/protocol-hfr.md`, `architecture.md`, `models.md`, `navigation.md`, `roadmap.md` + `rest_cat23_participated.source.txt` mis à jour pour acter la voie per-cat consommée et le statut "non capturé" du global.

#### Removed
- `core/parser/flags/FlagsListParser` + ses tests + ses fixtures HTML (`flags_page_owntopic-{1,2,3}.html`).
- `core/network/HfrClient.getFlagsPage(owntopic)` (et son test associé).
- Provider Hilt `provideFlagsListParser` dans `PlatformBindingsModule`.

#### Limites connues
- Le format global REST des drapeaux (`forums/hardwarefr/topics/{bucket}/`, groupé par catégorie) n'a pas été capturé live ; la prod itère donc sur les ~19 catégories publiques en parallèle (OkHttp cap = 5 connexions concurrentes par host). Une PR de suivi pourra capturer le global et basculer la voie de consommation pour économiser N-1 round-trips.

### Added
- `docs/specs/models.md` : nouvelle section **Authentification** documentant `AuthState` (sealed `Anonymous` / `Authenticated(pseudo)`) et `LoginError` (sealed `InvalidCredentials` / `RateLimited` / `Network` / `Unknown`). Le `classDiagram` Mermaid expose la hiérarchie sealed.
- `docs/specs/roadmap.md` Phase 1 : entrée "Login HFR" cochée.

### Changed
- **ADR-002 amendé** : alignement avec la décision originale du cycle [#24 thème 13](https://github.com/ForumHFR/redface2/issues/24#issuecomment-3526003625). La décision actée était **DataStore non chiffré + FBE plateforme + `allowBackup="false"`**, sans clé Keystore custom. La rédaction initiale de l'ADR avait réintroduit une couche AES/GCM Keystore qui n'était pas dans la décision. Rationale : le password transite en clair côté HFR, donc tout chiffrement local du cookie est redondant face à un attaquant runtime.
- `docs/specs/architecture.md` § Stockage sécurisé des credentials : section réécrite (suppression du snippet `Cipher`/`KeyGenParameterSpec`).
- `docs/specs/stack.md` ligne "Stockage sécurisé" : "DataStore + Keystore" → "DataStore non chiffré + FBE plateforme".
- `AGENTS.md` règle Deprecations : alignement sur la nouvelle formulation Option A.

---

## v0.6.0 — 2026-04-25

Réalignement des specs sur la réalité du code après les PR [#78](https://github.com/ForumHFR/redface2/pull/78) (parser HTML topic + AST `PostContent`) et [#80](https://github.com/ForumHFR/redface2/pull/80) (`PostRenderer` Compose, retrait du fragment HTML brut de `Post.content`, sortie de Jsoup hors `:core:parser`). Phase courante : **Phase 1 — Core lecture**.

### Builds AAB Phase 1B → 1C (rétrospectif)

Cette section a été ajoutée a posteriori dans v0.7.0 pour combler le trou de tracking : entre le bootstrap Phase 0 et la livraison Phase 1D, plusieurs AABs ont été émis sans être notés ici. Chaque ligne ne correspond pas à un changement de spec, juste à un slot Play Console consommé.

| versionCode | versionName | Commit | Note |
|---|---|---|---|
| 14 | `0.1.0-phase1b.0` | `99f08c6` | premier upload Play Console interne après livraison Phase 1A |
| 15 | `0.1.0-phase1b.1` | `bcdbc09` | bump Play Console |
| 16 | `0.1.0-phase1b.2` | `15c6c34` | bump Play Console |
| 17 | `0.1.0-phase1b.3` | `940301c` | unread MP count sur `FlagsScreen` |
| 18 | `0.1.0-phase1b.4` | `49eb713` | bump Play Console (prépare le lancement réel auth Phase 1B.1) |
| 19 | `0.1.0-phase1b.5` | `57168e6` | bouton CSAE in-app sur `FlagsScreen` |
| 23 | `0.1.0-phase1b.9` | `00ab443` | drapeaux HFR live + diagnostics login + URLDecoder hotfix (PR [#94](https://github.com/ForumHFR/redface2/pull/94)) — saut de versionCode dû aux builds dogfood intermédiaires consommés en local |
| 24 | `0.1.0-phase1b.10` | `4cc60d3` | hardening session Phase 1B post review (`postRefreshFlags()` + `MaxAge`) |
| 26 | `0.1.0-phase1c.2` | `4fb376a` | Phase 1C-B post review fixes (cf. v0.7.0 ci-dessus pour la suite) |

### Added
- **Slice topic fixe** livré : `TopicScreen` rend une fixture HFR réelle (`topic_khakha_page_146.html`) via le pipeline complet `:core:parser` → AST `PostContent` → `:core:ui` `PostRenderer`, alimenté par `TopicFixtureRepository` en attendant le repository réseau (PR [#78](https://github.com/ForumHFR/redface2/pull/78) + [#80](https://github.com/ForumHFR/redface2/pull/80)).
- `docs/adr/011-postcontent-ast.md` formalise `PostContent` comme AST sémantique commune pour le rendu des posts, alimentée par le HTML HFR lu et le BBCode éditeur (livré PR [#78](https://github.com/ForumHFR/redface2/pull/78) / [#80](https://github.com/ForumHFR/redface2/pull/80)).
- `LICENSE` ajouté à la racine avec le texte officiel **GNU GPL v3**, et `docs/adr/010-licence-client-android.md` formalise le choix de licence du client Android.
- `docs/guides/contributing.md` documente désormais le workflow **MCP documentaire optionnel** : Context7 recommandé, Docfork en fallback, lien vers les setups officiels et cas validés sur AGP 9 / built-in Kotlin et Navigation 3.
- bootstrap **Dev env Docker + Dev Container** : `Dockerfile`, `scripts/docker-dev.sh` et `.devcontainer/devcontainer.json` standardisent l'env Android sur `ghcr.io/cirruslabs/android-sdk:36`.
- CI minimale Phase 0 : workflow GitHub Actions (`detektAll`, `lintDebug`, `testDebugUnitTest`, `:app:assembleDebug`) + `Dependabot` pour `gradle` et `github-actions`.
- stack de tests Phase 0 effectivement bootstrapée dans le repo : **MockK**, **Robolectric** et **Turbine** rejoignent `JUnit 4` et `Konsist` dans le version catalog.
- workflow PR préparé avec `.github/pull_request_template.md` et `.github/CODEOWNERS`.
- `docs/specs/navigation.md` documente le pattern de deep link `cat=prive` pour les MPs (Phase 3).

### Changed
- `AGENTS.md` et `docs/guides/contributing.md` reflètent désormais la **Phase 1 — Core lecture** (Phase 0 bootstrap livrée). Setup pointe sur `./gradlew :app:assembleDebug` au lieu de "pas de build applicatif".
- `AGENTS.md` ne prescrit plus une identité git personnelle (`xat`, `xat@azora.fr`) et les lignes d'attribution IA utilisent désormais `@<demandeur>` pour mieux refléter le caractère multi-contributeur du repo.
- La licence du client Android Redface 2 passe de la mention implicite `Apache 2.0` à **`GPL-3.0-only`** dans le repo (`AGENTS.md`, `README.md`, `docs/guides/contributing.md`).
- le bootstrap Hilt Phase 0 s'aligne sur **Hilt 2.59.2** dans le version catalog, et `docs/specs/stack.md` reflète désormais cette référence d'implémentation.
- l'image Docker / CI de référence est désormais **épinglée par digest** et documentée comme manifest list multi-arch (`amd64` + `arm64`).
- le wrapper `docker-dev.sh` et le dev container ne tournent plus en root par défaut.
- `Dependabot` est recalibré en cadence mensuelle groupée et la CI annule les runs obsolètes sur la même ref.
- `Dependabot` n'ouvre plus une seule PR Gradle fourre-tout : les mises à jour sont désormais regroupées par lanes cohérentes (`build-toolchain`, `androidx-ui-navigation`, `network-imaging`, `test-quality`, etc.) pour faciliter la review.
- les checks Konsist Phase 0 n'acceptent plus des scopes vides silencieux et assertent désormais explicitement un scope non vide avant d'appliquer les règles.
- les specs `models`, `architecture`, `mvi`, `navigation`, `stack`, `methodology`, `roadmap`, `protocol-hfr` et `contributing` s'alignent sur le contrat `PostContent` au lieu de traiter `Post.content` comme une chaîne HTML ou BBCode brute.
- `docs/specs/architecture.md` aligne le tableau `:core:ui` sur la réalité (`theme/` + `post/`, autres sous-packages introduits feature par feature) et signale que plusieurs modules core/feature sont déclarés avec un squelette Gradle vide en attendant leur cycle d'implémentation.
- `docs/specs/navigation.md` réécrit l'exemple Nav 3 sur l'API stable réelle (`NavDisplay(backStack, onBack, entryDecorators, entryProvider)`, `entry<…>`), aligne sur `RedfaceNavKey` sealed, ajoute `ForumRoute` / `SearchRoute` et explicite le couple `TopicRequest` / `TopicScreen.onOpenPage` (alignement spec → code existant).
- `docs/specs/mvi.md` aligne `EditorMode` sur la réalité Phase 1 (placeholder à 3 valeurs : `Reply`, `Edit`, `EditFirstPost`) et trace la cible Phase 2 suivie par [#86](https://github.com/ForumHFR/redface2/issues/86) : `PostEditorMode { Reply, Edit }` + `TopicFormMode { New, EditFirstPost }`.
- `docs/specs/stack.md` documente le caveat insets de `NavigationSuiteScaffold` (status bars non consommées par défaut).
- `docs/specs/models.md` aligne le diagramme mermaid `PrivateMessage` sur la `data class` (ajout `page` + `totalPages`), passe `Post.postIndex` à `Int?` (le parser n'a pas toujours le contexte page/postsPerPage) et déplace `UserProfile` à la Phase 2 (popup profil) avec un renvoi vers l'extension Phase 4.
- `docs/adr/011-postcontent-ast.md` reformule la dette `Post.content: String` ([#65](https://github.com/ForumHFR/redface2/issues/65)) comme **résorbée** par PR [#80](https://github.com/ForumHFR/redface2/pull/80).
- `docs/specs/methodology.md` passe en `nav_order: 0` pour apparaître en premier dans le menu Spécifications (méthode foundationale).

### Fixed
- Spec audit post-#78/#80 ([#84](https://github.com/ForumHFR/redface2/issues/84)) : 21 écarts spec/code détectés et corrigés sans toucher au code.
- 4e passe `/spec-check` + `/spec-audit` + `/spec-reality` (PR #85) : `AdaptiveNavHost` réécrit avec les vraies signatures (`TopicRequest`, `FlagsScreen.onOpenUnreadTopic`, `EditorScreen(mode = String, cat, post)`), localisation de `FlagsScreen` dans `:app` documentée explicitement (pas de `:feature:flags` tant qu'il reste un placeholder), `TopicUiState` Phase 1 documenté comme slice `(request, mode, availablePages)` distinct du contrat cible Phase 2, `HfrParser` surface réelle (Phase 1 = `parseTopicPage` only) annotée par phase, Konsist emplacement réel (`app/src/test/.../ArchitectureKonsistTest.kt`) corrigé, test prefetch flagué Phase 1+ avec `:core:network`, `mvi.md` ajoute `src/test/kotlin/` + pointeur vers `RedfaceNavigation.kt` pour la NavKey, `extensions.md` clarifie le phasage Phase 1-2 (natif) vs Phase 4 (modules Gradle), `Topic.isFirstPostOwner` figé à `false` Phase 1 noté, `Compose Testing` claim aligné sur "câblé pas consommé", `nav_order` réordonné en séquence pédagogique sans trou (Méthodologie → Scope → Stack → Architecture → Navigation → Models → MVI → Extensions → Protocol → Roadmap), mermaid Navigation Graph annoté pour distinguer flow utilisateur des routes typées, élision `// …` remplacée par un pointeur vers le fichier source.

---

## v0.5.1 — 2026-04-19

Réorganisation du site publié : séparation `specs/` / `guides/` et ADRs replacées à la racine `docs/adr/`.

### Added
- `docs/specs/index.md` comme index des pages canoniques publiées. Commit [`b2eab39`](https://github.com/ForumHFR/redface2/commit/b2eab39).
- `docs/guides/index.md` comme index des guides de contribution et de contexte. Commit [`b2eab39`](https://github.com/ForumHFR/redface2/commit/b2eab39).

### Changed
- Site Jekyll réorganisé en deux familles visibles : `docs/specs/` pour les pages canoniques et `docs/guides/` pour les pages d'accompagnement. Commit [`b2eab39`](https://github.com/ForumHFR/redface2/commit/b2eab39).
- ADRs déplacées de `docs/specs/adr/` vers `docs/adr/` pour revenir à une convention de repo plus classique tout en gardant leur rattachement conceptuel aux specs. Commit [`491067a`](https://github.com/ForumHFR/redface2/commit/491067a).
- `docs/index.md`, `README.md`, `AGENTS.md`, `CHANGELOG.md`, `docs/specs/stack.md`, `docs/specs/architecture.md`, `docs/specs/methodology.md`, `docs/guides/contributing.md` et `docs/guides/rationale.md` recâblés sur les nouvelles URLs publiques `/specs/*`, `/guides/*` et `/adr/*`.

### Fixed
- Les URLs publiques des ADRs reviennent en `/adr/*` au lieu de `/specs/adr/*`.
- La navigation du site sépare désormais clairement les pages canoniques des guides de contribution et de contexte.

---

## v0.5.0 — 2026-04-19

Pivot vers méthodologie hybride (SDD + Prototype + TDD). Allègement cross-docs et convention cross-client pour les skills.

### Added
- Méthodologie triple-hybride formalisée dans `AGENTS.md`, `README.md`, `docs/guides/contributing.md`, `docs/guides/rationale.md`.
- `docs/specs/methodology.md` comme **source canonique** de la méthode du projet. Commit [`917e2b4`](https://github.com/ForumHFR/redface2/commit/917e2b4).
- `docs/specs/scope.md` comme **source canonique** du scope produit et des use cases. Commit [`917e2b4`](https://github.com/ForumHFR/redface2/commit/917e2b4).
- `docs/adr/` bootstrappé avec `ADR-000`, `001`, `002`, `008`, `009`. Commit [`917e2b4`](https://github.com/ForumHFR/redface2/commit/917e2b4).
- **Detekt** + **Android Lint** (a11y critique) ajoutés Phase 0 dans `stack.md` et `contributing.md`.
- Règle "Vérification API actuelle" avec mot-clé "stable release" (Context7 / Docfork) dans `AGENTS.md`.
- Smileys HFR : distinction explicite builtin (`:code:`) vs perso (`[:name]`) dans `AGENTS.md`.
- **RedMark** comme candidat de nom ([#21](https://github.com/ForumHFR/redface2/issues/21), attribution Dintr-un-lemn) dans `naming.md`.
- `docs/specs/roadmap.md` : dashboard des phases (taille S/M/L/XL) + flowchart mermaid des dépendances internes et externes (MPStorage2, hfr-redflag Worker).

### Changed
- Skills migrés de `.claude/skills/` vers **`.agents/skills/`** (convention cross-client [agentskills.io](https://agentskills.io/specification)). `.claude/skills` devient un symlink vers `../.agents/skills` pour Claude Code.
- Stack versions : patches retirés de `stack.md` et `contributing.md`, pointeur vers futur `gradle/libs.versions.toml` comme source of truth.
- **Konsist gardé Phase 0** (revirement cf. [#22](https://github.com/ForumHFR/redface2/issues/22)) — enforcement structurel multi-LLM.
- `docs/features.md` devient `docs/specs/extensions.md` pour clarifier que cette page couvre les **extensions communautaires**, pas le scope produit global. Commit [`917e2b4`](https://github.com/ForumHFR/redface2/commit/917e2b4).
- `README.md`, `docs/index.md`, `docs/guides/contributing.md`, `docs/guides/rationale.md`, `AGENTS.md`, `docs/specs/stack.md`, `docs/specs/architecture.md`, `docs/specs/models.md`, `docs/specs/mvi.md` et `docs/specs/roadmap.md` recâblés autour des nouvelles sources canoniques. Commit [`917e2b4`](https://github.com/ForumHFR/redface2/commit/917e2b4).
- `mvi.md` : encadré méthodologie hybride en tête, Screen Compose détaillé remplacé par liste des patterns invariants (prototype-first).
- `architecture.md` : sections Protocole HFR et règle Prefetch non-authentifié dédoublonnées — `protocol-hfr.md` reste la source unique.
- Phase 5 Polish détaillée avec sous-items Play Store (Fastlane vs Gradle Play Publisher, beta testing, compte développeur ForumHFR).
- Décisions design [#9](https://github.com/ForumHFR/redface2/issues/9) documentées dans `stack.md` (seed `#A62C2C`, dynamic OFF, Roboto, BBCode hybride).
- **Navigation** : Compose Navigation 2.9 type-safe → **Compose Navigation 3**. Première réécriture de `docs/specs/navigation.md` vers les routes `@Serializable` implémentant `NavKey`, `NavBackStack<NavKey>`, deep linking via parsing `Uri` manuel et intégration `ListDetailPaneScaffold` M3 Adaptive. L'API exacte a ensuite été réalignée en v0.6.0 sur `NavDisplay(backStack, onBack, entryProvider)`. Cf. [#23](https://github.com/ForumHFR/redface2/issues/23) + commit [`2464ac9`](https://github.com/ForumHFR/redface2/commit/2464ac9).
- **HTTP** : OkHttp 4.12 → **OkHttp 5.3+** (stable depuis 07/2025, Happy Eyeballs, DoH, `callTimeout` via `kotlin.time.Duration`, `mockwebserver3`). Publié comme projet Kotlin Multiplatform ; le report KMP côté Redface ([#2](https://github.com/ForumHFR/redface2/issues/2)) est un choix de scope, pas une incompatibilité. Pas de dette de migration : on démarre neuf. Cf. [#23](https://github.com/ForumHFR/redface2/issues/23) + commit [`2464ac9`](https://github.com/ForumHFR/redface2/commit/2464ac9).
- **Stockage credentials** : simplification finale — uniquement **cookies de session HFR chiffrés** (DataStore + Keystore + Cipher AES/GCM). Pas de password stocké, pas de re-login transparent, pas de biométrie. À l'expiration de session, l'utilisateur ré-entre son mot de passe. `docs/specs/architecture.md` et `docs/specs/protocol-hfr.md` mis à jour. Cf. [#23](https://github.com/ForumHFR/redface2/issues/23).
- `docs/specs/extensions.md` : nouvelle sous-section "Chargement d'images lourdes" (preview + tap-to-full, auto-detect thumbs HFR, data saver mode). Cf. [#23](https://github.com/ForumHFR/redface2/issues/23).

### Decided
- **Credentials Option A** : DataStore + Keystore (sans Tink, sans password stocké, sans biométrie) pour simplifier la stack.
- **Navigation 3** retenu pour démarrage neuf (stable depuis 10 jours, Compose-first).
- **OkHttp 5** retenu ; Ktor reporté avec KMP post-v1.
- **Roborazzi** non retenu MVP (re-évaluable Phase 4+).
- Coverage hybride différenciée (100% parser/TDD, guidée par risque ailleurs), pas de gate chiffré.
- Smoke test HFR : mensuel (cron `0 2 1 * *`) pour sélecteurs CSS + catégories/sous-catégories.
- Nombre élevé de modules Gradle conservé ([#4](https://github.com/ForumHFR/redface2/issues/4)).
- **Images lourdes** : preview + tap-to-full par défaut, data saver mode en settings, pas de proxy tiers (privacy).

### Removed
- `drafts/audit-v04.md` et `drafts/deep-audit-prompt-v04.md` (archivés dans tag `archive/drafts-v0.4.0`).
- Gantt avec dates calendaires dans `roadmap.md` (remplacé par dashboard).
- Phase 5 "Migration automatique Redface v1" (hors scope) dans `roadmap.md`.

### Fixed
- Navigation Jekyll réordonnée avec `nav_order` uniques pour les pages publiées après ajout de `scope.md`, `methodology.md` et renommage `extensions.md`. Commit [`917e2b4`](https://github.com/ForumHFR/redface2/commit/917e2b4).
- **Cohérence AGENTS.md** : clause "Couverture 100% sur parser, database, ViewModels" contredisait la section Méthodologie ("pas d'objectif 100%"). Alignée sur la couverture hybride différenciée (100% transformers parser uniquement, guidée par risque ailleurs). Commit [`079ed4e`](https://github.com/ForumHFR/redface2/commit/079ed4e).
- **Cohérence `contributing.md`** : "smoke test CI hebdomadaire" (l.225) contredisait le cron mensuel `0 2 1 * *` défini l.144. Aligné sur mensuel. Commit [`079ed4e`](https://github.com/ForumHFR/redface2/commit/079ed4e).
- **Modèles canoniques** : `UserSettings` (référencé dans `protocol-hfr.md` l.313 et `models.md` l.147) et `EditInfo` (retourné par `HfrParser.parseEditPage` dans `architecture.md` l.214) étaient cités sans définition. Data classes canoniques ajoutées dans `models.md` (postsPerPage, isFirstPost, subject?, poll?, etc.). Commit [`079ed4e`](https://github.com/ForumHFR/redface2/commit/079ed4e).
- **API Compose Navigation 3** : exemples `docs/specs/navigation.md` migrés vers `NavKey` et `NavBackStack<NavKey>` ; l'alignement final sur `NavDisplay(backStack, onBack, entryProvider)` est corrigé en v0.6.0. Les versions antérieures utilisaient `backStack.push()` et `SceneStrategy.SingleTop` qui n'existent pas dans la stable. Commit [`2464ac9`](https://github.com/ForumHFR/redface2/commit/2464ac9).
- **OkHttp 5 KMP** : l'affirmation "non-compat KMP" dans `stack.md` était factuellement fausse — OkHttp 5 est publié comme projet KMP. Le report KMP côté Redface est un choix de scope, pas une incompatibilité. Commit [`2464ac9`](https://github.com/ForumHFR/redface2/commit/2464ac9).
- **Source déprécation EncryptedSharedPreferences** : `architecture.md` citait `1.1.0-alpha07` (04/2025). Corrigé sur la source officielle `1.1.0-beta01` (04/06/2025) puis deprecated en `1.1.0`. Les raisons StrictMode + keyset corruption deviennent des signaux terrain, pas la formulation officielle Google. Commit [`2464ac9`](https://github.com/ForumHFR/redface2/commit/2464ac9).

---

## v0.4.0 — 2026-04-16

Audit profond : 42/53 findings résolus sur 6 batches. Drafts d'audit archivés dans le tag `archive/drafts-v0.4.0`.

### Added
- `docs/specs/protocol-hfr.md` (390 lignes) : endpoints HFR, form fields par endpoint, `hash_check`, `verifrequet`, `numreponse`, `listenumreponse`, `cryptlink`, smileys (2 sources), sessions, détection 403, edge cases, fixtures.
- Material 3 Adaptive (`NavigationSuiteScaffold`, `ListDetailPaneScaffold`, `SupportingPaneScaffold`, `WindowSizeClass`), Edge-to-edge Android 15+, Predictive back (`PredictiveBackHandler`) dans `stack.md` et `navigation.md`.
- Compose Navigation 2.9 type-safe dans `navigation.md` (`@Serializable TopicRoute`, `toRoute()`).
- Enforcement architecture : **Konsist** (vs ArchUnit) avec exemples de règles dans `architecture.md`.
- Screenshot testing : **Roborazzi** (4 variants/écran) dans `contributing.md`.
- 5 skills au format [agentskills.io](https://agentskills.io/specification) (`hfr-post`, `bump-version`, `spec-audit`, `spec-check`, `parse-fixture`) + 2 stubs (`m3-check`, `m3-screen`).
- `SKILLS.md` racine (index humain multi-LLM), `.github/ISSUE_TEMPLATE/` (feature, bug, spec-question).

### Changed
- `AGENTS.md` devient **source of truth** multi-LLM (anciennement `CLAUDE.md`). `CLAUDE.md`, `GEMINI.md`, `.github/copilot-instructions.md` deviennent des symlinks.
- Stack versions alignées sur stable 04/2026 : Kotlin 2.3.20, compose-bom 2026.03.01, Hilt 2.56, Room 2.8.4, Coil 3.4.0, Jsoup 1.22.1, +DataStore, +Tink, +Konsist, +Roborazzi.
- `:core:ui` détaille 6 sous-packages (`theme/`, `components/`, `adaptive/`, `semantics/`, `util/`, `extensions/`).
- `PrivateMessage` enrichi avec `messages: List<PMMessage>`, `page`, `totalPages`.

### Fixed
- Topic HFR : `cat=23, post=29332` (Redface v1 d'Ayuget, 2015) → `cat=23, post=35395` (Redface 2, XaTriX 11/04/2026).
- Couverture Android 10+ : 96% (incorrect) → ~88-90%.
- `ImageProvider` enum → deux interfaces séparées `UploadProvider` et `RehostProvider` (violation de typing : `ImageProvider.REHOST` ne supportait pas `upload`).

### Security
- Sécurité credentials : `EncryptedSharedPreferences` (déprécié par Google 04/2025, StrictMode violations + crashs keyset corruption OEMs) remplacé par **DataStore + Google Tink + Android Keystore** (révisé en Option A sans Tink dans cycle #24).

---

## v0.3.1 — 2026-04-15

Audit #1 appliqué (26/26 points) + rationale.md répondant aux 4 questions de gig-gic, Corran Horn, ezzz, Ayuget. Alternative 2 "faire tourner un LLM sur v1" argumentée et écartée.

## v0.3.0 — 2026-04-13

Architecture auditée (issue [#14](https://github.com/ForumHFR/redface2/issues/14)), 26 points relevés et corrigés. 23 modules Gradle : 8 core (model, domain, data, network, parser, database, ui, extension) + 7 features base (forum, topic, editor, messages, auth, search, settings) + 8 extensions (Phase 4).

## v0.2.0 et antérieur

Versions initiales des specs. Voir `git log --oneline` pour l'historique détaillé.
