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
- **Repère « Dernier message lu »** (#1323). En reprise depuis les Drapeaux, le repère et la surbrillance de reprise disparaissent au changement de page. Si la page du dernier message lu est choisie via « Aller à une page », le repère et la surbrillance peuvent réapparaître au retour sur cette page.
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

- **État de lecture des MP** (#313, #361). HFR indique si chaque conversation est lue ou non lue. La dernière page consultée de chaque conversation est conservée sur l'appareil. Le badge est calculé à partir des conversations non lues de la première page de la boîte de réception.

## Réglages

- **Options « À venir » des sous-pages dédiées** (#494). La recherche affiche les options prévues pour Affichage, Images et Compte HFR. Parmi ces sous-pages, seule « Compte HFR et à propos » affiche une option prévue, « Avatars, signatures, messages par page », en grisé (#311).
- **Rôle du hamburger non défini.** L'icône hamburger de la barre de recherche des réglages est présente mais désactivée : son rôle (tiroir de navigation ?) est à définir (cf. #494).

## Navigation et chrome

- **Hauteur de la barre du bas** (#515, #666). Sur téléphone, la barre compacte mesure environ 64 dp avec les libellés et 52 dp sans les libellés, hors barre système. Les cibles tactiles gardent une hauteur d'au moins 48 dp.
- **Effet « contenu sous la barre » = tonal, pas de flou.** L'effet de profondeur sous la search app bar est une translucidité tonale + scrim (idiome Material 3), pas un vrai flou « frosted glass » (techniquement fragile en Compose, non standard M3). Une barre extensible/collapsante reste à explorer (cf. #516).
- **Plein écran / barre système Android.** Masquer la barre de navigation système du bas (3 boutons) est un mode immersif : Android impose son **réaffichage transitoire** au swipe depuis le bas (on ne peut pas la supprimer définitivement). Le rendu exact varie en gestuel vs 3-boutons (cf. #518). Tant que des barres sont masquées, ce réaffichage transitoire **ne redéclenche aucune dépêche d'insets** côté app (comportement Android documenté) : une barre transitoire se superpose au contenu, elle ne le décale pas.
- **Visionneuse d'images — plein écran au tap, plus à l'ouverture (#1388).** Depuis la 0.59.0, la visionneuse n'impose plus le plein écran : à l'ouverture, sa barre d'actions et les barres système Android sont visibles ensemble (modèle Google Photos) ; un tap simple masque les deux, un second les ramène. À la fermeture, le shell — **unique écrivain** de la fenêtre — réapplique l'état #518 **courant** ; il ne rejoue pas une révélation au défilement antérieure (l'écran de lecture la re-signale de lui-même au défilement suivant, comportement #518 normal). Le réglage « mode immersif » (#518) borne la règle : s'il est actif, la barre de navigation Android reste masquée en permanence dans la visionneuse, **sans exception** — la révélation au défilement (#518 follow-up) n'y est pas prise en compte, elle appartient aux écrans de lecture. Conséquence directe : quand la barre d'actions est visible, la barre Android est « réelle » (ses insets sont dépêchés) et la barre d'actions se pose au-dessus — plus de chevauchement. Les barres visibles au-dessus du fond noir de la visionneuse passent en icônes claires quel que soit le thème de l'app, et retrouvent le contraste du thème à la fermeture.

## Rédaction

- **Émoticônes de ponctuation dans l'aperçu** (#873). Les codes tels que `:)` ou `:D` restent en texte. L'aperçu interprète les smileys standard de la forme `:code:` et les smileys personnels `[:nom]`.
- **Smileys : favoris de l'appareil et Top d'usage locaux** (#1154, `0.65.0`). Ils sont gardés sur l'appareil, par compte, sans synchronisation entre appareils ; ils restent après une déconnexion et réapparaissent à la reconnexion du même compte. Une mort du processus juste après un envoi peut perdre un comptage d'usage (ADR-019).
- **Smileys : favoris HFR lus depuis le formulaire** (#1154, `0.65.0`). Un favori retiré sur le site après l'ouverture du formulaire reste affiché jusqu'au rechargement du formulaire (`protocol-hfr.md`, limite acceptée). L'appui long sur un smiley pendant la lecture n'ouvre pas encore son détail (#1498).
- **Rédaction longue : défilement interne, hauteur contrainte en paysage** (#447, #1263, #1406, `0.60.0`). Le champ repose sur `BasicTextField(TextFieldState, …)` et son `ScrollState` : le contenu défile dans le champ, le curseur reste visible pendant la frappe et les poignées suivent une sélection étendue. L'éditeur de post range désormais son titre, sa barre d'outils et l'aperçu dans la même zone défilante que les autres contrôles ; dans les quatre éditeurs, les alertes passent en tête. Dès que 220 dp restent disponibles pour la zone et le champ, 160 dp sont réservés à la saisie. Limite restante : en paysage avec le clavier ouvert, il peut ne rester que quelques dizaines de dp disponibles. La zone de contrôles est alors très basse (≈ 33 dp dans le cas de budget analysé) et doit être parcourue par défilement pour exposer ses contrôles ; masquer le clavier rend l'espace au brouillon.

## Réseau

- **Préchargement des sujets et des MP** (#361). Les pages voisines d'un sujet sont préchargées sans session HFR pour préserver les drapeaux. Pour les MP, l'app utilise la session pour précharger les pages voisines de la conversation ouverte. Rien n'est préchargé depuis la liste des MP ([ADR-018]({{ site.baseurl }}/adr/018-mp-cache-disque-opt-in), décision 7).
- **Ouverture des liens HFR** (#127, #1032). Redface 2 ne contrôle pas le domaine `forum.hardware.fr`. L'association s'active manuellement dans les réglages Android. Dans « Réseau et cache », la ligne « Ouverture des liens HFR » indique le statut à partir d'Android 12 et ouvre les réglages système. Un lien comme `/forum1.php?cat=23` ouvre la liste des sujets de la catégorie dans l'onglet Forum. Les liens vers un message précis acceptent le fragment `#t<id>`. Si un lien reçu ne correspond à aucun écran, l'app tente de l'ouvrir dans le navigateur.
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
