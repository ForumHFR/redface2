---
layout: default
title: Limitations connues et compromis assumés
parent: Guides
nav_order: 9
permalink: /guides/known-issues
---

# Limitations connues et compromis assumés

Liste de référence des limitations connues de Redface 2 et des compromis **assumés**. Chaque entrée indique l'issue de suivi quand il y en a une.

> Convention : un point listé ici est un **comportement attendu** (compromis documenté) ou une **limite plateforme**, pas une régression. Les vrais bugs vivent dans les issues, pas ici.

## Lecture et rendu

- **Modèle de contenu de post gelé.** L'AST `PostContent` est sérialisé en base (Room) : ajouter un nouveau type de bloc/inline impose une migration. Les évolutions de rendu réutilisent les primitives existantes (ex. `LineBreak`) tant que possible.
- **Repère « Dernier message lu » et liseré d'ancre rejoués au retour sur la page d'atterrissage** (#953/F4, bêta 0.37.0). Depuis le moteur de pagination in-ViewModel (#895), un changement de page préserve `scrollTo` et `forceRefresh` dans la requête ; or les deux surfaces visuelles les lisent en direct. Revenir sur la page d'arrivée dans la même session ré-affiche donc le bandeau et le liseré, déjà vus. **Strictement visuel** : le canal d'effet est latché (aucun scroll rejoué), le bypass de TTL a son propre latch consommable (aucun rechargement réseau), et les ancres persistées ne sont pas touchées. Correctif cadré pour l'après-bêta — dériver les deux surfaces du latch de consommation existant — suivi par #1323.
- **Taille des smileys personnels** (#175, `0.3.26`). Les petits smileys gardent leur taille d'origine. Les plus grands sont réduits au besoin pour respecter les plafonds de taille et tenir dans la largeur du texte.
- **Ascenseur de lecture par message** (#377). Dans un sujet ou une conversation MP, faire glisser la poignée fait sauter la liste au début de l'élément visé.
- **Balayage des pages d'un sujet ou d'une conversation MP** (#1712, `0.76.0`). Avec les volets jointifs, le premier balayage sur une page lourde peut s'accompagner d'un à-coup. Dans un sujet, si HFR rectifie la page demandée après l'affichage du cache, la correction s'affiche sans glissement.
- **Numéro du message** (#362, `0.8.0`). Il n'est pas affiché sur la carte du message ; il figure dans son menu « ⋯ ».

## Drapeaux et listes

- **Fraîcheur du cache de drapeaux.** Le compteur de réponses et le dernier posteur affichés peuvent être périmés jusqu'au prochain rafraîchissement (cache REST + Room). Le rafraîchissement automatique (#378/#421) couvre le cas ; un écart résiduel relève de la fraîcheur, pas d'un mauvais mapping (cf. #331, #501).
- **Sujets épinglés dans les Drapeaux** (#251). Les listes REST de drapeaux de HFR omettent les sujets épinglés. L'app les récupère par une lecture supplémentaire des sujets récents de chaque catégorie ; si cette lecture échoue, un épinglé suivi peut manquer et l'écran indique « Épinglés non chargés pour… » jusqu'à l'actualisation suivante.
- **Raccourci « +lus » des Drapeaux** (#179, #751). Un nouvel appui sur l'onglet déjà sélectionné (Mes sujets, Lu, Favoris, DT) bascule le filtre « Non-lus uniquement ». Il ne change pas le regroupement par catégorie, qui garde son propre réglage.
- **Catégories vides en vue groupée** (#179). La vue groupée peut afficher les catégories sans sujet dans l'onglet courant. L'option « Masquer les catégories sans non-lu » permet de retirer ces sections vides.

## Profil

- **Lien « Configuration matérielle » seulement si HFR le propose** (#1467, `0.65.0`). L'app suit la page profil HFR : quelques membres ont une configuration non vide que HFR ne lie pas sur leur profil, et n'ont donc pas de lien (`protocol-hfr.md`, constat du 31/10/2026).

## Messages privés

- **Pas de drapeau lu/non-lu serveur.** HFR n'expose aucun état lu/non-lu serveur pour les MP : l'app s'appuie sur une heuristique (dot binaire par conversation). Le compteur de badge est donc une estimation côté client, recalculée à la lecture (cf. #313, #361).

## Réglages

- **Options « À venir » des sous-pages dédiées.** Les options planifiées (grisées) des catégories adossées à une sous-page propre — Affichage, Images, Compte — restent **cherchables** mais ne s'affichent pas en naviguant ces sous-pages (UI dédiée, hors catalogue générique). Les autres catégories les listent (cf. #494).
- **Rôle du hamburger non défini.** L'icône hamburger de la barre de recherche des réglages est présente mais désactivée : son rôle (tiroir de navigation ?) est à définir (cf. #494).

## Navigation et chrome

- **Barre du bas ≈ 64 dp minimum.** La barre de navigation basse ne descend pas sous ~64 dp (`ShortNavigationBarCompact`) : aller plus bas violerait le plancher de cible tactile d'accessibilité (48 dp). Une réduction « de moitié » n'est pas possible proprement (cf. #515).
- **Effet « contenu sous la barre » = tonal, pas de flou.** L'effet de profondeur sous la search app bar est une translucidité tonale + scrim (idiome Material 3), pas un vrai flou « frosted glass » (techniquement fragile en Compose, non standard M3). Une barre extensible/collapsante reste à explorer (cf. #516).
- **Plein écran / barre système Android.** Masquer la barre de navigation système du bas (3 boutons) est un mode immersif : Android impose son **réaffichage transitoire** au swipe depuis le bas (on ne peut pas la supprimer définitivement). Le rendu exact varie en gestuel vs 3-boutons (cf. #518). Tant que des barres sont masquées, ce réaffichage transitoire **ne redéclenche aucune dépêche d'insets** côté app (comportement Android documenté) : une barre transitoire se superpose au contenu, elle ne le décale pas.
- **Visionneuse d'images — plein écran au tap, plus à l'ouverture (#1388).** Depuis la 0.59.0, la visionneuse n'impose plus le plein écran : à l'ouverture, sa barre d'actions et les barres système Android sont visibles ensemble (modèle Google Photos) ; un tap simple masque les deux, un second les ramène. À la fermeture, le shell — **unique écrivain** de la fenêtre — réapplique l'état #518 **courant** ; il ne rejoue pas une révélation au défilement antérieure (l'écran de lecture la re-signale de lui-même au défilement suivant, comportement #518 normal). Le réglage « mode immersif » (#518) borne la règle : s'il est actif, la barre de navigation Android reste masquée en permanence dans la visionneuse, **sans exception** — la révélation au défilement (#518 follow-up) n'y est pas prise en compte, elle appartient aux écrans de lecture. Conséquence directe : quand la barre d'actions est visible, la barre Android est « réelle » (ses insets sont dépêchés) et la barre d'actions se pose au-dessus — plus de chevauchement. Les barres visibles au-dessus du fond noir de la visionneuse passent en icônes claires quel que soit le thème de l'app, et retrouvent le contraste du thème à la fermeture.

## Rédaction

- **Émoticônes de ponctuation dans l'aperçu** (#873). Les codes tels que `:)` ou `:D` restent en texte. L'aperçu interprète les smileys standard de la forme `:code:` et les smileys personnels `[:nom]`.
- **Smileys : favoris de l'appareil et Top d'usage locaux** (#1154, `0.65.0`). Ils sont gardés sur l'appareil, par compte, sans synchronisation entre appareils ; ils restent après une déconnexion et réapparaissent à la reconnexion du même compte. Une mort du processus juste après un envoi peut perdre un comptage d'usage (ADR-019).
- **Smileys : favoris HFR lus depuis le formulaire** (#1154, `0.65.0`). Un favori retiré sur le site après l'ouverture du formulaire reste affiché jusqu'au rechargement du formulaire (`protocol-hfr.md`, limite acceptée). L'appui long sur un smiley pendant la lecture n'ouvre pas encore son détail (#1498).
- **Rédaction longue : défilement interne, hauteur contrainte en paysage** (#447, #1263, #1406, `0.60.0`). Le champ repose sur `BasicTextField(TextFieldState, …)` et son `ScrollState` : le contenu défile dans le champ, le curseur reste visible pendant la frappe et les poignées suivent une sélection étendue. L'éditeur de post range désormais son titre, sa barre d'outils et l'aperçu dans la même zone défilante que les autres contrôles ; dans les quatre éditeurs, les alertes passent en tête. Dès que 220 dp restent disponibles pour la zone et le champ, 160 dp sont réservés à la saisie. Limite restante : en paysage avec le clavier ouvert, il peut ne rester que quelques dizaines de dp disponibles. La zone de contrôles est alors très basse (≈ 33 dp dans le cas de budget analysé) et doit être parcourue par défilement pour exposer ses contrôles ; masquer le clavier rend l'espace au brouillon.

## Réseau

- **Prefetch non authentifié — volontaire.** Le préchargement utilise des requêtes non authentifiées, délibérément, pour **ne pas marquer les drapeaux comme lus** côté serveur.
- **Deep links HFR — association manuelle au domaine tiers.** Redface 2 ne contrôle pas `hardware.fr` et ne peut donc pas y publier le fichier `assetlinks.json` requis pour `autoVerify` : Android ne peut pas imposer l'ouverture automatique dans l'app. L'utilisateur doit autoriser manuellement Redface 2 pour les liens HFR dans les réglages système (ou choisir l'app dans le sélecteur). Depuis #1032, ce statut est rendu découvrable : la ligne Réglages → « Réseau et cache » → « Ouverture des liens HFR » indique si Redface 2 est l'app par défaut pour `forum.hardware.fr` (état lu via `DomainVerificationManager`, API 31+ ; « inconnu » avant Android 12 (API < 31)) et ouvre directement l'écran système « Ouvrir par défaut ». Une URL captée mais non routable — profil, listing, slug inconnu, MP — est renvoyée explicitement vers le navigateur, sans échec silencieux ni boucle vers Redface 2. Les fragments (`#t<id>`) restent parsés dans `RedfaceApp`, car Compose Navigation 3 ne les gère pas nativement (cf. #127, #1032).
  - **Navigateurs tiers — Firefox a sa propre politique.** Firefox Android possède un réglage interne « Ouvrir les liens dans les applications » (Réglages → Avancé → *Toujours* / *Demander* / *Jamais*), **désactivé par défaut** et **indépendant** de l'« Ouvrir par défaut » d'Android que gère Redface 2. Deux conséquences : (a) un lien HFR **tapé dans Firefox** reste dans Firefox tant que ce réglage n'est pas sur *Toujours*, même si Redface 2 est l'app par défaut au niveau système ; (b) à l'inverse, « ouvrir dans le navigateur » depuis l'app peut **revenir dans Redface 2** si Firefox est sur *Toujours*/*Demander* et redélègue l'URL HFR (Redface 2 étant handler du domaine ; Firefox ouvre sans dialogue quand l'app appelante et l'app cible sont la même). Contournement : régler Firefox sur *Jamais*, ou choisir un autre navigateur. Pour un domaine **non vérifié** (cas de `hardware.fr`), la délégation de Firefox reste partielle même en *Toujours*, contrairement à Chrome (Fenix #12480 / #15202). Chrome, lui, suit l'approbation système.

## Développement et tests

- **Messages de débogage dans le journal Android** (#1390). Les traces de débogage (`Log.d` compris) restent présentes dans les versions bêta et de production. Logcat ne se lit que par `adb logcat`, un rapport de bug système ou un accès root. À la connexion, le mot de passe est masqué et la valeur des cookies n'est pas écrite ; les traces contiennent en revanche le pseudonyme saisi et, lors de certaines erreurs réseau, l'URL de la requête. Un rapport de bug ou une capture logcat partagés les contiennent donc.
- **Regex : Android utilise ICU, plus strict que la JVM.** Les accolades littérales `{` et `}` doivent être échappées hors quantificateur (dans une classe de caractères `[…]` elles sont légales, mais la convention du projet les échappe aussi) ; les tests unitaires JVM ne détectent pas cet écart de syntaxe. Le hotfix `0.59.4` ([#1414](https://github.com/ForumHFR/redface2/issues/1414)) a corrigé le motif refusé au retour du sélecteur d'images et ajouté un repli fail-closed vers `<redacted>` ; la garde `DiagnosticRedactorPatternSyntaxTest` vérifie les sources des regex du caviardage des diagnostics.

## Hors de portée de l'app

- **Écran de démarrage système** (#386). À partir d'Android 12, l'écran de démarrage affiché par Android suit le thème du système. Il peut donc différer du thème choisi dans l'app. La fenêtre de Redface 2 applique le thème choisi dans l'app dès son propre démarrage.
- **Photo locale absente de l'index MediaStore** (#988). Dans le cas signalé sur Pixel 10 Pro sous Android 17, seul le fournisseur cloud proposait la photo, puis échouait à l'ouvrir. Depuis la bêta `0.60.0`, un retour vide du sélecteur affiche « Aucune image reçue du sélecteur » (#1420). Pour joindre la photo, choisissez « Explorateur de fichiers » dans le réglage « Sélecteur d'images ». Un redémarrage du téléphone ou une modification du fichier depuis un explorateur, comme le renommer ou le déplacer, a permis de retrouver la photo dans le sélecteur de photos. Désactiver l'application de médias cloud n'est pas un contournement : dans ce cas, la photo disparaissait du sélecteur.

## Messages privés et DT : compromis

- **Écriture MPStorage : opt-in, désactivée par défaut.** La mécanique de write-back (read-modify-write préservant les namespaces tiers du document JSON, cap 256 KiB, document cible déterministe) est livrée et son contrat a été validé en live. Le déclencheur automatique (#597) n'écrit la position de lecture DT que si l'option de synchronisation en écriture est activée dans les réglages MP ; sans elle, aucun POST n'est émis. La synchronisation bidirectionnelle complète entre appareils reste l'umbrella #6 (ADR-014 §4).
- **Onglet « DT » — première page de l'inbox seulement.** La liste des MultiMP se base sur la 1ʳᵉ page de la boîte (conversations récentes) ; le balayage multi-pages est différé (coût du scan MPStorage). Le badge « reprise p.N » est une **position de reprise de lecture** (MPStorage), **pas** un état lu/non-lu — le non-lu vient du dot inbox (`hasUnread`). Pas de « vrais » `Flag` MP (HFR n'expose pas de drapeaux côté MP).
- **Recherche intra-topic — navigation résultat suivant/précédent (#894).** En mode **non filtré** (case « Filtrer » décochée), des flèches « précédent / suivant » sautent entre les correspondances via le curseur `currentnum`. Détails du contrat HFR (vérifié live) : un pas vers l'avant POST `transsearch.php` **sans** `firstnum`/`dep` (renvoyer `firstnum` ré-ancre HFR sur la 1ʳᵉ correspondance et bloque la progression) ; HFR est **forward-only** (pas d'endpoint « précédent ») → l'historique des curseurs visités est tenu côté client dans le ViewModel et rejoué pour reculer. Fin des résultats détectée quand le curseur renvoyé est absent des posts de la page (sentinel) → message sobre, pas de navigation. Le cas « **aucun résultat** » (mot trop fréquent déclenchant la règle des 50 % du fulltext MyISAM de HFR, ou terme absent) rend une page « aucune réponse n'a été trouvée » → état `NoResults` distinct d'une erreur réseau (comportement HFR, pas un bug app). En mode **filtré**, la page renvoyée EST la liste des correspondances → pas de navigation par résultat.

---

*Page maintenue au fil de l'eau : ajouter ici tout compromis délibéré ou limite plateforme nouvellement constaté, avec un lien vers l'issue de suivi.*
