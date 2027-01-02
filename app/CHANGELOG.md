# Changelog — application

Suivi des AAB générés (`./gradlew :app:bundleRelease`) avec le format inspiré de [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/).

À ne pas confondre avec [`CHANGELOG.md`](../CHANGELOG.md) à la racine, qui suit les versions des **specs**. Ici on suit les versions binaires (`versionCode` / `versionName`) et leur statut de distribution.

Statuts possibles d'une release :

- `local` — l'AAB existe sur une machine de dev, pas distribué
- `internal` — uploadé sur le canal Play Console *internal testing* (canal `dev` de la CD)
- `closed` — uploadé sur le canal Play Console *closed testing* (ancien canal alpha de l'app unique)
- `open` — uploadé sur le canal Play Console *open testing* (canal `beta` de la CD, depuis #233)
- `production` — disponible publiquement sur Play Store

Workflow (depuis #304, CD rev. 4) : le **`versionCode` n'est plus bumpé à la main** — il est alloué au dispatch par le **registre de tags git** (`max(app-v<N>, plancher build.gradle.kts) + 1`, partagé entre les canaux beta et dev). **On DOIT bumper `versionName`** dans `app/build.gradle.kts` avant chaque ship **beta** (ou prod) — F-Droid affiche les versions par `versionName`, donc deux builds au même `versionName` = doublon « X.Y.Z » (cf. `app-v84`/`app-v85`, tous deux `0.5.0`). Un guard CI dans `release.yml` refuse un ship beta dont le `versionName` n'a pas été bumpé. On ajoute une entrée ici, puis on dispatche `gh workflow run release.yml --ref main -f channel=beta|dev`. Quand l'AAB part vers un canal Play Console, mettre à jour le statut de la version concernée.

---

## `0.78.11` — `internal` (dev) — 2027-01-02

Accents « Rouge RF1 » et Rose ([#1898](https://github.com/ForumHFR/redface2/issues/1898)) :
- « Rouge RF1 » reste vif sur le fond noir, les gris, « Blanc » et « Gris RF1 ». Il devenait terne dès qu'on quittait le fond d'origine.
- Rose, l'accent par défaut, retrouve son rouge profond en thème clair sur « Blanc » et « Gris RF1 ». Le thème clair change donc un peu pour qui n'a rien réglé.
- Ne changent pas : Rose en thème sombre, les fonds d'origine, les autres accents et les couleurs du système.

Drapeaux ([#1885](https://github.com/ForumHFR/redface2/issues/1885)) :
- « Style du texte » : « Standard » s'appelle maintenant « Normal », comme pour les titres non lus et l'interligne.

Limite connue :
- Avec « Rouge RF1 », les liens des signatures restent peu contrastés sur vos propres messages, sauf sur les gris du fond sombre réglable.

## `0.78.10` — `internal` (dev) — 2027-01-02

Interligne des messages au choix ([#1897](https://github.com/ForumHFR/redface2/issues/1897)) :
- Réglages > Affichage > « Interligne des messages » : « Serré », « Normal » (par défaut, comme avant) ou « Aéré », avec un exemple.
- Le choix vaut pour les sujets, les MP, les citations, les signatures et l'aperçu de l'éditeur. Les listes de sujets, les menus et les blocs de code ne changent pas.

Drapeaux ([#1885](https://github.com/ForumHFR/redface2/issues/1885)) :
- « Style du texte » : « Actuel » s'appelle maintenant « Standard ».

Limite connue :
- En « Serré », un smiley plus haut que la ligne, comme `:jap:`, agrandit sa ligne.

## `0.78.9` — `internal` (dev) — 2027-01-02

Listes à puces, dans les sujets et les messages privés ([#1830](https://github.com/ForumHFR/redface2/issues/1830)) :
- Les lignes vides avant et après une liste sont celles du site. L'app mettait le même petit espace partout.
- La liste est en retrait, et une puce sur plusieurs lignes reste alignée sous son texte.
- Un message déjà enregistré sur le téléphone garde l'ancien affichage jusqu'à son prochain chargement.

## `0.78.8` — `internal` (dev) — 2027-01-02

Fond sombre réglable, dans Réglages > Affichage > Couleurs ([#1884](https://github.com/ForumHFR/redface2/issues/1884)) :
- Un curseur règle le fond, du noir au gris de Redface 1, avec des boutons − et +, trois raccourcis (« Noir », « Gris foncé », « Gris RF1 ») et un champ `#RRGGBB`. D'une couleur saisie, seule la clarté est gardée.
- « Teinter avec l'accent » garde ou retire la nuance de l'accent, sans effet sur le noir. « Revenir au fond d'origine » remet le fond par défaut.
- L'aperçu reste en haut pendant le réglage, sauf si la place manque.
- « AMOLED » s'appelle maintenant « Noir ». Vos couleurs ne changent pas tant que vous ne touchez pas au réglage.

Couleurs ([#1892](https://github.com/ForumHFR/redface2/issues/1892)) :
- Si l'enregistrement d'une couleur échoue, l'app revient à la dernière couleur enregistrée, même si vous avez quitté les réglages.
- Si la lecture des couleurs échoue au lancement, le changement suivant ne remplace plus vos couleurs par celles par défaut.

## `0.78.7` — `internal` (dev) — 2027-01-01

Messages :
- L'interligne est le même partout, avec ou sans smiley ([#1830](https://github.com/ForumHFR/redface2/issues/1830)). Un smiley ne resserre plus son paragraphe ; seule la ligne d'un grand smiley s'agrandit.
- En thème noir AMOLED, le fond de vos messages et celui des citations de vous se voient mieux ([#1878](https://github.com/ForumHFR/redface2/issues/1878)).

Forum ([#1877](https://github.com/ForumHFR/redface2/issues/1877)) :
- La liste des sujets suit les réglages des Drapeaux « Style du texte » et « Titres non lus ».
- Par défaut, les titres non lus ne sont plus en gras et les sujets lus sont estompés. Avec « Gras », la liste reste comme avant.

Limite connue :
- Un mot plus long que la ligne, collé à un grand smiley, peut encore agrandir les lignes suivantes.

## `0.78.6` — `internal` (dev) — 2027-01-01

Drapeaux, deux réglages à essayer ([#1885](https://github.com/ForumHFR/redface2/issues/1885)) :
- « Style du texte » : « Actuel », « Titres en avant » (titres plus grands, auteur et date atténués) ou « Comme Redface 1 » (titres plus grands, auteur et date plus grands et très fins).
- « Titres non lus » : « Normal », « Un peu plus gras » ou « Gras ». Il remplace « Non-lus en gras » ; si vous l'aviez activé, vous restez sur « Gras ».
- Un aperçu montre le résultat dans les réglages. Sans rien changer, la liste reste la même.

Limite connue :
- Sous Android 10 et 11, « Gras » peut avoir la même épaisseur que « Un peu plus gras ».

## `0.78.5` — `internal` (dev) — 2027-01-01

Taille des grandes images ([#1412](https://github.com/ForumHFR/redface2/issues/1412)) :
- En plein écran, une image très haute (capture de téléphone, par exemple) garde sa taille quand la barre Android se cache ou revient.
- Au retour de la visionneuse, elle ne rétrécit plus, plein écran ou non.

Limites connues :
- En plein écran, une telle image peut passer sous la barre Android pendant que celle-ci est affichée, surtout en paysage ou en écran partagé.
- En paysage avec trois boutons, la barre est sur le côté : une image large change encore de taille avec elle.
- Sous Android 10, l'image peut encore bouger un instant au retour de la visionneuse.

## `0.78.4` — `internal` (dev) — 2026-12-31

Lecture en plein écran ([#1412](https://github.com/ForumHFR/redface2/issues/1412), retour de Colonel MythO) :
- La fin d'une page ne saute plus quand la barre Android se cache ou revient (réapparition « En remontant » ou « En bas du sujet »).
- Un petit mouvement en fin de page ne fait plus disparaître la barre : il faut remonter de plus que sa hauteur.

Limite connue : une grande image change encore un peu de taille quand la barre va et vient.

## `0.78.3` — `internal` (dev), puis `open` (bêta) — 2026-12-31

Promue en bêta sans changement, après la bêta `0.78.0` : elle apporte aussi le contenu de `0.78.1` et `0.78.2`.

Limite connue : si HFR renvoie une page coupée juste après une synchronisation MPStorage (désactivée par défaut), la position d'une conversation peut revenir en arrière ([#1874](https://github.com/ForumHFR/redface2/issues/1874)).

Thème du Nouvel An, suite ([#1810](https://github.com/ForumHFR/redface2/issues/1810)) :
- La ville de la barre du haut s'anime dès le 31 décembre. Elle s'allume à chaque lancement, puis vit : des fenêtres s'éteignent, d'autres s'allument, et un feu d'artifice s'ouvre de temps en temps dans son ciel.
- Le reste de l'écran attend toujours minuit : douze coups si l'app est à l'écran, feu d'artifice le 1er janvier.

## `0.78.2` — `internal` (dev) — 2026-12-31

Thème du Nouvel An, les 31 décembre et 1er janvier ([#1810](https://github.com/ForumHFR/redface2/issues/1810)), choisi sur maquettes par XaTriX :
- La barre du haut montre une ville à minuit, en gros pixels d'un côté de l'horloge, en traits fins de l'autre. La Redface sort le chapeau et la langue de belle-mère.
- Le 31 décembre, rien ne bouge. À minuit, si l'app est à l'écran, l'horloge sonne douze coups et la ville s'allume quartier par quartier. Ensuite, tout le 1er janvier : la ville s'allume au premier lancement et un feu d'artifice accueille une fois chaque type de vue.
- Ni dans un éditeur, ni dans la visionneuse, ni quand Android coupe les animations.
- Réglages › Affichage › Couleurs : « Pull moche de Noël » devient « Thèmes des grandes occasions ». Un pull refusé le reste, Nouvel An compris.

## `0.78.1` — `internal` (dev) — 2026-12-30

Mise à jour des bibliothèques de l'app, dont Compose 1.13, material3 1.5.0 et navigation3 1.2.2 ([#1842](https://github.com/ForumHFR/redface2/issues/1842)). L'affichage ne doit pas changer.
- Menu du compte ou choix d'onglet des Drapeaux ouvert : le geste de retour ferme seulement le menu. Avant, il fermait souvent l'app aussi ([#1849](https://github.com/ForumHFR/redface2/issues/1849)).
- Répondre, modifier, citer : si HFR envoie un formulaire coupé, l'éditeur le refuse. Avant, un bout de code de la page pouvait se retrouver dans le message ([#1848](https://github.com/ForumHFR/redface2/issues/1848)).
- Navigation : des retours rapides à la suite glissent tous, au lieu de passer en fondu, et le geste de retour suit le doigt même pendant l'ouverture d'un écran.
- Limite connue : sous Android 14 ou plus, annuler ce geste pendant l'ouverture d'un écran peut faire réapparaître l'écran précédent une fraction de seconde.

## `0.78.0` — `open` (bêta) — 2026-12-27

Promotion bêta du lot développé en dev de `0.77.5` à `0.77.15`, depuis la précédente bêta `0.77.4`. Le détail par version dev figure dans les entrées ci-dessous ; en cas d'écart, cette entrée fait foi. Contenu :

- **Changer d'onglet** ([#1812](https://github.com/ForumHFR/redface2/pull/1812), [#1818](https://github.com/ForumHFR/redface2/pull/1818), [#1834](https://github.com/ForumHFR/redface2/pull/1834)) : la page et la position sont gardées dans un sujet ou un MP. Les listes de catégorie et la boîte MP se rafraîchissent au retour. Un sujet ou un MP ouvert garde son contenu : tirer pour voir les nouveaux messages. Après une connexion, Répondre apparaît aussi dans un sujet déjà ouvert. Les Drapeaux gardent le sous-onglet choisi (Lu, Favoris, DT…). Un changement de compte ferme les conversations privées et les éditeurs ouverts.
- **MP** ([#1818](https://github.com/ForumHFR/redface2/pull/1818), [#1834](https://github.com/ForumHFR/redface2/pull/1834)) : un message reçu pendant une absence n'est plus marqué lu à tort au retour sur la conversation. Un DT ouvert depuis les Drapeaux redevient non lu dans Messages quand une réponse arrive. Synchronisation MPStorage : deux conversations lues en même temps gardent chacune leur position.
- **Drapeaux, lus et non-lus** ([#1826](https://github.com/ForumHFR/redface2/pull/1826)) : les sujets lus s'estompent et les titres ne sont plus en gras. Pour retrouver le gras, activer « Non-lus en gras » dans l'affichage des drapeaux. TalkBack annonce si un sujet est lu ou non lu.
- **Drapeaux, mise en page** ([#1831](https://github.com/ForumHFR/redface2/pull/1831)) : moins de vide à gauche, barre du haut, catégories et sujets alignés, date toujours au bord droit. L'auteur et la date passent en graisse normale, sauf avec « Non-lus en gras ». La barre du haut et l'animation de tirage demandent moins de travail au téléphone ([#1825](https://github.com/ForumHFR/redface2/pull/1825)).
- **Réglages** ([#1822](https://github.com/ForumHFR/redface2/pull/1822), [#1828](https://github.com/ForumHFR/redface2/pull/1828), [#1829](https://github.com/ForumHFR/redface2/pull/1829)) : Réglages › Drapeaux › « Affichage des drapeaux » offre tous les réglages du menu des Drapeaux. La recherche trouve chaque réglage d'une sous-page par son nom. « Masquer les catégories sans non-lu » devient « Masquer les catégories vides ». « Utilisateurs masqués » passe dans « Sujet et lecture », et dix options « À venir » sont retirées.
- **Forum** ([#1813](https://github.com/ForumHFR/redface2/pull/1813)) : la liste d'une catégorie affiche le dernier posteur, à la place du créateur du sujet. La recherche dans la catégorie couvre toujours le titre, le créateur et le dernier posteur.
- **Sondages** ([#1823](https://github.com/ForumHFR/redface2/pull/1823)) : barres de résultat lisibles en clair comme en sombre, propositions longues en entier.
- **Accessibilité** ([#1817](https://github.com/ForumHFR/redface2/pull/1817)) : les avatars sont annoncés par TalkBack même pendant leur chargement, et la date reste lisible dans l'aperçu des réglages.
- **Retouches** ([#1814](https://github.com/ForumHFR/redface2/pull/1814), [#1819](https://github.com/ForumHFR/redface2/pull/1819), [#1831](https://github.com/ForumHFR/redface2/pull/1831)) : pseudo doré plus visible, en-tête du dernier message lu en vert avec le thème de Noël, lignes du menu du compte alignées.
- Limites connues :
  - La boîte MP donne l'heure à la minute : si deux réponses arrivent dans la même minute, un DT relu entre les deux peut rester lu.
  - Un sujet quitté pour un autre onglet juste après son ouverture peut finir de se charger et être marqué lu ([#1835](https://github.com/ForumHFR/redface2/issues/1835)).
  - Dans la recherche des réglages, le résultat ouvre la page du réglage, pas sa ligne ([#1827](https://github.com/ForumHFR/redface2/issues/1827)).

## `0.77.15` — `internal` (dev) — 2026-12-27

Corrections issues de la relecture de la prochaine bêta :
- Lien vers un message : si l'on change d'onglet pendant la recherche de la bonne page, le sujet se charge au retour, au lieu d'être marqué lu pendant cette recherche.
- MP : un DT gardé ouvert dans les Drapeaux peut redevenir non lu après une deuxième réponse, plus seulement après la première.
- Drapeaux : l'onglet DT se met de nouveau à jour quand on y revient, au plus toutes les deux minutes.
- Synchronisation MPStorage : deux conversations lues en même temps gardent chacune leur position.

## `0.77.14` — `internal` (dev) — 2026-12-27

- Drapeaux : moins de vide à gauche. La barre du haut, les catégories et les sujets s'alignent, et les titres gagnent en largeur. Les DT suivent.
- Drapeaux : la date reste au bord droit, même quand un sujet affiche ses pages à lire (« +N »).
- Drapeaux : l'auteur et la date ne sont plus en graisse moyenne, le titre ressort mieux. Avec « Non-lus en gras », rien ne change.
- Menu du compte : toutes les lignes partent de la même marge.

## `0.77.13` — `internal` (dev) — 2026-12-27

- Réglages › Drapeaux › « Affichage des drapeaux » : tous les réglages du menu des Drapeaux, regroupés par portée.
- La recherche des réglages trouve chaque réglage par son nom, dont le pull de Noël, le plein écran et l'en-tête des messages.
- Textes des réglages corrigés et simplifiés. « Masquer les catégories sans non-lu » devient « Masquer les catégories vides », ce que le réglage fait vraiment.

## `0.77.12` — `internal` (dev) — 2026-12-27

- Drapeaux : les titres ne sont plus en gras, et ce sont les sujets déjà lus qui s'estompent. Pour retrouver le gras, activer « Non-lus en gras » dans l'affichage des drapeaux.
- Accessibilité : TalkBack annonce si un sujet des Drapeaux est lu ou non lu.

## `0.77.11` — `internal` (dev) — 2026-12-27

- Sondages : les barres de résultat se voient enfin, en thème clair comme en sombre, et les propositions longues s'affichent en entier.
- Réglages : « Utilisateurs masqués » passe dans « Sujet et lecture ».
- Réglages : dix options marquées « À venir » mais déjà couvertes par l'application sont retirées.
- Drapeaux : la barre du haut et l'animation de tirage demandent moins de travail au téléphone.

## `0.77.10` — `internal` (dev) — 2026-12-27

- En thème clair, le pseudo doré est plus chaud et son reflet se voit.

## `0.77.9` — `internal` (dev) — 2026-12-27

- Revenir sur un onglet remet son contenu à jour : les listes du forum se rafraîchissent, et Répondre apparaît dans un sujet ouvert avant de se connecter.
- MP : un message reçu pendant une absence n'est plus marqué lu à tort au retour sur la conversation.
- Un DT ouvert depuis les Drapeaux redevient non lu quand une réponse arrive.
- Accessibilité : les avatars sont annoncés par TalkBack même pendant leur chargement, et la date reste lisible dans l'aperçu des réglages.

## `0.77.8` — `internal` (dev) — 2026-12-26

- Le pseudo doré reste visible quand l'en-tête des messages est sur « Vif ».
- Thème de Noël : l'en-tête du dernier message lu passe du gris au vert.

## `0.77.7` — `internal` (dev) — 2026-12-26

- Forum : la liste d'une catégorie affiche le dernier posteur, comme les drapeaux.

## `0.77.6` — `internal` (dev) — 2026-12-26

- Changer d'onglet ne fait plus perdre la page et la position dans un sujet ou un MP.

## `0.77.5` — `internal` (dev) — 2026-12-24

- Une petite surprise temporaire.

## `0.77.4` — `internal` (dev), puis `open` (bêta) — 2026-12-24

Candidate à la bêta suivante, après la bêta `0.77.0` : elle apporte aussi le contenu de `0.77.1` à `0.77.3`.

- Pull moche de Noël : les bandeaux de catégories des Drapeaux passent aussi en vert sapin (idée de XaTriX). Selon le style de bandeau choisi, c'est le fond, la pastille, le trait ou les icônes qui changent.

## `0.77.3` — `internal` (dev) — 2026-12-24

- Pull moche de Noël : l'en-tête des messages est vert sapin, dans les sujets et les MP, en thème clair et en thème sombre (idée de XaTriX). Le réglage de mise en valeur de l'en-tête (discret ou vif) reste respecté.

## `0.77.2` — `internal` (dev) — 2026-12-24

Pull moche de Noël retouché (retour de XaTriX) :
- Il s'active tout seul les 24, 25 et 26 décembre, et se coupe dans Réglages › Affichage › Couleurs. Un choix fait à la main est gardé. Le réglage est proposé du 21 décembre au 6 janvier inclus, et disparaît le reste de l'année.
- Des flocons tombent pendant 5 secondes à la première ouverture de chaque vue (Drapeaux, sujet, Forum…), une fois par lancement, et s'arrêtent si on revient sur une vue déjà vue. Ils laissent passer les appuis, et ne tombent ni sur les éditeurs, ni sur les images en plein écran, ni si les animations sont coupées dans Android.
- Les sapins et les flocons ont leur propre bande tricotée sous la barre : les boutons des Drapeaux ne les coupent plus. Même bande dans les sujets, les MP, les profils et les réglages.
- En thème sombre, les bandes de catégories, les en-têtes de message et l'onglet actif sont rouge foncé et non plus marron. Les boutons de page et de réponse ont le même rouge que la barre.
- « Dernier message lu » est lisible en thème sombre.

Réglages › Couleurs : un appui avant la lecture des réglages enregistrés ne peut plus remettre les couleurs par défaut (#1800).

## `0.77.1` — `internal` (dev) — 2026-12-24

Pull moche de Noël, désactivé par défaut (Réglages › Affichage › Couleurs, proposé du 1er décembre au 6 janvier inclus) :
- Barre d'état et barres du haut rouges, avec un motif tricoté dans l'onglet Drapeaux et un ourlet dans les sujets, les MP, les profils et les réglages. Forum, Recherche, la liste des MP et les éditeurs n'ont que la barre d'état rouge.
- Accent rouge et bonnet vert sur la Redface du tirer-pour-rafraîchir. Aucun décor n'est ajouté sur les messages, et aucune animation nouvelle.
- Il remplace votre accent et les couleurs du système sans les modifier : elles reviennent quand vous le désactivez, ou à la fin de la période.
- Limite connue : en thème clair, l'heure et les icônes de la barre d'état sont peu lisibles tant qu'une feuille est ouverte depuis le bas de l'écran.

## `0.77.0` — `open` (bêta) — 2026-12-24

Promotion bêta du lot développé en dev de `0.76.1` à `0.76.15`, depuis la précédente bêta `0.76.0`. Le détail par version dev figure dans les entrées ci-dessous ; en cas d'écart, cette entrée fait foi. Contenu :

- **Boutons des messages** ([#480](https://github.com/ForumHFR/redface2/issues/480), [#1753](https://github.com/ForumHFR/redface2/issues/1753)) : deux réglages dans Réglages › Affichage, pour les sujets et les MP. « Emplacement des boutons » : en bas (par défaut), en haut dans la bande du pseudo, ou les deux. « Style des boutons » : texte (par défaut) ou icônes. Ils concernent « Citer », « + Citer » et « Modifier ». En MP, « Modifier » devient un bouton et reste dans le menu « ⋯ ». En haut et en icônes, ils restent sur la ligne du pseudo, sauf si l'écran est trop étroit.
- **Citation multiple** ([#480](https://github.com/ForumHFR/redface2/issues/480)) : tant que des messages sont sélectionnés, « ❝N » prend la place du bouton pour répondre, dans les sujets et les MP. Un tap répond avec ces citations, un appui long vide la sélection. Le réglage « Répondre avec les citations » (Réglages › Affichage, activé par défaut) permet de garder les deux boutons. Sélectionner un message ne décale pas les boutons de page.
- **En-tête des messages** ([#480](https://github.com/ForumHFR/redface2/issues/480)) : date plus courte, `29/12 12:12:12` pour l'année en cours et `29/12/25 12:12` pour les autres. À côté des icônes, elle se réduit quand la place manque. La date complète est dans le menu « ⋯ ».
- **Citer une sélection** ([#381](https://github.com/ForumHFR/redface2/issues/381), [#1751](https://github.com/ForumHFR/redface2/issues/1751)) : la barre de sélection d'un message propose « Citer », en premier. Seule la portion sélectionnée est citée, sous l'en-tête de citation fourni par HFR, dans la réponse rapide ou l'éditeur selon le réglage (éditeur de réponse en MP).
  - Sujets : la mise en forme est gardée (gras, italique, couleurs, liens, smileys, images entièrement sélectionnées, `[fixed]`, `[code]`), grâce au BBCode source du message, lu sans utiliser votre compte. Si la source est indisponible, ne correspond pas à l'affichage, ou si l'extrait ne peut pas être repris fidèlement, la citation reprend le texte affiché.
  - MP : le texte affiché est cité, avec ses smileys, spoilers, citations imbriquées, `[fixed]` et code ; un lien n'est gardé que si tout son texte est sélectionné.
  - Une sélection que l'app sait ne pas pouvoir reprendre fidèlement (texte qui ressemble à une balise ou à un smiley) affiche un message.
- **MP, premier message des pages 2 et suivantes** ([#1110](https://github.com/ForumHFR/redface2/issues/1110)) : la « Reprise du message précédent » a maintenant « Citer », « + Citer » et « Citer » dans la barre de sélection, comme les autres messages.
- **Partager et rechercher une sélection** ([#929](https://github.com/ForumHFR/redface2/issues/929)) : « Partager » et « Recherche Web » s'ajoutent à « Copier ». Les libellés de mise en forme (« Citation de … », « (afficher) » des spoilers, « Déplier ») ne font plus partie de la sélection. Une sélection en cours disparaît à la rotation, à l'ouverture ou à la fermeture d'un spoiler ou d'une citation, ou quand le message change ; une longue citation repliée n'est sélectionnable qu'une fois dépliée.
- **Favori depuis la liste d'une catégorie** ([#297](https://github.com/ForumHFR/redface2/issues/297), [#1766](https://github.com/ForumHFR/redface2/issues/1766)) : connecté, un appui long sur un sujet propose « Favori sur le dernier message », sans ouvrir le sujet. Poser le favori marque le sujet comme lu jusqu'à ce message, et la feuille le dit.
  - Si l'état du suivi, relu juste avant la pose, montre des messages non lus, une confirmation le signale ; en cas de doute, l'app demande aussi, ou refuse la pose si le sujet a quitté la liste affichée. Un sujet dont la relecture prouve qu'il n'a jamais été suivi n'a pas de confirmation.
  - Un favori existant reconnu comme tel n'est déplacé qu'après « Déplacer le favori ? ». Une réponse d'HFR incomplète que l'app détecte, ou qui ne correspond pas à la catégorie, bloque la pose, et l'action est refusée après un changement de compte.
  - Ensuite, l'onglet Favoris se recharge au retour, et ouvrir le sujet depuis les Drapeaux reprend sur la page du nouveau favori. Dans deux cas rares, il faut tirer pour rafraîchir ([#1764](https://github.com/ForumHFR/redface2/issues/1764)).
  - Sur les pages qu'HFR sert avec des liens « citer-….htm », le menu « ⋯ » d'un message propose aussi le favori ; il en était absent.
- **Reprise de lecture depuis un drapeau** ([#394](https://github.com/ForumHFR/redface2/issues/394), [#477](https://github.com/ForumHFR/redface2/issues/477)) : une fois la page à jour chargée, si le dernier message lu a été supprimé, la page s'ouvre sur le message suivant, ou à défaut sur le dernier de la page, avec le séparateur « Reprise de lecture ». Quand le dernier message lu est connu, le haut de la page n'apparaît plus avant l'arrivée sur ce message ou sur son remplaçant. Quitter le sujet avant son premier affichage ne fait plus perdre la reprise.
- **Place des messages non lus** ([#1137](https://github.com/ForumHFR/redface2/issues/1137)) : à l'ouverture depuis un drapeau, les messages non lus commencent au plus bas au milieu de l'écran, sauf si la page se termine avant. Si la page en cache s'arrête au dernier message lu, la position est ajustée à l'arrivée des nouveaux messages, sauf si vous avez déjà fait défiler.
- **Smileys** ([#989](https://github.com/ForumHFR/redface2/issues/989)) : `:??:`, `:ange:`, `:bounce:`, `:hello:`, `:jap:`, `:non:` et `:sleep:` ne sont plus réduits.
- **Citer un message mal formé** ([#1751](https://github.com/ForumHFR/redface2/issues/1751)) : un message qui contient une balise `[quotemsg]` jamais refermée peut être cité ; l'app ajoute la fermeture manquante.
- **Utilisateurs masqués** ([#1760](https://github.com/ForumHFR/redface2/issues/1760)) : après « Afficher » sur un message d'un utilisateur masqué, les actions de citation sont proposées, dans les sujets comme en MP.
- **Recherche** ([#290](https://github.com/ForumHFR/redface2/issues/290)) : filtre Date (« Toutes dates », « À partir du… », « Le… », heure de Paris) ; le formulaire déplié défile avec les résultats.
- **Réglages** ([#554](https://github.com/ForumHFR/redface2/issues/554)) : au retour d'une rubrique, la liste reprend sa position.
- **Documentation** : six entrées du guide des limitations connues corrigées ([#1755](https://github.com/ForumHFR/redface2/pull/1755)).
- Limites connues :
  - Depuis un drapeau, si le dernier message lu ou un message placé plus haut dans la page a été supprimé depuis la dernière visite, les nouveaux messages peuvent rester en bas de l'écran.
  - Dans un sujet, un message ajouté à la citation multiple après un toucher sur « ❝N », pendant qu'une citation de sélection se prépare encore, n'est pas repris dans la réponse et sort de la citation multiple après l'envoi.
  - Citer un message qui montre, dans un bloc `[code]` ou `[fixed]`, une balise `[quotemsg=…]` ouvrante sans sa fermeture ajoute un `[/quotemsg]` en trop. Dans l'éditeur, il est visible et peut être supprimé ; avec les cartes de citation (réglage expérimental), il part avec le message.
  - Dans un sujet, « Citer » sur une sélection peut prendre quelques secondes avant que la citation apparaisse (2,4 à 3,5 s mesurées sur émulateur), sans indicateur au début.
  - Sujets, utilisateur masqué : un message affiché puis ajouté à la citation multiple en sort au passage à la page suivante, si cette page le reprend en tête (HFR répète le dernier message d'une page au début de la suivante).
  - Sujets : masquer un utilisateur (ou le démasquer puis le remasquer) ne retire pas de la citation multiple un de ses messages choisi sur une autre page que celle affichée ; il n'en sort qu'au retour sur sa page.
  - Si Android ferme l'app pendant l'ouverture d'un sujet depuis un drapeau, avant que la position soit enregistrée, la reprise peut se faire sur la copie en cache de la page, avant son actualisation.
  - Après « Favori sur le dernier message », si la position exacte du message n'a pas pu être relue, l'ouverture depuis les Drapeaux se fait en haut de la page du favori, et non sur le message.
  - Un sujet épinglé déjà en favori, s'il manque à la fois dans les favoris renvoyés par HFR et dans la première page de la liste de sa catégorie, est pris pour un sujet sans favori : son favori peut alors être déplacé sans « Déplacer le favori ? ». Ce cas n'a jamais été observé.
  - Dans un sujet, toucher Répondre pendant la préparation d'une citation de sélection, puis tourner l'écran avant qu'elle se termine : la réponse ne s'ouvre pas. La citation reste dans le brouillon, et un nouveau toucher sur Répondre l'ouvre.

## `0.76.15` — `internal` (dev) — 2026-12-23

Reprise depuis un drapeau ([#1137](https://github.com/ForumHFR/redface2/issues/1137)) :
- Quand tout avait été lu à la visite précédente, les nouveaux messages restaient en bas de l'écran : l'app se plaçait sur la page en cache, qui finissait au dernier message lu, et ne bougeait plus à leur arrivée. Elle termine maintenant le placement, sauf si vous avez déjà fait défiler.

## `0.76.14` — `internal` (dev) — 2026-12-23

Citations ([#480](https://github.com/ForumHFR/redface2/issues/480)) :
- Sélectionner un message ne décale plus les boutons de page en bas de l'écran, dans les sujets et les MP.
- Nouveau réglage « Répondre avec les citations » (Réglages › Affichage), activé par défaut. Désactivé, « ❝N » s'affiche à côté du bouton pour répondre au lieu de le remplacer.

En-tête des messages, sujets et MP :
- L'heure s'écrit avec des deux-points : `29/12 12:12:12` pour l'année en cours, `29/12/25 12:12` pour les autres.

## `0.76.13` — `internal` (dev) — 2026-12-23

Citations ([#480](https://github.com/ForumHFR/redface2/issues/480)), décidé après l'appel à avis du 22/12 sur le topic DEV :
- Tant que des messages sont sélectionnés, « ❝N » prend la place du bouton pour répondre, dans les sujets et les MP. Un tap répond avec ces citations ; un appui long vide la sélection. « Citer » et « + Citer » ne changent pas.

En-tête des messages, sujets et MP ([#480](https://github.com/ForumHFR/redface2/issues/480)) :
- Date plus courte : `29/12 12h12:12` pour l'année en cours, `29/12/25 12h12` pour les autres. La date complète reste dans le menu « ⋯ ».
- Boutons en haut et en icônes : ils restent sur la ligne du pseudo. Quand la place manque, c'est la date qui se réduit : « édité » devient un pictogramme, puis l'icône du message, les secondes, ce pictogramme et l'heure disparaissent. Sur un écran très étroit, les boutons passent encore sur leur propre ligne.
- Un message d'une ligne sans boutons en bas a une hauteur minimale.

Reprise depuis un drapeau ([#1137](https://github.com/ForumHFR/redface2/issues/1137)) :
- Les messages non lus commencent au plus bas au milieu de l'écran, sauf si la page se termine avant. Ils pouvaient commencer tout en bas quand le dernier message lu remplissait presque l'écran.

Smileys ([#989](https://github.com/ForumHFR/redface2/issues/989)) :
- `:??:` n'est plus réduit. Même correction pour `:ange:`, `:bounce:`, `:hello:`, `:jap:`, `:non:` et `:sleep:`.

## `0.76.12` — `internal` (dev) — 2026-12-22

La build dev précédente, `app-v425` du 21/12, portait par erreur le numéro `0.77.0`, réservé à la prochaine bêta. Les versions dev reprennent en `0.76.x`. Cette entrée couvre tout ce qui a changé depuis `0.76.11`.

MP ([#1110](https://github.com/ForumHFR/redface2/issues/1110)), déjà dans `app-v425` :
- Le premier message des pages 2 et suivantes (« Reprise du message précédent ») a maintenant « Citer », « + Citer » et « Citer » dans la barre de sélection, comme les autres messages.

Citer ([#1751](https://github.com/ForumHFR/redface2/issues/1751)) :
- Un message qui contient une balise `[quotemsg]` jamais refermée peut de nouveau être cité : l'app ajoute la fermeture manquante. La citation échouait à chaque essai, et bloquait toute la citation multiple. Si la balise est écrite dans un bloc `[code]` ou `[fixed]`, une fermeture en trop peut apparaître dans l'éditeur ; elle s'efface à la main.
- Dans un sujet, toucher Répondre pendant la préparation d'une citation de sélection ouvre la réponse une fois la citation prête (déjà dans `app-v425`).

Favori depuis la liste d'une catégorie ([#297](https://github.com/ForumHFR/redface2/issues/297)) :
- Au retour sur l'onglet Favoris après avoir posé un favori, la liste se recharge. Elle pouvait rester vide jusqu'à deux minutes. Deux cas rares restent, où il faut tirer pour rafraîchir ([#1764](https://github.com/ForumHFR/redface2/issues/1764)).
- La pose est refusée si HFR ne renvoie pas l'état de suivi du sujet, sauf s'il est certain que le sujet n'a jamais été suivi (déjà dans `app-v425`).

## `0.76.11` — `internal` (dev) — 2026-12-21

Boutons des messages ([#480](https://github.com/ForumHFR/redface2/issues/480), [#1753](https://github.com/ForumHFR/redface2/issues/1753)) :
- Deux réglages dans Réglages › Affichage. « Emplacement des boutons » : en haut, dans la bande du pseudo ; en bas ; ou les deux. « Style des boutons » : texte ou icônes. Ils concernent « Citer », « + Citer » et « Modifier », dans les sujets et les MP.
- Ils remplacent « Citer depuis l'en-tête du message », qui était dans Couleurs. Ceux qui l'avaient activé passent en haut, en icônes ; les autres gardent les boutons en bas, en texte.
- Nouvelles icônes : une bulle pour « Citer », une bulle avec « + » pour « + Citer », une bulle cochée quand le message est dans la citation multiple, et une bulle avec un crayon pour « Modifier ».
- MP : « Modifier » devient un bouton, comme dans les sujets, et reste aussi dans le menu « ⋯ ».

Citer une sélection ([#1751](https://github.com/ForumHFR/redface2/issues/1751)) :
- Dans les sujets, « Citer » sur une sélection de texte garde la mise en forme du message : gras, italique, couleurs, liens titrés entiers, smileys, images entièrement sélectionnées, blocs `[fixed]` et `[code]`. L'app lit pour cela le BBCode source du message, sans utiliser votre compte.
- Si la source est indisponible, ne correspond pas à l'affichage, ou si l'extrait ne peut pas être repris fidèlement, la citation reprend le texte affiché, comme avant. Les MP ne changent pas.

Citer ([#381](https://github.com/ForumHFR/redface2/issues/381)) :
- « Citer » sur une sélection fonctionne aussi dans un message qui cite un autre message au milieu de son texte. HFR renvoie alors sa citation en plusieurs blocs, que l'app refusait : l'éditeur s'ouvrait vide avec « Échec citation ».
- Sur ces mêmes messages, « Citer le début » raccourcit bien la citation ; il l'insérait en entier.

Favori depuis la liste d'une catégorie ([#297](https://github.com/ForumHFR/redface2/issues/297)) :
- Un favori existant n'est plus déplacé sans confirmation : la vérification faite juste avant la pose reconnaît le favori d'un sujet non épinglé, et refuse la pose si la réponse d'HFR est incomplète ou ne correspond pas à la catégorie.
- La confirmation des messages non lus s'appuie sur l'état du suivi relu au moment de la pose, et non sur la ligne de la liste, qui peut être ancienne. En cas de doute, l'app demande.
- « Dernière page » recharge de nouveau la page. Après un favori posé sur un message, ouvrir le sujet depuis les Drapeaux reprend sur la page de ce message, même si sa position exacte n'a pas pu être relue ; la reprise repartait de la page 1.

## `0.76.10` — `internal` (dev) — 2026-12-20

Citer la sélection ([#381](https://github.com/ForumHFR/redface2/issues/381)) :
- « Citer » passe avant « Copier » et « Tout sélectionner » dans la barre de sélection de texte, pour rester au premier niveau. Il passait dans le menu ⋮ dès qu'Android ajoutait une entrée comme « Traduire ».

## `0.76.9` — `internal` (dev) — 2026-12-20

Favori depuis la liste d'une catégorie ([#297](https://github.com/ForumHFR/redface2/issues/297)) :
- « Favori sur le dernier message » fonctionne sur les sujets où HFR sert le lien « Citer » sous sa forme `citer-….htm` ; il répondait « Impossible de trouver le dernier message sans ouvrir le sujet. » (signalé sur un sujet de la catégorie Apple).
- Quand une page est servie avec cette forme de lien, « Mettre un favori HFR ici » apparaît aussi dans le menu « ⋯ » d'un message, connecté.

## `0.76.8` — `internal` (dev) — 2026-12-20

Utilisateurs masqués ([#1760](https://github.com/ForumHFR/redface2/issues/1760)) :
- Sujets : après « Afficher » sur le message d'un utilisateur masqué, « Citer », « Ajouter à la citation multiple », « Citer le début » et « Citer » de la sélection reviennent. Ils avaient disparu en 0.76.5.
- MP : « Citer », « Ajouter à la citation multiple » et « Citer » de la sélection sont désormais proposés aussi sur un message affiché ; ils en étaient absents jusqu'ici.
- Un message affiché et ajouté à la citation multiple y reste ; dans les sujets, il en était retiré aussitôt, avant même la 0.76.5. Il en sort au retour sur sa page, où il est de nouveau replié, ou si l'utilisateur est démasqué puis remasqué.
- MP : masquer un utilisateur, y compris depuis les Réglages, retire ses messages de la citation multiple sur toutes les pages, et « Citer N » ne transmet jamais un message replié.

## `0.76.7` — `internal` (dev) — 2026-12-20

Favori depuis la liste d'une catégorie ([#1766](https://github.com/ForumHFR/redface2/issues/1766), suite de [#297](https://github.com/ForumHFR/redface2/issues/297)) :
- La feuille d'actions dit désormais que poser le favori marque le sujet comme lu jusqu'à ce message.
- Pour un sujet déjà suivi (drapeau, ou position de lecture connue) qui a des messages non lus, une confirmation « Poser le favori ? » prévient qu'ils seront marqués lus. Si un favori existe déjà, la même boîte pose aussi la question du déplacement. Un sujet jamais ouvert n'a pas de confirmation.
- Pour un sujet suivi, juste avant l'écriture, l'app redemande si des non-lus sont apparus entre-temps (nouveau message, liste actualisée, changement de filtre). Si le sujet a quitté la liste affichée alors qu'une vérification ou une confirmation était en cours, le favori n'est pas posé et « Impossible de poser le favori. » s'affiche.

## `0.76.6` — `internal` (dev) — 2026-12-20

Corrections à la suite de la revue de promotion bêta.

Sélection de texte ([#929](https://github.com/ForumHFR/redface2/issues/929)) :
- « Partager » et « Recherche Web » : si l'ouverture de l'application est refusée (aucune application, refus du système, sélection trop longue), la sélection reste en place pour pouvoir la raccourcir. Un refus du système ne fait plus planter l'app : il affiche le même message que l'absence d'application.

Citer la sélection ([#381](https://github.com/ForumHFR/redface2/issues/381)) :
- Un brouillon qui contient deux fois la même citation est restauré entier ; la seconde copie disparaissait. La réponse rapide, l'éditeur et la réponse en MP restaurent de la même façon, sans doubler une citation déjà insérée.
- Un extrait demandé pendant qu'une citation du brouillon est encore ouverte n'est plus perdu si l'app est fermée avant l'enregistrement automatique.
- En MP, « Citer » depuis la sélection puis depuis l'en-tête n'ouvre plus deux fois la réponse.
- Un smiley court laissé en texte dans le message (`:D` affiché tel quel) est refusé avec le message des sélections impossibles à reprendre fidèlement ; `;)` dans une adresse et `for(;;)` restent cités.
- Une citation HFR dont la balise d'ouverture contient un retour à la ligne propose « Réessayer ».

Reprise de lecture depuis un drapeau ([#394](https://github.com/ForumHFR/redface2/issues/394), [#477](https://github.com/ForumHFR/redface2/issues/477)) :
- Quitter le sujet avant son premier affichage ne fait plus perdre la reprise.
- Si Android ferme l'app pendant l'ouverture, la reprise attend la page définitive. Si le message a été supprimé, elle va au message suivant, ou à défaut au dernier message de la page. Si HFR corrige la page demandée, la reprise ne retombe plus en haut de page.

Favori depuis un listing ou un message ([#297](https://github.com/ForumHFR/redface2/issues/297)) :
- Juste avant de poser le favori, l'app relit l'état du sujet : si un favori est apparu entre-temps, elle demande « Déplacer le favori ? » au lieu de l'écraser. Une réponse vide ou mal formée de HFR bloque l'écriture.
- Poser ou retirer un favori n'aboutit que sous le compte qui a fait le geste ; après un changement de compte, l'action est refusée.
- Dans les Drapeaux, les lignes cyan et rouges du sujet sont mises à jour. Si la nouvelle position n'est pas connue, la ligne reste affichée sans marqueur de non-lu, et l'ouvrir mène au message du nouveau favori.
- L'entrée de la 0.76.2 est corrigée : poser le favori marque le sujet comme lu jusqu'à ce message.

Documentation : six entrées du guide des limitations connues sont corrigées ([#1755](https://github.com/ForumHFR/redface2/pull/1755)).

## `0.76.5` — `internal` (dev) — 2026-12-19

Sujets et MP ([#381](https://github.com/ForumHFR/redface2/issues/381)) :
- La barre de sélection d'un message propose « Citer », avant « Partager » et « Recherche Web ». Seule la portion sélectionnée est citée, sous l'en-tête de citation fourni par HFR, en BBCode modifiable : dans la réponse rapide ou l'éditeur selon le réglage, dans l'éditeur de réponse en MP. Cela marche aussi avec l'option des cartes de citation, sans passer par le panier « Citer N », qui reste intact.
- L'extrait garde le texte, les smileys, les spoilers, les citations imbriquées (sans le nom de l'auteur cité), le texte à chasse fixe et le code. Un lien n'est gardé que si tout son texte est sélectionné ; sinon, son texte est cité sans le lien. La mise en forme et les images ne sont pas encore reprises.
- Une sélection vide, trop longue ou impossible à reprendre fidèlement (texte ressemblant à une balise ou à un smiley) affiche un message. Si HFR renvoie une citation inutilisable, la préparation échoue et propose « Réessayer ».
- « Partager » et « Recherche Web » ne coupent plus un smiley en bord de sélection.

## `0.76.4` — `internal` (dev) — 2026-12-19

Sujets et MP ([#929](https://github.com/ForumHFR/redface2/issues/929)) :
- Quand du texte est sélectionné dans un message, la barre de sélection propose « Partager » et « Recherche Web », en plus de « Copier ». Le texte envoyé garde les codes des smileys et le texte des liens, sans les images. « Recherche Web » ouvre l'application de recherche du téléphone ; un message s'affiche si aucune ne répond, ou si la sélection dépasse la limite (65 536 caractères pour le partage, 512 pour la recherche).
- Les libellés de mise en forme ne font plus partie de la sélection : « Citation de … », « (afficher) » / « (masquer) » des spoilers, « Déplier » / « Replier », « Afficher » / « Masquer » des citations imbriquées ou masquées, langue d'un bloc de code, erreur d'image. Une longue citation repliée n'est sélectionnable qu'une fois dépliée.
- Un double-tap sur un en-tête de citation, un spoiler ou une citation repliée ne sélectionne plus un mot du libellé ; l'action reste déclenchée une seule fois.
- Une sélection en cours disparaît à la rotation de l'écran, à l'ouverture ou à la fermeture d'un spoiler ou d'une citation, ou quand le message change (actualisation, liste noire).

## `0.76.3` — `internal` (dev) — 2026-12-19

Sujets ([#477](https://github.com/ForumHFR/redface2/issues/477)) :
- À l'ouverture d'un sujet depuis un drapeau, le haut de la page n'apparaît plus avant l'arrivée sur le dernier message lu. Si la page est en cache et contient ce message, le sujet s'ouvre directement dessus, comme avant la 0.76.2, puis la page est rafraîchie. Sinon, le squelette de chargement reste affiché jusqu'à l'arrivée au bon endroit. Si le rafraîchissement montre que le message a été supprimé entre-temps, le repère passe sur le message suivant ou, à défaut, sur le dernier de la page, sous la forme du séparateur « Reprise de lecture » ; la vue le suit tant que le lecteur n'a pas défilé ailleurs.

## `0.76.2` — `internal` (dev) — 2026-12-18

Forum ([#297](https://github.com/ForumHFR/redface2/issues/297)) :
- Connecté, un appui long sur un sujet dans la liste d'une catégorie ouvre une feuille d'actions avec « Favori sur le dernier message ». Le favori est posé sur le dernier message sans ouvrir le sujet, ce qui marque le sujet comme lu jusqu'à ce message. Le dernier message est trouvé sans session ; un favori existant est vérifié juste avant et déplacé seulement après « Déplacer le favori ? ».

Sujets ([#394](https://github.com/ForumHFR/redface2/issues/394)) :
- En ouvrant un sujet depuis un drapeau sur la page du dernier message lu, si ce message a été supprimé, la page s'ouvre sur le message suivant, ou à défaut sur le dernier message de la page, avec un séparateur « Reprise de lecture », au lieu du haut de page sans repère.

Réglages ([#554](https://github.com/ForumHFR/redface2/issues/554)) :
- Au retour d'une rubrique, la liste des Réglages reprend sa position, y compris en fin de liste.

Technique ([#625](https://github.com/ForumHFR/redface2/issues/625), [#1104](https://github.com/ForumHFR/redface2/issues/1104)) :
- Composable `ScrollToTopOnPageChange` sans appelant supprimé ; `hiltViewModel` importé depuis son nouveau paquet ; dernier draft de conception CD retiré du dépôt (il reste dans l'historique git).

## `0.76.1` — `internal` (dev) — 2026-12-18

Recherche ([#290](https://github.com/ForumHFR/redface2/issues/290)) :
- Nouveau filtre Date dans le formulaire : « Toutes dates » (par défaut), « À partir du… » ou « Le… », avec un calendrier qui n'offre pas de date future (heure de Paris). Les catégories proposées après une recherche suivent les critères en cours, date comprise. Changer la date ou la portée après une recherche la relance dans la catégorie choisie, qui reste sélectionnée ; cette recherche aboutit même si l'actualisation de la liste des catégories échoue.
- Le formulaire déplié défile avec les résultats : ses champs restent atteignables en paysage et au-dessus du clavier.

Sujets et MP ([#480](https://github.com/ForumHFR/redface2/issues/480)) :
- Nouveau réglage « Citer depuis l'en-tête du message », dans Réglages › Affichage › Couleurs, désactivé par défaut. Activé, « Citer » et « + Citer » (citation multiple) quittent le pied du message et deviennent deux icônes dans l'en-tête, à droite, avant le menu ⋯, avec les mêmes conditions d'affichage ; dans les sujets, « Modifier » reste au pied. Désactivé, rien ne change.

## `0.76.0` — `open` (bêta) — 2026-12-17

Promotion bêta du lot développé en dev de `0.75.0` à `0.75.6`, depuis la précédente bêta `0.74.0`. Le détail par version dev figure dans les entrées ci-dessous. Contenu :

- **Swipe à volets jointifs : onglets des Drapeaux, pages d'un sujet et pages d'une conversation MP** ([#1400](https://github.com/ForumHFR/redface2/issues/1400), [#1712](https://github.com/ForumHFR/redface2/issues/1712)) :
  - La page voisine glisse collée à la page courante et suit le doigt. La page change au lever du doigt, au-delà de 20 % de la largeur (72 dp au moins) ou sur un lancer dès 400 dp/s et 24 dp ; sinon les deux volets reviennent en place. Une diagonale est acceptée jusqu'à 51° environ ; un geste parti en diagonale qui devient vertical rend la main à la liste sans changer de page, et un bloc large défilable garde son défilement horizontal. À la première ou à la dernière page d'un sujet ou d'une conversation, la page résiste et ne se décale que de 16 dp au plus. Retour haptique de confirmation au changement, si le système l'autorise ; sans animations (réglage système), une indication fixe remplace le glissement.
  - Le volet entrant montre la vraie page, rendue comme la page lue (cartes, citations, smileys, avatars), inerte pendant le geste. Sans page en mémoire ni en cache, un squelette s'affiche jusqu'au premier contenu reçu. En MP, l'aperçu d'une page est retiré dès qu'une revalidation montre un message supprimé ou modifié, au changement de compte et à la déconnexion.
  - Swipes enchaînés : un swipe s'attrape à tout moment, y compris pendant le glissement ou le chargement de la page précédente. Le volet repart de sa position sous le doigt ; dans le même sens on avance encore d'une page, en sens inverse on revient. Dans les Drapeaux, rattraper un swipe pour revenir sur l'onglet de départ garde sa position de lecture ; un vrai changement d'onglet ramène toujours en haut.
  - Arrivée : une page déjà vue reprend sa position mémorisée. Dans un sujet, la page précédente jamais vue s'ouvre sur son dernier message ; en MP, elle s'ouvre en haut. Les autres pages s'ouvrent en haut. Les spoilers et citations dépliés le restent au retour sur une page.
  - Un défilement vertical commencé pendant la transition s'applique à la page d'arrivée sans saut et garde son élan au lâcher ; un élan lâché plus de 300 ms avant l'arrivée de la page est abandonné.
  - Pincement pour zoomer : il démarre même si le premier doigt a un peu glissé de côté, et un second doigt posé pendant un swipe annule le swipe et lance le zoom. Le zoom n'est possible que sur une page affichée ; il garde un seul état par sujet ou fil MP, revient à 100 % au changement de page et se conserve quand on rafraîchit la même page.
- **Pages voisines préchargées** ([#1400](https://github.com/ForumHFR/redface2/issues/1400), [#1712](https://github.com/ForumHFR/redface2/issues/1712)) :
  - Sujet : les pages précédente et suivante sont préchargées sans session, ce qui ne marque pas le drapeau comme lu ; une page du cache local sert aussi d'aperçu. Une page préchargée garde la présentation de la session (Répondre, Citer, crayon), mais ses commandes d'écriture restent inactives jusqu'à son rechargement avec la session. Une page déjà lue avec la session garde ses commandes actives pendant sa revalidation. Les avatars des auteurs déjà vus dans le sujet (200 au plus) sont repris sur les pages préchargées.
  - Les smileys et avatars des pages voisines, en sujet comme en MP, sont préchargés (16 adresses par page, 3 téléchargements à la fois).
  - Nouveau réglage Réglages › Affichage › « Précharger les images des pages voisines » : Jamais, Wi-Fi seulement (par défaut, réseau non limité) ou Toujours. Deux images par page voisine, à partir de l'endroit où la page s'ouvre, une fois la page posée. Dans les sujets, les images animées des pages voisines (GIF, WebP, HEIF, smileys perso animés) ne sont pas décodées à l'avance.
  - En MP, smileys, avatars et images préchargés restent en mémoire : rien n'est écrit sur disque.
- **Cache des pages de sujet** ([#1723](https://github.com/ForumHFR/redface2/issues/1723)) :
  - Chaque page garde sa propre copie du message que HFR reprend en tête de la page suivante : le rappel « Reprise du message précédent » des pages 2 et suivantes garde son en-tête, et le dernier message de la page précédente ne le prend pas.
  - Base locale en version 24 : à la mise à jour, le cache des pages de sujet est vidé une fois ; drapeaux, brouillons et MP sont conservés.
- **Drapeaux : revenir en haut au retour d'un sujet** ([#1418](https://github.com/ForumHFR/redface2/issues/1418)) : nouveau réglage « Revenir en haut au retour d'un sujet », dans Réglages › Drapeaux, désactivé par défaut. Désactivé, la liste garde sa position au retour d'un sujet, comme avant. Activé, l'onglet d'où le sujet ou le fil DT a été ouvert repart en haut à chaque retour, avec ou sans actualisation ; une actualisation qui finit après coup ne fait pas sauter une liste déjà défilée.
- **MP : en-têtes de période** ([#793](https://github.com/ForumHFR/redface2/issues/793)) : la liste des conversations est découpée par des en-têtes, un par mois pour l'année en cours, un par année avant (heure de Paris). Les en-têtes suivent la pagination de HFR : une page peut recommencer par le mois de la précédente.
- **Éditeur** ([#1628](https://github.com/ForumHFR/redface2/issues/1628)) : E-mail quitte la rangée des formats ; il reste dans l'onglet Formats de la feuille Options et parmi les raccourcis.
- **Sujets** ([#1070](https://github.com/ForumHFR/redface2/issues/1070)) : en densité Compact, le bandeau d'identité d'un message est aligné sur le reste de la carte et sur les MP (10 dp au lieu de 12).
- **Technique** : le moteur du geste (volets, ressorts, vitesse de lâcher) est commun aux trois écrans, Drapeaux, sujet et MP ([#1400](https://github.com/ForumHFR/redface2/issues/1400), [#1712](https://github.com/ForumHFR/redface2/issues/1712)).
- Limites connues :
  - Réglage « Revenir en haut au retour d'un sujet » activé : la liste remonte au début de l'animation de retour ; pendant le geste de retour prédictif, l'ancienne position reste visible.
  - Après l'édition du dernier message d'une page, le rappel « Reprise du message précédent » de la page suivante peut garder l'ancien texte jusqu'à une minute.
  - En swipes enchaînés rapides, les images de la page suivante ne se préchargent qu'une fois la page posée.
  - Un défilement commencé pendant la transition ne déclenche pas le tirer-pour-rafraîchir.
  - Supprimer un message pendant un zoom ramène le zoom à 100 %.
  - Le premier swipe sur une page lourde peut marquer un à-coup.
  - Sujet : si HFR corrige la page demandée après l'affichage du cache, la correction s'affiche sans glissement.
  - Après un changement de compte, une page de sujet en cache, pages voisines comprises, garde les droits de l'ancien compte jusqu'à son rechargement ([#1716](https://github.com/ForumHFR/redface2/issues/1716)).
  - Après un long glissement horizontal qui tourne à la verticale, la liste peut faire un bond en reprenant le défilement.
  - Drapeaux : le rappel des sujets réapparus (« +lus ») peut se perdre s'il tombe pendant le retour d'un swipe annulé, tant qu'aucun changement d'onglet n'a eu lieu depuis l'ouverture de l'écran.
  - MP : après trois sauts rapides par des liens cités, revenir plus tard sur la page intermédiaire peut la rouvrir ailleurs qu'en haut.

---

## `0.75.6` — `internal` (dev) — 2026-12-17

Drapeaux ([#1418](https://github.com/ForumHFR/redface2/issues/1418)) :
- Nouveau réglage « Revenir en haut au retour d'un sujet », dans Réglages > Drapeaux, désactivé par défaut. Désactivé, la liste garde sa position au retour d'un sujet, comme avant. Activé, l'onglet d'où le sujet ou le fil DT a été ouvert repart en haut à chaque retour, avec ou sans actualisation ; une actualisation qui finit après coup ne fait plus sauter une liste déjà défilée.

MP ([#793](https://github.com/ForumHFR/redface2/issues/793)) :
- La liste des conversations est découpée par des en-têtes : un par mois pour l'année en cours, un par année avant (heure de Paris). Les en-têtes suivent la pagination de HFR : une page peut recommencer par le mois de la précédente.

Éditeur ([#1628](https://github.com/ForumHFR/redface2/issues/1628)) :
- E-mail quitte la rangée des formats ; il reste dans l'onglet Formats de la feuille Options et parmi les raccourcis.

Sujets ([#1070](https://github.com/ForumHFR/redface2/issues/1070)) :
- En densité Compact, le bandeau d'identité d'un message est aligné sur le reste de la carte et sur les MP (10 dp au lieu de 12).

Défauts connus :
- Réglage activé, la liste remonte au début de l'animation de retour : pendant le geste de retour prédictif, l'ancienne position reste visible.
- Après l'édition du dernier message d'une page, le rappel de la page suivante peut garder l'ancien texte jusqu'à une minute.
- En swipes enchaînés rapides, les images de la page suivante ne se préchargent qu'une fois la page posée.
- Un défilement commencé pendant la transition ne déclenche pas le tirer-pour-rafraîchir.
- Supprimer un message pendant un zoom ramène le zoom à 100 %.

## `0.75.5` — `internal` (dev) — 2026-12-15

Sujets, cache des pages ([#1723](https://github.com/ForumHFR/redface2/issues/1723)) :
- Le rappel « Reprise du message précédent » en tête des pages 2 et suivantes garde son en-tête après un passage par la page précédente : il clignotait puis disparaissait en swipant. Le dernier message de la page précédente ne prend plus cet en-tête ni la position de citation du rappel (`ref=0`). Chaque page garde sa propre copie de ce message en cache.
- Base locale en version 24 : le cache des pages de sujet est vidé une fois à la mise à jour ; drapeaux, brouillons et MP sont conservés.

Défauts connus :
- Après l'édition du dernier message d'une page, le rappel de la page suivante peut garder l'ancien texte jusqu'à une minute.
- En swipes enchaînés rapides, les images de la page suivante ne se préchargent qu'une fois la page posée.
- Un défilement commencé pendant la transition ne déclenche pas le tirer-pour-rafraîchir.
- Supprimer un message pendant un zoom ramène le zoom à 100 %.

## `0.75.4` — `internal` (dev) — 2026-12-14

Swipe à volets jointifs, défauts connus de 0.75.3 ([#1400](https://github.com/ForumHFR/redface2/issues/1400), [#1712](https://github.com/ForumHFR/redface2/issues/1712)) :
- Sujet et MP : changer de page par le bouton ou le sélecteur pendant qu'un swipe revient, puis rattraper le geste, montre la page choisie sous le doigt et non plus l'ancienne.
- Rattraper un swipe revenu sur la page de départ, juste avant qu'elle soit réaffichée, ne compose plus d'aperçu par-dessus cette page restée montée (sujet, MP, Drapeaux).
- Drapeaux : rattraper un swipe pour revenir sur l'onglet de départ garde sa position de lecture ; un vrai changement d'onglet ramène toujours en haut.

Défauts connus :
- En swipes enchaînés rapides, les images de la page suivante ne se préchargent qu'une fois la page posée.
- Un défilement commencé pendant la transition ne déclenche pas le tirer-pour-rafraîchir.
- Supprimer un message pendant un zoom ramène le zoom à 100 %.

## `0.75.3` — `internal` (dev) — 2026-12-13

Swipe à volets jointifs, performances ([#1400](https://github.com/ForumHFR/redface2/issues/1400), [#1712](https://github.com/ForumHFR/redface2/issues/1712)), après la mesure de 0.75.2 :
- Attraper un swipe encore en vol ne reconstruit plus de page : la page entrante passe du bord au centre telle quelle, la page sortante reste affichée tant que le doigt est posé et sert directement de page d'arrivée si l'on revient en arrière, et la vraie liste de la destination n'est construite qu'à l'arrivée. Sur émulateur, en swipes enchaînés (mesuré sur les commits intermédiaires de cette passe), les images bloquées une seconde ou plus disparaissent (9 → 0 sur la même série) et la pire image à la reprise passe de 0,8-1,2 s à 0,3 s ; des images de 0,5 à 0,9 s restent au premier swipe d'une page lourde, comme en 0.75.2.
- Le zoom garde un seul état par sujet ou fil MP ; il revient à 100 % au changement de page et se conserve quand on rafraîchit la même page.
- Le préchargement des images des pages voisines attend que la page soit posée ; dans les sujets, les images animées (WebP, HEIF, smileys perso animés) des pages voisines ne sont plus décodées à l'avance, comme déjà les GIF ; les images fixes reconnues le restent.
- Un défilement vertical commencé pendant la transition ne laisse plus la barre du haut à moitié repliée ; un élan lâché plus de 300 ms avant l'arrivée de la page est abandonné.

Défauts connus :
- En swipes enchaînés rapides, les images de la page suivante ne se préchargent qu'une fois la page posée.
- Un défilement commencé pendant la transition ne déclenche pas le tirer-pour-rafraîchir.
- Supprimer un message pendant un zoom ramène le zoom à 100 %.
- Drapeaux : rattraper un swipe pour revenir sur l'onglet de départ le ramène en haut à l'arrivée.
- Sujet et MP : rattraper un retour en arrière après avoir changé de page par le bouton ou le sélecteur pendant ce retour peut montrer brièvement l'ancienne page sous le doigt (rien n'est sélectionné à tort).

## `0.75.2` — `internal` (dev) — 2026-12-13

Swipe à volets jointifs, troisième lot ([#1400](https://github.com/ForumHFR/redface2/issues/1400), [#1712](https://github.com/ForumHFR/redface2/issues/1712)), après les retours sur 0.75.1 :
- Swipes enchaînés : un swipe s'attrape à tout moment, y compris pendant le glissement ou le chargement de la page précédente (sujet, MP, onglets des Drapeaux). Le volet repart de sa position sous le doigt ; dans le même sens on avance encore d'une page, en sens inverse on revient.
- Un défilement vertical commencé pendant la transition s'applique à la page d'arrivée sans saut et garde son élan au lâcher.
- Pincement pour zoomer : il démarre du premier coup, même si le premier doigt a un peu glissé de côté ; un second doigt posé pendant un swipe annule le swipe et lance le zoom. Le zoom n'est possible que sur une page affichée.
- MP : revenir aussitôt sur une page pendant que la suivante charge relance son rechargement.
- Smileys des pages voisines : ils ne s'affichent plus agrandis et flous après un swipe.
- Nouveau réglage : Réglages → Affichage → « Précharger les images des pages voisines » : Jamais, Wi-Fi seulement (par défaut, réseau non limité) ou Toujours. Deux images par page voisine, à partir de l'endroit où la page s'ouvre ; en MP, en mémoire seulement.

Défauts connus :
- Attraper un swipe encore en vol peut provoquer un bref à-coup : la reprise reconstruit plusieurs pages d'un coup (correction prévue).
- Après un défilement lent commencé pendant la transition et lâché à l'arrêt, la barre du haut peut rester à moitié repliée ; ce défilement ne déclenche pas le tirer-pour-rafraîchir.
- Supprimer un message pendant un zoom ramène le zoom à 100 %.

## `0.75.1` — `internal` (dev) — 2026-12-12

Swipe à volets jointifs, deuxième lot ([#1400](https://github.com/ForumHFR/redface2/issues/1400), [#1712](https://github.com/ForumHFR/redface2/issues/1712)), après les retours des testeurs sur 0.75.0 :
- Le volet entrant montre la vraie page, rendue comme la page lue (cartes, citations, smileys, avatars), au lieu d'un aperçu simplifié. Il reste inerte pendant le geste.
- Sujet : les pages voisines (précédente et suivante) sont préchargées sans session, ce qui ne marque pas le drapeau comme lu ; une page du cache Room sert aussi d'aperçu. Une page préchargée garde la présentation de la session (Répondre, Citer, crayon) ; ses commandes d'écriture restent inactives jusqu'à son rechargement avec la session. Une page déjà lue avec la session garde ses commandes actives pendant sa revalidation.
- Les avatars des auteurs déjà vus dans le sujet (200 au plus) sont repris sur les pages préchargées. Les smileys et avatars des pages voisines sont préchargés (16 adresses par page, 3 téléchargements à la fois) ; les images des messages ne le sont pas. En MP, rien n'est écrit sur disque.
- Les spoilers et citations dépliés le restent au retour sur une page.
- Le crayon ne disparaît plus pendant le swipe.
- Geste plus facile à accrocher, sur les trois écrans : un lancer change de page dès 400 dp/s et 24 dp (contre 900 dp/s), une diagonale est acceptée jusqu'à 51° environ, et un bloc large défilable garde son défilement horizontal. Un geste parti en diagonale qui devient vertical rend la main à la liste, sans changer de page.

Défauts connus :
- Après un long glissement horizontal qui tourne à la verticale, la liste peut faire un bond en reprenant le défilement.
- Deux swipes très rapprochés n'avancent que d'une page.
- Après un changement de compte, une page de sujet en cache garde les droits de l'ancien compte jusqu'à son rechargement ([#1716](https://github.com/ForumHFR/redface2/issues/1716)) ; ce lot étend le cas aux pages voisines.
- Les défauts connus de 0.75.0 n'ont pas été repris par ce lot.

## `0.75.0` — `internal` (dev) — 2026-12-12

Swipe « Astra C/D » à volets jointifs, premier lot du chantier ([#1400](https://github.com/ForumHFR/redface2/issues/1400), [#1712](https://github.com/ForumHFR/redface2/issues/1712)), à essayer avant d'arbitrer avec la variante « Fable B » :
- Onglets des Drapeaux, pages d'un sujet et pages d'une conversation MP : la page voisine glisse collée à la page courante et suit le doigt. La page change au lever du doigt, au-delà de 20 % de la largeur (72 dp au moins) ou sur un geste rapide ; sinon les deux volets reviennent en place. En butée (premier ou dernier onglet, première ou dernière page), la page résiste et ne se décale que de 16 dp au plus. Retour haptique de confirmation au changement, si le système l'autorise.
- Pendant le geste, le volet entrant montre un aperçu inerte de la page déjà en mémoire : liste en cache de l'onglet, page de sujet ou de MP déjà vue pendant la lecture (sans média distant ni action). Sinon, un squelette s'affiche jusqu'au premier contenu reçu, cache compris.
- Arrivée : une page déjà vue reprend sa position mémorisée. Dans un sujet, la page précédente jamais vue s'ouvre sur son dernier message ; en MP, elle s'ouvre en haut. Les autres pages s'ouvrent en haut.
- Sans animations (réglage système), une indication fixe accompagne le geste à la place du glissement.
- MP : l'aperçu d'une page est retiré dès qu'une revalidation montre un message supprimé ou modifié, au changement de compte et à la déconnexion.
- Le moteur du geste (volets, ressorts, vitesse de lâcher) est partagé par les trois écrans dans `:core:ui`.

Défauts connus :
- Drapeaux : le rappel des sujets réapparus (« +lus ») peut se perdre s'il tombe pendant le retour d'un swipe annulé, tant qu'aucun changement d'onglet n'a eu lieu depuis l'ouverture de l'écran.
- Sujet ouvert depuis une occurrence de recherche : choisir la page normale fait glisser un volet « Page N », puis les résultats réapparaissent (comportement proche de 0.74.0).
- Sujet : si HFR corrige la page demandée après l'affichage du cache, la correction s'affiche sans glissement.
- MP : après trois sauts rapides par des liens cités, revenir plus tard sur la page intermédiaire peut la rouvrir ailleurs qu'en haut.

## `0.74.0` — `open` (bêta) — 2026-12-08

Promotion bêta du lot développé en dev de `0.71.0` à `0.73.5`, depuis la précédente bêta `0.70.0`. Le détail par version dev figure dans les entrées ci-dessous. Contenu :

- **Drapeaux : moins de charge sur HFR** ([#984](https://github.com/ForumHFR/redface2/issues/984), [#1684](https://github.com/ForumHFR/redface2/issues/1684)) :
  - Une actualisation ne tombe plus en erreur entière quand une partie des catégories échoue : les drapeaux en cache de ces catégories restent affichés et un bandeau signale l'actualisation partielle.
  - 5 lectures en parallèle par défaut, 10 au maximum. Tirer pour actualiser sur Super partage le balayage des épinglés entre ses trois types, et chaque page de ce balayage ne demande qu'un sujet ordinaire en plus des épinglés. Les sous-catégories sont lues 2 à la fois au plus pour toute l'app, Forum compris ; seules celles absentes du cache sont relues, et la série s'arrête au premier refus de HFR.
  - Actualisation automatique au plus toutes les 2 minutes par onglet, au lieu de 15 secondes. Après la lecture d'une page de sujet, quel que soit le chemin (ligne de drapeau, Forum, recherche, lien), l'arrivée suivante sur Drapeaux actualise l'onglet affiché sans attendre, une fois par type de drapeau. La liste en cache s'affiche tout de suite, reste affichée pendant l'actualisation et garde sa position.
  - Tirer pour actualiser et « Réessayer » ne sont jamais refusés, sauf pendant une pause demandée par HFR. Un geste pendant une actualisation en cours la rejoint.
  - Au premier refus de HFR (HTTP 429, ou page 403 du serveur), les actualisations de drapeaux et le test de connexion de Diagnostics attendent 30 s, ou la durée demandée par HFR jusqu'à 5 min. Le reste de l'app continue de lire HFR. Pendant cette pause, le geste d'actualisation reste sans effet et le bandeau l'indique, avec un compte à rebours après un 429.
  - Chaque bandeau d'état tient sur une ligne, sous la liste : message court à gauche (« HFR limite les requêtes · 42 s », « Session HFR expirée », « 3 catégories non actualisées »…), action à droite (« Réessayer », « Se connecter »). Un appui sur le message ouvre le détail : texte complet, date de la liste, catégories dont les épinglés manquent. En très grande police, l'action devient une icône. Sans aucune liste (premier chargement hors ligne, session expirée), l'écran d'erreur plein écran reste en place.
  - Actualisation automatique désactivée (Réglages › Drapeaux) : le menu des onglets de drapeaux indique « Actualisation manuelle · dernière à 19:30 », l'heure de la dernière actualisation réussie.
- **Diagnostics** ([#984](https://github.com/ForumHFR/redface2/issues/984), [#1673](https://github.com/ForumHFR/redface2/issues/1673)) :
  - « Tester la connexion » envoie 16 requêtes anonymes au forum, par vagues de 1, 5 et 10, et signale une vague perturbée par une autre activité HFR, un passage en arrière-plan ou un changement de réseau.
  - « Actualisation expérimentale des drapeaux » propose trois stratégies : « Socle » (par défaut), « Requête unique d'abord, puis catégories » et « Requête unique seule ». Elle règle le nombre de lectures simultanées, de 1 à 10, et coupe ou non la reprise. En « Requête unique seule », un drapeau cyan ou rouge non lu que la requête ne renvoie plus passe en lu et reste dans la liste, et les épinglés gardent leur état précédent. L'entrée « Limites de la requête unique » du menu de l'onglet explique ce qui n'est pas actualisé.
  - L'export indique le premier plan, le type de réseau et les classes d'erreur de connexion. Il contient aussi la pile du dernier plantage, réduite aux classes et méthodes de paquets connus, sans message d'erreur ; « Vider » l'efface de l'appareil.
- **Statistiques réseau** ([#1685](https://github.com/ForumHFR/redface2/issues/1685)) : un nouvel écran, Réglages › Maintenance › Statistiques réseau, compte sur l'appareil chaque requête envoyée par l'app (API REST et pages du forum, images, hébergeurs tiers, sonde de Diagnostics), ainsi que les pages et listes affichées, les actualisations et les écritures.
  - Il affiche les totaux sur 24 h, 7 jours et 30 jours, les erreurs, les pics, les requêtes par page lue et les 30 derniers jours. « Copier le résumé » montre un aperçu avant la copie ; la remise à zéro efface tout.
  - Les données restent sur l'appareil, dans une base séparée, 90 jours, hors sauvegardes : ni URL, ni sujet, ni catégorie, ni pseudo.
- **Profils** ([#1689](https://github.com/ForumHFR/redface2/issues/1689)) : HFR refuse depuis fin novembre la page profil sans session. L'app la lit désormais avec la session : l'avatar du compte se charge de nouveau et la fiche d'un membre s'ouvre. Déconnecté, la fiche affiche « Connecte-toi à HFR pour voir les profils. » sans envoyer de requête. L'avatar du compte est gardé 24 h ; après un échec, pas de nouvel essai avant 1 h, sauf relance de l'app ou changement de session.
- **Éditeur** ([#1674](https://github.com/ForumHFR/redface2/issues/1674)) : il ne plante plus à l'ouverture sur certaines densités d'écran (471 ou 544 dpi, par exemple).
- **Technique** :
  - Messages d'erreur du serveur HFR mieux lus ([#1696](https://github.com/ForumHFR/redface2/issues/1696)).
  - Le User-Agent indique la version et la variante de l'app ([#1683](https://github.com/ForumHFR/redface2/issues/1683)).
  - La CI met en cache et précharge les bibliothèques Robolectric, dont le téléchargement échouait par intermittence ([#1681](https://github.com/ForumHFR/redface2/issues/1681)).
- Limites connues :
  - En « Requête unique seule » (réglage expérimental) : si HFR refuse une session pourtant envoyée et répond par une liste vide, les drapeaux cyan et rouges non lus passent en lu jusqu'à la prochaine actualisation avec une session valide ; un sujet épinglé après sa mise en cache peut passer en lu à tort ; une actualisation réussie qui ne change rien à la liste ne fait pas avancer l'heure affichée dans le menu.
  - Si HFR limite les requêtes après l'actualisation d'une seule catégorie, retirer le drapeau d'un sujet épinglé peut demander une seconde lecture de cette catégorie, et échouer si HFR la refuse.
  - Un changement de compte au moment où part une actualisation lancée sans attendre les 2 minutes peut lui faire utiliser la session du nouveau compte : une actualisation de plus pour celui-ci, sans qu'aucune donnée d'un compte n'apparaisse sous l'autre.

---

## `0.73.5` — `internal` (dev) — 2026-12-05

Drapeaux, bandeaux et actualisation manuelle, à la demande de XaTriX :
- Tirer pour actualiser et « Réessayer » ne sont plus refusés après une actualisation (5 secondes en 0.73.3 et 0.73.4). Les messages éphémères « Actualisé il y a N s » et « Nouvel essai possible à … » disparaissent ; le second affichait, après un échec, l'heure courante à la minute près. Pendant une pause demandée par HFR (refus 429 ou 403), le geste reste sans effet, sans message : le bandeau indique la pause, avec un compte à rebours après un 429. Un geste pendant une actualisation en cours la rejoint, comme avant.
- Chaque bandeau d'état tient sur une ligne, sous la liste : message court à gauche (« HFR limite les requêtes · 42 s », « Session HFR expirée », « 3 catégories non actualisées », « Échec · liste du 05/12 19:30 »…) et action à droite (« Réessayer », « Se connecter »). Un appui sur le message ouvre le détail : texte complet, date de la liste, catégories dont les épinglés manquent, passage par le proxy utilisateur s'il est activé. En très grande police, l'action devient une icône.
- Stratégie expérimentale « Requête unique seule » : le bandeau permanent « Couverture limitée » disparaît. Une entrée « Limites de la requête unique » du menu de l'onglet ouvre une notice (épinglés non actualisés, drapeau retiré ailleurs encore affiché, chemin pour revenir au « Socle »). Les textes d'aide des stratégies sont corrigés. En « Requête unique d'abord, puis catégories », des catégories non relues à temps restent signalées par le bandeau.
- Actualisation automatique désactivée (Réglages › Drapeaux) : le menu des onglets de drapeaux (pas DT) indique « Actualisation manuelle · dernière à 19:30 », l'heure de la dernière actualisation réussie (avec la date si ce n'est pas aujourd'hui).
- Sans aucune liste (premier chargement hors ligne, session expirée), l'écran d'erreur plein écran reste inchangé.

Défaut connu :
- En « Requête unique seule », une actualisation réussie qui ne renvoie aucun sujet et ne change rien à la liste ne fait pas avancer l'heure affichée dans le menu.

## `0.73.4` — `internal` (dev) — 2026-12-05

Drapeaux, stratégie expérimentale « Requête unique seule » (Diagnostics › Actualisation expérimentale des drapeaux) :
- Un sujet lu passe maintenant en lu. Depuis l'arrivée de cette stratégie en 0.71.0, l'actualisation partait mais un sujet lu restait affiché non lu, à son ancienne position : pour les drapeaux cyan et rouges, la requête unique ne renvoie que les sujets non lus, et l'app ne tenait jamais compte de leur disparition.
- Un drapeau cyan ou rouge non lu que la requête unique ne renvoie plus passe en lu et reste dans la liste (« Non-lus uniquement » le masque) ; il s'ouvre à sa dernière page connue. Un sujet encore renvoyé reprend l'état de HFR : lu ou non, favori, position de lecture.
- Ces deux mises à jour n'ont lieu que si la requête est partie avec la session du compte affiché : une requête partie sans cookie (session expirée sur l'appareil), à laquelle HFR répond par une liste vide, ne modifie aucun drapeau.
- Les épinglés, absents de cette requête, et les favoris qu'elle ne renvoie plus gardent leur état précédent. Les stratégies « Socle » (par défaut) et « Requête unique d'abord, puis catégories » sont inchangées.

Défauts connus :
- Si HFR refuse une session pourtant envoyée et répond par une liste vide, les drapeaux cyan et rouges non lus passent en lu jusqu'à la prochaine actualisation avec une session valide.
- Un sujet épinglé après sa mise en cache, qui n'apparaît plus dans la requête unique, peut passer en lu à tort.

## `0.73.3` — `internal` (dev) — 2026-12-05

Drapeaux, actualisation assouplie après usage de la 0.73.x :
- Tirer pour actualiser et « Réessayer » sont refusés pendant 5 secondes après la fin d'une actualisation, automatique comprise, au lieu de 30 secondes (0.73.0 à 0.73.2). Ils restent refusés pendant une pause après un refus de HFR (HTTP 429 ou 403), jusqu'à son échéance, et sans effet pendant une actualisation en cours.
- Après la lecture d'une page de sujet, quel que soit le chemin (ligne de drapeau, Forum, recherche, lien), l'arrivée suivante sur Drapeaux (retour, onglet du bas, retour dans l'app) actualise l'onglet affiché sans attendre la fin des 2 minutes, en gardant la position dans la liste. Une lecture donne au plus une actualisation par type de drapeau. Avant, seul le retour d'un sujet ouvert depuis une ligne de drapeau avait cet effet.
- Sans lecture de sujet, changer d'onglet ou revenir dans l'app reste limité à une actualisation automatique toutes les 2 minutes par onglet.
- Pendant une pause après un refus de HFR, aucune actualisation ne part : elle attend l'arrivée suivante sur Drapeaux après la pause.

Défaut connu :
- Si l'on change de compte juste au moment où part une actualisation lancée sans attendre la fin des 2 minutes, elle peut partir avec les cookies du nouveau compte : une actualisation de plus pour celui-ci, sans qu'aucune donnée d'un compte n'apparaisse sous l'autre.

## `0.73.2` — `internal` (dev) — 2026-12-05

Drapeaux :
- Le bandeau d'état (pause après un refus de HFR ; mise à jour partielle ou échouée, avec Réessayer ou Se connecter à HFR) s'affiche maintenant sous la liste, au-dessus de la barre de navigation de l'app. Avant, il apparaissait en haut et décalait toute la liste quand il apparaissait ou disparaissait. Contenu, textes et boutons inchangés.

Défaut connu :
- Une snackbar (par exemple un geste d'actualisation refusé pendant une pause) s'affiche au même endroit que le bandeau et le masque jusqu'à sa disparition.

## `0.73.1` — `internal` (dev) — 2026-12-05

Drapeaux, suite du lot 1 de [#1684](https://github.com/ForumHFR/redface2/issues/1684) (défauts trouvés sur appareil et en relecture) :
- Revenir sur l'onglet Drapeaux par la barre du bas ne relance plus à chaque fois une actualisation complète : la liste en cache s'affiche tout de suite, et l'attente de 2 minutes comme le délai de 30 secondes du geste d'actualisation sont conservés, par compte et par type. En 0.73.0, chaque retour recréait l'écran, vidait le cache des drapeaux et remettait ces deux délais à zéro.
- Sous-catégories : 2 lectures simultanées au plus pour toute l'app, Forum compris (jusqu'à 15 au démarrage avant). La série s'arrête au premier refus de HFR (HTTP 429 ou 403), et seules les catégories absentes du cache sont relues.
- Pendant une pause après un refus de HFR, seule la recherche du drapeau à retirer (appui long sur un titre de sujet) passe encore ; les actualisations restent en pause.
- La pause après un refus, l'attente de 2 minutes et le délai de 30 secondes s'écoulent aussi pendant la veille profonde (l'horloge utilisée s'arrêtait en veille).
- Ouvrir un sujet depuis l'onglet Super ne déclenche plus une actualisation superflue par la suite.
- Si le compte change pendant la confirmation du retrait d'un drapeau, aucun retrait n'est envoyé. En 0.73.0, il pouvait partir avec la session du nouveau compte.
- API REST : une réponse d'erreur dont le champ `resource` est un tableau est de nouveau classée comme erreur.

Défauts connus (relecture statique) :
- Si un lien ouvre un sujet dans une seconde fenêtre de Redface, revenir d'un sujet dans la première peut laisser les drapeaux en cache sans actualisation jusqu'à la fin de l'attente de 2 minutes.
- Si HFR limite les requêtes après une actualisation d'une seule catégorie, retirer le drapeau d'un sujet épinglé peut demander une seconde lecture de cette catégorie, et échouer si HFR la refuse.

## `0.73.0` — `internal` (dev) — 2026-12-03

Drapeaux, moins de charge sur HFR ([#1684](https://github.com/ForumHFR/redface2/issues/1684), lot 1) :
- 5 requêtes en parallèle par défaut, 10 au maximum (15 et 20 avant). Le pull sur Super partage le balayage des épinglés entre ses trois types, et chaque page de ce balayage ne demande qu'un sujet ordinaire en plus des épinglés.
- Actualisation automatique au plus toutes les 2 minutes par onglet (15 s avant), sauf au retour d'un sujet ouvert depuis une ligne de drapeau, y compris après un lien vers un autre sujet. La liste en cache reste affichée pendant l'actualisation et garde son défilement.
- Le geste d'actualisation et « Réessayer » attendent 30 secondes après la dernière tentative et indiquent quand réessayer après un échec.
- Au premier refus de l'API REST (HTTP 429, ou page 403 du serveur), les actualisations de drapeaux et le test de connexion attendent 30 s, ou la durée `Retry-After` de HFR jusqu'à 5 min. Le reste de l'app continue de lire HFR. Un bandeau l'indique.
- En stratégie `global-only`, une actualisation réussie efface les anciennes erreurs de catégorie (la bannière « Réponse HFR non reconnue » ne reste plus affichée).

Aussi : le test de connexion Diagnostics passe à 16 requêtes (36 avant) et la stratégie « Ancien » disparaît de Diagnostics (un réglage enregistré dessus retombe sur le socle) ; les statistiques réseau comptent la fermeture d'un sondage et l'ajout ou le retrait d'un drapeau parmi les écritures ([#1685](https://github.com/ForumHFR/redface2/issues/1685)) ; le User-Agent indique la version et la variante de l'app ([#1683](https://github.com/ForumHFR/redface2/issues/1683)).

## `0.72.2` — `internal` (dev) — 2026-12-03

API REST de HFR ([#1696](https://github.com/ForumHFR/redface2/issues/1696)) : une plateforme HFR en test signale ses erreurs dans le corps JSON d'une réponse HTTP 200. L'app les reconnaît désormais. Une erreur serveur sur une catégorie de drapeaux marque seulement cette catégorie comme non actualisée, au lieu d'une « réponse non reconnue ». Un refus des drapeaux faute de session signale une session expirée. Les réponses de la plateforme actuelle sont lues comme avant, sauf une catégorie inconnue, qui donne une erreur HFR au lieu d'une erreur de format. Diagnostics : chaque appel indique quelle plateforme a répondu.

## `0.72.1` — `internal` (dev) — 2026-12-03

Profils ([#1689](https://github.com/ForumHFR/redface2/issues/1689)) : HFR refuse depuis fin novembre la page profil sans session (403 puis 404). L'app la lit désormais avec la session : l'avatar du compte se charge de nouveau et la fiche d'un membre s'ouvre. Déconnecté, la fiche affiche « Connecte-toi à HFR pour voir les profils. » sans envoyer de requête. Avant l'envoi, l'app vérifie que les cookies appartiennent bien au compte connecté. L'avatar du compte est gardé 24 h après un succès ; après un échec, pas de nouvel essai avant 1 h, sauf relance de l'app ou changement de session (PR [#1694](https://github.com/ForumHFR/redface2/pull/1694)).

## `0.72.0` — `internal` (dev) — 2026-11-27

Statistiques réseau ([#1685](https://github.com/ForumHFR/redface2/issues/1685), lot A) : l'app compte, sur l'appareil, chaque requête qu'elle envoie (API REST et pages de forum.hardware.fr, images, hébergeurs tiers, sonde de Diagnostics), redirections et rejeux compris, avec la classe de statut, le type de réseau, le premier plan ou le fond, le déclencheur de l'actualisation des drapeaux et les pics par seconde, par minute et en vol. Elle compte aussi les pages et listes affichées, les actualisations admises ou ignorées, les écritures et le temps au premier plan. Les données restent sur l'appareil, dans une base séparée et jetable, 90 jours, exclue des sauvegardes ; ni URL, ni sujet, ni catégorie, ni pseudo. Écran Réglages › Maintenance › Statistiques réseau : totaux 24 h / 7 j / 30 j, erreurs, appels sans requête, pics, requêtes par page lue, 30 derniers jours ; « Copier le résumé » (totaux par jour, aperçu avant copie) et remise à zéro (PR [#1686](https://github.com/ForumHFR/redface2/pull/1686)). Aucun changement des requêtes envoyées : cette version mesure l'« avant » de la réduction de charge ([#1684](https://github.com/ForumHFR/redface2/issues/1684)).

## `0.71.1` — `internal` (dev) — 2026-11-24

Éditeur ([#1674](https://github.com/ForumHFR/redface2/issues/1674)) : il ne plante plus à l'ouverture sur certaines densités d'écran (471 ou 544 dpi, par exemple), où un arrondi faisait échouer le calcul de largeur de la barre d'action et de l'aperçu (PR [#1675](https://github.com/ForumHFR/redface2/pull/1675)). Drapeaux ([#984](https://github.com/ForumHFR/redface2/issues/984)) : les lectures sont bornées à 15 en parallèle au lieu de 5 ; un N déjà enregistré dans « Actualisation expérimentale des drapeaux » en 0.71.0 est gardé, y compris 5, et se règle dans ce même dialogue (PR [#1676](https://github.com/ForumHFR/redface2/pull/1676)). Diagnostics : « Tester la connexion » signale les vagues perturbées par le trafic HFR, un passage en arrière-plan ou un changement de réseau (PR [#1677](https://github.com/ForumHFR/redface2/pull/1677)) ; l'export contient la pile du dernier plantage, réduite aux classes et méthodes de paquets connus, sans message d'erreur, et « Vider » l'efface de l'appareil ([#1673](https://github.com/ForumHFR/redface2/issues/1673), PR [#1678](https://github.com/ForumHFR/redface2/pull/1678)).

## `0.71.0` — `internal` (dev) — 2026-11-16

Drapeaux en données mobiles ([#984](https://github.com/ForumHFR/redface2/issues/984)) : un rafraîchissement ne tombe plus en erreur entière quand une partie des catégories échoue ; les drapeaux en cache de ces catégories restent affichés et un bandeau signale le rafraîchissement partiel (PR [#1667](https://github.com/ForumHFR/redface2/pull/1667)). Les lectures sont bornées à 5 en parallèle, avec une connexion de 5 s, une reprise et une échéance globale de 12 s. Diagnostics : l'export indique le premier plan, le type de réseau et les classes d'erreur de connexion (PR [#1668](https://github.com/ForumHFR/redface2/pull/1668)) ; « Tester la connexion » mesure la connexion par vagues anonymes de 1, 5, 10 et 20 requêtes (PR [#1669](https://github.com/ForumHFR/redface2/pull/1669)) ; « Actualisation expérimentale des drapeaux » compare quatre stratégies, règle N de 1 à 20 et coupe ou non la reprise (PR [#1670](https://github.com/ForumHFR/redface2/pull/1670)).

## `0.70.0` — `open` (bêta) — 2026-11-14

Promotion bêta du lot développé en dev de `0.69.0` à `0.69.24`, depuis la précédente bêta `0.68.0`. Le détail par version dev figure dans les entrées ci-dessous. Contenu :

- **Éditeur refait** ([#1417](https://github.com/ForumHFR/redface2/issues/1417)) : la réponse et la modification d'un post, la création et la modification d'un sujet, la réponse MP et le nouveau MP passent par un même éditeur.
  - En haut : une app bar (« Répondre », « Modifier », catégorie du sujet, « Nouveau message ») et un panneau d'en-tête. Il porte le titre et la sous-catégorie d'un sujet ; pour un MP, les destinataires en puces et le sujet limité à 70 caractères.
  - En bas : une barre d'action avec les rangées Format, Couleur et Image, et un bouton d'envoi en avion en papier. Un raccourci configurable s'y ajoute (réglage « Édition et publication », « Aucun » par défaut).
  - Les citations en cartes passent dans un panneau (❝ N). L'aperçu s'ouvre à côté du texte et se masque pendant la frappe.
  - Une feuille Options à deux onglets, Options et Formats, propose douze formats, dont Puce et E-mail, nouveaux. Le ton du message est refait et les icônes sont plus fines.
  - Après une rotation ou un arrêt de l'app par le système, l'éditeur reprend le texte, la sélection, le défilement et l'en-tête. Le texte d'un MP ne passe jamais par l'état sauvegardé du système.
- **Brouillons et citations** ([#1450](https://github.com/ForumHFR/redface2/issues/1450), [#1553](https://github.com/ForumHFR/redface2/issues/1553), [#1616](https://github.com/ForumHFR/redface2/issues/1616)) :
  - « Citer » insère la citation tout de suite, même quand un brouillon non envoyé existe. Ce brouillon attend sous ↺ et n'est jamais restauré d'office. La feuille ↺ liste les brouillons avec leur date et un extrait. « Restaurer » les remet ; « Ignorer » en retire un et laisse la feuille ouverte s'il en reste.
  - Une demande de citation survit à l'arrêt de l'app.
  - Le panier multi-citation se vide dès que les citations sont enregistrées dans le brouillon, à condition qu'elles soient encore dans le champ.
  - Si le brouillon ne peut pas être enregistré à la fermeture d'un éditeur plein écran ou de la réponse rapide, l'app demande « Rester » ou « Quitter sans enregistrer » au lieu de perdre la saisie.
- **Modifier un message** : le texte est verrouillé tant que le message d'origine n'est pas chargé. Un message ne peut plus être écrasé par un texte tapé trop tôt.
- **Envoi** ([#1456](https://github.com/ForumHFR/redface2/issues/1456), [#1437](https://github.com/ForumHFR/redface2/issues/1437)) :
  - Une coupure prouvée avant le départ du message affiche une erreur réseau, et le message peut être renvoyé. Après un départ possible, l'envoi reste « incertain » : il faut vérifier avant de renvoyer.
  - Les textes d'erreur sont réécrits et communs aux cinq éditeurs.
  - L'offre « Dernière page » apparaît aussi quand le rechargement après envoi est lent.
- **MP : modifier ses propres messages** ([#1625](https://github.com/ForumHFR/redface2/issues/1625)) : « Modifier » apparaît dans le menu « … » de ses messages, en 1:1 comme à plusieurs, y compris quand HFR ne fournit pas le lien d'édition. Au retour, la page est rafraîchie et « Message modifié » s'affiche.
- **Feuilles** ([#1630](https://github.com/ForumHFR/redface2/pull/1630)) : plus aucune feuille ne s'arrête à mi-hauteur. Les feuilles ouvertes clavier visible prennent leur taille d'après la position finale du clavier.
- **Visionneuse** ([#1411](https://github.com/ForumHFR/redface2/issues/1411), [#1309](https://github.com/ForumHFR/redface2/issues/1309)) :
  - Un seul GIF animé est décodé à la fois, ce qui supprime les gels et les ANR sur les appareils à faible mémoire.
  - Un balayage vertical sur une image zoomée ne fait plus réapparaître la barre d'actions.
- **Lecture et aperçu** ([#1447](https://github.com/ForumHFR/redface2/issues/1447), [#1452](https://github.com/ForumHFR/redface2/issues/1452)) :
  - Depuis « cité N fois », un seul Back ramène au post de départ.
  - Une image placée dans un lien ou un style s'affiche dans l'aperçu comme dans le sujet.
- **Corrections de la revue de promotion** ([#1651](https://github.com/ForumHFR/redface2/pull/1651)) :
  - Un brouillon dont l'envoi est resté incertain n'est plus effacé au bout de 30 jours ; il reste jusqu'à ce qu'on le traite. Le défaut existait depuis la 0.68.0 ([#1652](https://github.com/ForumHFR/redface2/pull/1652)).
  - La modification d'un MP n'écrit plus les images de son aperçu dans le cache disque ([#1652](https://github.com/ForumHFR/redface2/pull/1652)).
  - Si les brouillons ↺ ne peuvent pas être lus à l'ouverture d'un éditeur, un envoi incertain s'affiche avec son texte au lieu d'être écrasé par la frappe ([#1653](https://github.com/ForumHFR/redface2/pull/1653)).
- **Technique** :
  - Material 3 passe en `1.5.0-beta02`, sur la BOM Compose stable. Conséquence visible : après un arrêt du doigt, il faut tirer une feuille au-delà de la moitié pour la fermer. Porte Gm : en dev depuis le 6/11 sans retour bloquant.
  - KSP est épinglé en 2.3.12, et la CD refuse un build auquel manquent des modules Hilt ([#1581](https://github.com/ForumHFR/redface2/issues/1581)).
  - Les captures Roborazzi sont comparées à des références versionnées.
  - La CI est plus rapide ([#1619](https://github.com/ForumHFR/redface2/issues/1619)).
- Limites connues :
  - Après le retrait ou le déplacement d'une carte de citation, le focus TalkBack n'est pas encore replacé.
  - Sur émulateur, un saut reste visible quand le clavier se ferme sous une feuille ouverte.

---

## `0.69.24` — `internal` (dev) — 2026-11-14

Smileys ([#1417](https://github.com/ForumHFR/redface2/issues/1417)) : à la demande de XaTriX, la feuille des smileys reprend la hauteur de chaque onglet, comme avant la 0.69.19 ; la hauteur commune aux trois onglets (PR [#1630](https://github.com/ForumHFR/redface2/pull/1630)) est retirée. Les autres feuilles gardent leur cran unique. Édition MP ([#1625](https://github.com/ForumHFR/redface2/issues/1625), PR [#1647](https://github.com/ForumHFR/redface2/pull/1647)) : quand HFR ne fournit pas le lien d'édition d'un de ses propres messages, le menu « … » propose quand même « Modifier » dans une conversation où l'on peut répondre, sauf sur le message de la page précédente repris en tête de page ; le menu relit le message affiché après un rafraîchissement, et une lecture MPStorage en échec est retentée au rafraîchissement.

## `0.69.23` — `internal` (dev) — 2026-11-14

Brouillons proposés sous ↺ ([#1417](https://github.com/ForumHFR/redface2/issues/1417), PR [#1645](https://github.com/ForumHFR/redface2/pull/1645)) : quand il y en a plusieurs, « Ignorer » en retire un et laisse la feuille ouverte, dans l'éditeur de post, le formulaire de sujet et les deux éditeurs MP. La feuille se ferme quand il n'en reste plus ; « Restaurer » la ferme toujours. Pendant l'enregistrement d'un choix, les boutons sont désactivés un instant. Citations (PR [#1644](https://github.com/ForumHFR/redface2/pull/1644)) : à la fermeture et au « Recharger » de l'éditeur de post, et dans l'éditeur de réponse MP (fermeture, « Ignorer », « Recharger »), une livraison de citations ne vide le panier que si toutes les citations sont encore dans le champ ; sinon le panier reste entier et le texte saisi est enregistré.

## `0.69.22` — `internal` (dev) — 2026-11-14

« Ignorer » une citation ([#1417](https://github.com/ForumHFR/redface2/issues/1417), PR [#1642](https://github.com/ForumHFR/redface2/pull/1642)) : si la citation insérée a été effacée du champ, « Ignorer » ne vide plus le panier, dans la réponse rapide comme dans l'éditeur de post ; le texte saisi est alors enregistré dans le brouillon.

## `0.69.21` — `internal` (dev) — 2026-11-14

Décisions de XaTriX sur l'éditeur ([#1417](https://github.com/ForumHFR/redface2/issues/1417), PR [#1640](https://github.com/ForumHFR/redface2/pull/1640)). Réponse rapide : « Ignorer » sur une citation déjà insérée dans le champ la garde dans le texte et vide le panier, comme dans l'éditeur de post. Sans citation insérée, ou si l'enregistrement échoue, le panier reste armé. Édition du premier post d'un sujet : « Restaurer » reprend le titre du brouillon tant que le titre affiché est celui servi par HFR ; un titre modifié à la main reste prioritaire. Édition MP ([#1625](https://github.com/ForumHFR/redface2/issues/1625)) : la réponse de HFR à l'envoi d'une édition est maintenant capturée sur un vrai envoi (PR [#1637](https://github.com/ForumHFR/redface2/pull/1637)) et reconnue comme un succès ; le retour au fil est lié au compte qui a envoyé, et le brouillon d'un message autre que le premier n'enregistre plus le sujet de la conversation (PR [#1639](https://github.com/ForumHFR/redface2/pull/1639)).

## `0.69.20` — `internal` (dev) — 2026-11-14

Éditer son propre message en MP ([#1625](https://github.com/ForumHFR/redface2/issues/1625), PR [#1634](https://github.com/ForumHFR/redface2/pull/1634) et [#1635](https://github.com/ForumHFR/redface2/pull/1635)) : le menu « … » d'un message MP propose « Modifier » sur ses propres messages, en 1:1 comme à plusieurs. L'éditeur de post s'ouvre en mode édition, avec le sujet éditable au premier message ; brouillon, restauration et fermeture suivent les règles de l'éditeur. Au retour, la page éditée est rafraîchie et l'accusé « Message modifié » s'affiche. La réponse de HFR à l'envoi d'une édition MP n'a pas encore été observée : si elle n'est pas reconnue, l'app l'annonce comme incertaine au lieu d'un succès.

## `0.69.19` — `internal` (dev) — 2026-11-14

Remarques de XaTriX sur la 0.69.11 ([#1417](https://github.com/ForumHFR/redface2/issues/1417)), suite. Ton du message (PR [#1626](https://github.com/ForumHFR/redface2/pull/1626)) : deux lignes de 8 à toutes les largeurs, sprites à échelle entière, nets. Envoi dans un sujet ([#1437](https://github.com/ForumHFR/redface2/issues/1437), PR [#1627](https://github.com/ForumHFR/redface2/pull/1627)) : quand la réponse ouvre une nouvelle page, l'accusé porte « Dernière page » dès le premier affichage au lieu de s'afficher deux fois. Réponse rapide ([#1450](https://github.com/ForumHFR/redface2/issues/1450), PR [#1629](https://github.com/ForumHFR/redface2/pull/1629)) : la feuille attend l'enregistrement du brouillon avant de se fermer ; si l'enregistrement échoue, « Rester » ou « Quitter sans enregistrer », comme dans les éditeurs plein écran. Multi-citation ([#1616](https://github.com/ForumHFR/redface2/issues/1616)) : le panier se vide dès que les citations sont enregistrées dans le brouillon, sans attendre l'envoi. Feuilles ([#1417](https://github.com/ForumHFR/redface2/issues/1417), PR [#1630](https://github.com/ForumHFR/redface2/pull/1630)) : plus aucune feuille n'a de cran à mi-hauteur (menus d'un post, d'une image, d'un message MP, participants, profil, sélecteurs de page) ; la feuille des smileys garde la même hauteur quel que soit l'onglet ; la feuille Options des éditeurs MP montre environ cinq formats au lieu de trois. Nouveau sujet et nouveau MP (PR [#1631](https://github.com/ForumHFR/redface2/pull/1631)) : tant qu'un brouillon ↺ est proposé, le titre et les destinataires saisis sont enregistrés, et « Ignorer » ne les efface plus.

## `0.69.18` — `internal` (dev) — 2026-11-13

Feuille Options des éditeurs ([#1417](https://github.com/ForumHFR/redface2/issues/1417), [#1513](https://github.com/ForumHFR/redface2/issues/1513), [#1516](https://github.com/ForumHFR/redface2/issues/1516)) : deux onglets « Options | Formats » à hauteur stable, un seul cran, Retour ferme en un geste. Onglet Options : « Réglages de l'éditeur » en haut, qui nomme le raccourci de la barre, puis le ton du message (réponse, sujet), puis signature, smileys et notification. Onglet Formats : les douze formats avec leur effet, appliqués à la sélection ; Couleur en cinq teintes. La feuille rouvre toujours sur Options. Tagbug DEV #2805926 : les feuilles Options, smileys et ↺ ouvertes clavier visible se dimensionnent sur la position finale du clavier au lieu de suivre son retrait image par image (à confirmer sur appareil : un saut reste visible sur émulateur).

## `0.69.17` — `internal` (dev) — 2026-11-13

Remarques de XaTriX sur la 0.69.11 ([#1417](https://github.com/ForumHFR/redface2/issues/1417)). Aperçu ([#1452](https://github.com/ForumHFR/redface2/issues/1452), PR [#1618](https://github.com/ForumHFR/redface2/pull/1618)) : une image insérée dans un lien ou un style (`[url=…][img]…[/img][/url]`, forme par défaut de l'upload) s'affiche comme dans le sujet ; une image en échec est réessayée à chaque ouverture de l'aperçu. Rangée des formats ([#1513](https://github.com/ForumHFR/redface2/issues/1513), PR [#1620](https://github.com/ForumHFR/redface2/pull/1620)) : Gras, Italique, Souligné, Barré, Lien, Spoiler, Couleur, Puce, Citation, Code, Bloc fixé, E-mail ; Puce et E-mail sont nouveaux, aussi proposés comme raccourci ; la lecture garde les puces des listes HFR. Réglages ([#1516](https://github.com/ForumHFR/redface2/issues/1516), PR [#1621](https://github.com/ForumHFR/redface2/pull/1621)) : la feuille Options des éditeurs plein écran se termine par « Réglages de l'éditeur », qui ouvre Édition et publication ; Retour revient à l'éditeur intact, la barre du bas reste cachée. Ton du message ([#1513](https://github.com/ForumHFR/redface2/issues/1513), PR [#1622](https://github.com/ForumHFR/redface2/pull/1622)) : grille refaite, nom du ton dans l'en-tête, seize noms lus, cases de 48 dp, sprites nets, 6 ou 8 colonnes selon la largeur.

## `0.69.16` — `internal` (dev) — 2026-11-13

Citation visible partout, brouillon sous ↺ ([#1450](https://github.com/ForumHFR/redface2/issues/1450), PR [#1614](https://github.com/ForumHFR/redface2/pull/1614) et [#1615](https://github.com/ForumHFR/redface2/pull/1615)) : « Citer » insère la citation tout de suite, en réponse à un sujet comme en MP, même quand un brouillon non envoyé existe ; ce brouillon reste sous ↺, signalé par un point, jamais restauré d'office, et « Envoyer » n'est plus bloqué par lui. La feuille de ↺ liste les brouillons avec leur date et un extrait de deux lignes. « Restaurer » remet le brouillon, puis les citations dans l'ordre, puis la saisie. Une citation seule, non modifiée, ne devient pas un brouillon. Les brouillons offerts sont désormais durables (gardés après un envoi fait sans ouvrir ↺). Fermeture des quatre éditeurs plein écran : si le brouillon ne peut pas être enregistré (stockage en échec, conflit, saisie pendant l'écriture), l'éditeur reste ouvert et demande « Rester » ou « Quitter sans enregistrer » au lieu de perdre la saisie en silence.

## `0.69.15` — `internal` (dev) — 2026-11-12

Bouton d'envoi de l'éditeur ([#1417](https://github.com/ForumHFR/redface2/issues/1417), PR [#1612](https://github.com/ForumHFR/redface2/pull/1612)) : la pilule « Envoyer » devient un avion en papier dans un rond de 48 dp (40 dp en paysage avec le clavier), dans les éditeurs plein écran (réponse, nouveau sujet, MP, modification). La barre gagne de la place pour les formats ; armé par « Confirmation avant publication », le bouton passe à une coche ; un appui long affiche « Envoyer » ou « Confirmer l'envoi ». La réponse rapide garde son bouton texte.

## `0.69.14` — `internal` (dev) — 2026-11-12

Icônes de l'éditeur ([#1417](https://github.com/ForumHFR/redface2/issues/1417), PR [#1610](https://github.com/ForumHFR/redface2/pull/1610)) : le trait passe de 2,5 à 2 dp sur les icônes propres à l'éditeur, B compris, plus proche de la graisse des Material Symbols ; la barre paraît moins grasse et le B se distingue de I, U et S. La flèche retour, les chevrons et le crayon, partagés avec le reste de l'app, restent à 2,5 en attendant une décision sur la portée.

## `0.69.13` — `internal` (dev) — 2026-11-12

Suite du correctif de l'éditeur ([#1450](https://github.com/ForumHFR/redface2/issues/1450), PR [#1608](https://github.com/ForumHFR/redface2/pull/1608)) : l'offre de brouillon ↺ s'ouvre en feuille du bas, et l'information « Brouillon retrouvé, citation en attente » disparaît seule.

- **Offre de brouillon** : dans la réponse et la modification d'un post, le nouveau sujet, la réponse MP et le nouveau MP, ↺ ouvre une feuille du bas avec Restaurer et Ignorer, plus la mention « Citation en attente » quand une citation attend. Elle ne s'ouvre jamais d'elle-même ; la fermer sans choisir garde ↺. Nouvelle icône (symbole Material `restore_page`). La réponse rapide est inchangée.
- **« Brouillon retrouvé, citation en attente »** : l'information se retire seule après 5 s, davantage si le délai d'accessibilité d'Android est allongé, en ne comptant que le temps où l'éditeur est à l'écran. Un premier tap sur ↺ ouvre directement la feuille.

## `0.69.12` — `internal` (dev) — 2026-11-11

Correctif de l'éditeur de réponse ([#1450](https://github.com/ForumHFR/redface2/issues/1450), PR [#1606](https://github.com/ForumHFR/redface2/pull/1606)) : « Citer » alors qu'un brouillon attend une décision charge de nouveau le formulaire (titre du sujet, favoris HFR, Envoyer). La citation attend Restaurer ou Ignorer, signalée par « Citation en attente », puis s'insère une seule fois.

## `0.69.11` — `internal` (dev) — 2026-11-11

Refonte de l'éditeur ([#1417](https://github.com/ForumHFR/redface2/issues/1417)) : le nouveau chrome arrive sur les quatre éditeurs. Lots R1a-1 ([#1513](https://github.com/ForumHFR/redface2/issues/1513)), R1a-2 ([#1450](https://github.com/ForumHFR/redface2/issues/1450)), R1b-1 ([#1451](https://github.com/ForumHFR/redface2/issues/1451)), R1b-2a ([#1514](https://github.com/ForumHFR/redface2/issues/1514)), R1b-2b ([#1515](https://github.com/ForumHFR/redface2/issues/1515)), R2a et R2b ([#1452](https://github.com/ForumHFR/redface2/issues/1452)), R6 ([#1516](https://github.com/ForumHFR/redface2/issues/1516)) ; PR [#1583](https://github.com/ForumHFR/redface2/pull/1583) à [#1603](https://github.com/ForumHFR/redface2/pull/1603).

- **Nouveau chrome** : la réponse et la modification d'un post, la création et la modification d'un sujet, la réponse MP et le nouveau MP passent par le même éditeur. App bar (« Répondre », « Modifier », catégorie du sujet, « Nouveau message »), barre d'action en bas avec les rangées Format, Couleur et Image, panneau d'en-tête (titre et sous-catégorie du sujet, destinataires et sujet du MP). L'ancien chrome est supprimé.
- **Reprise** : après une rotation ou la fermeture de l'app par le système, l'éditeur reprend le texte, la sélection, le défilement et l'en-tête. Le texte d'un MP ne passe jamais par l'état sauvegardé du système.
- **Nouveau MP** : destinataires en puces, validées par la virgule, collage d'une liste accepté ; sujet limité à 70 caractères avec compteur ; « Compléter » sur un destinataire inconnu.
- **Citations** : en mode cartes, les cartes quittent la tête du champ pour le panneau des citations (icône ❝ N de l'app bar), qui annonce ses changements à TalkBack.
- **Aperçu** : il s'ouvre à côté du texte, dessous en portrait et à droite en paysage, avec un séparateur redimensionnable. Le clavier reste prioritaire : pendant la frappe, l'aperçu est masqué, puis revient à la fermeture du clavier.
- **Raccourci de la barre d'action** : nouveau réglage dans « Édition et publication », « Aucun » par défaut, pour placer une action dans la barre (lien, image, smiley perso…). « Smiley perso » insère `[:]` ou enrobe la sélection.
- **Publication** : la CD refuse un APK ou un AAB auquel manquent des modules Hilt ([#1582](https://github.com/ForumHFR/redface2/pull/1582)).
- Suivi connu : focus TalkBack après le retrait ou le déplacement d'une carte de citation ([#1599](https://github.com/ForumHFR/redface2/issues/1599)).

## `0.69.10` — `internal` (dev) — 2026-11-09

Correctif de la 0.69.9 : le build publié `app-v376` démarrait en crash. Il lui manquait les modules Hilt de `feature:topic`, perdus par une régression de KSP 2.3.13 lors de la génération de code ([google/ksp#3286](https://github.com/google/ksp/issues/3286)). Le code de l'app n'est pas en cause.

- **Build** : retour à KSP 2.3.12 ; Dependabot ignore KSP 2.3.13.
- Contenu fonctionnel identique à la 0.69.9 (#1574), plus deux changements sans effet visible : captures Roborazzi comparées à des références ([#1575](https://github.com/ForumHFR/redface2/pull/1575)) et annulation du sélecteur d'images sans message d'erreur ([#1578](https://github.com/ForumHFR/redface2/pull/1578)).

## `0.69.9` — `internal` (dev) — 2026-11-09

Refonte de l'éditeur ([#1417](https://github.com/ForumHFR/redface2/issues/1417)), lot R0c ([#1512](https://github.com/ForumHFR/redface2/issues/1512)) : correctif relevé pendant la recette sur appareil ([#1574](https://github.com/ForumHFR/redface2/pull/1574)).

- **Modifier un message** : le texte est verrouillé tant que le message d'origine n'est pas chargé (frappe, insertions et images refusées, envoi impossible) ; un formulaire incomplet est refusé et « Recharger » est proposé. Corrige le remplacement d'un message entier par un texte tapé avant le chargement.

## `0.69.8` — `internal` (dev) — 2026-11-08

Refonte de l'éditeur ([#1417](https://github.com/ForumHFR/redface2/issues/1417)), lot R0c ([#1512](https://github.com/ForumHFR/redface2/issues/1512)) : éditeur de post ([#1567](https://github.com/ForumHFR/redface2/pull/1567)) et deux correctifs ([#1568](https://github.com/ForumHFR/redface2/pull/1568), [#1569](https://github.com/ForumHFR/redface2/pull/1569)).

- **Éditeur de post** : le champ de texte appartient désormais au ViewModel. Chaque action de la barre d'outils ou smiley s'annule en un pas ; une frappe pendant un envoi armé le désarme ; les citations chargées pendant un upload s'insèrent une seule fois, après l'upload.
- **Modification du premier post** : le corps est verrouillé tant que le texte du serveur n'est pas chargé (frappe, insertions et images refusées, envoi impossible) ; un formulaire incomplet est refusé et « Recharger » est proposé. Corrige l'écrasement du premier post par un texte partiel tapé avant le chargement.
- **MP** : une offre de brouillon sans corps (destinataire ou sujet seuls) ne touche plus au texte en cours ; « Restaurer » est inactif pendant un envoi, dans le nouveau MP et la réponse MP.

## `0.69.7` — `internal` (dev) — 2026-11-08

Refonte de l'éditeur ([#1417](https://github.com/ForumHFR/redface2/issues/1417)) : demande de citation durable ([#1553](https://github.com/ForumHFR/redface2/issues/1553) ; [#1564](https://github.com/ForumHFR/redface2/pull/1564)) et lot R0c, partie 3 ([#1512](https://github.com/ForumHFR/redface2/issues/1512) ; [#1565](https://github.com/ForumHFR/redface2/pull/1565)).

- **Citations** : une demande de citation survit à la mort du processus ; la feuille de réponse rapide propose « Recharger » et « Ignorer la citation » ; l'agrandissement vers l'éditeur complet est inactif tant que l'offre de brouillon n'est pas tranchée.
- **Éditeur de post, brouillon** : « Restaurer » suit la règle commune aux éditeurs (graine intacte remplacée, texte tapé après elle gardé, sinon ajout à la fin).
- **Formulaire de sujet** : le champ de texte appartient désormais au ViewModel. Chaque action de la barre d'outils ou smiley s'annule en un pas ; l'aperçu est calculé hors du fil principal ; une frappe pendant un envoi armé le désarme.
- **Formulaire de sujet, brouillon** : « Restaurer » suit la même règle ; un brouillon réduit au titre ne touche pas au corps ; « Restaurer » est inactif tant que le formulaire charge, pendant un upload et pendant un envoi.
- Maintenance : materialKolor 6.0.0 sans changement de couleurs ([#1550](https://github.com/ForumHFR/redface2/issues/1550)) ; test de cohérence de la documentation plus robuste ([#1545](https://github.com/ForumHFR/redface2/issues/1545)).

## `0.69.6` — `internal` (dev) — 2026-11-08

Refonte de l'éditeur ([#1417](https://github.com/ForumHFR/redface2/issues/1417)), lot R0c, partie 4 ([#1512](https://github.com/ForumHFR/redface2/issues/1512) ; [#1560](https://github.com/ForumHFR/redface2/pull/1560)).

- **Réponse MP** : le champ de texte appartient désormais au ViewModel, comme pour le nouveau MP. Chaque action de la barre d'outils, chaque smiley ou citation s'annule en un pas ; l'aperçu est calculé hors du fil principal ; une frappe pendant un envoi armé le désarme.
- **Réponse MP, brouillon** : « Restaurer » tient compte de la citation préremplie. Une citation intacte est remplacée par le brouillon, le texte tapé après elle est gardé après le brouillon, sinon le brouillon est ajouté à la fin ; une seule annulation suffit à revenir en arrière. Tant que le formulaire charge, « Restaurer » est inactif ; hors ligne, le bandeau reste visible au-dessus de l'erreur et le brouillon peut être repris.
- **Réponse MP, saisie précoce** : un texte tapé avant l'arrivée du formulaire est combiné à la citation, puis sauvegardé dans le brouillon.

## `0.69.5` — `internal` (dev) — 2026-11-07

Deux correctifs de la visionneuse ([#1411](https://github.com/ForumHFR/redface2/issues/1411) ; [#1556](https://github.com/ForumHFR/redface2/pull/1556)), ([#1309](https://github.com/ForumHFR/redface2/issues/1309) ; [#1557](https://github.com/ForumHFR/redface2/pull/1557)) et refonte de l'éditeur ([#1417](https://github.com/ForumHFR/redface2/issues/1417)), lot R0c, parties 0 et 1 ([#1512](https://github.com/ForumHFR/redface2/issues/1512) ; [#1555](https://github.com/ForumHFR/redface2/pull/1555), [#1558](https://github.com/ForumHFR/redface2/pull/1558)).

- **Visionneuse, GIF** : un seul GIF animé est décodé à la fois. Au retour d'un GIF zoomé, la liste ne relance plus une dizaine de décodages simultanés : fin des gels, des images absentes et des ANR sur les appareils à faible mémoire (émulateur à 256 Mo : 421 → 3 GC bloquants, thread principal bloqué 21 → 0 fois).
- **Visionneuse, gestes** : un balayage vertical sur une image zoomée qui ne peut pas défiler verticalement ne fait plus réapparaître la barre d'actions comme un tap. Tap, double tap, pincement et défilement inchangés.
- **Éditeur, sauvegarde** : les insertions de la barre d'outils, des smileys et des citations ne remplacent plus tout le texte. Sur un long message, l'état sauvegardé grossissait à chaque insertion jusqu'à faire planter l'application au passage en arrière-plan (851 ko après 10 insertions sur 20 000 caractères) ; il reste désormais autour de 50 ko.
- **Nouveau MP** : le champ de texte appartient désormais au ViewModel. Chaque action de la barre d'outils, chaque smiley ou citation s'annule en un pas ; l'aperçu est calculé hors du fil principal et vidé au masquage ; « Restaurer » est désactivé pendant l'envoi d'une image ; une frappe pendant un envoi armé le désarme.

## `0.69.4` — `internal` (dev) — 2026-11-07

Refonte de l'éditeur ([#1417](https://github.com/ForumHFR/redface2/issues/1417)), lot R0b, partie 2 sur 2 ([#1456](https://github.com/ForumHFR/redface2/issues/1456) ; [#1551](https://github.com/ForumHFR/redface2/pull/1551)) : les cinq éditeurs (post, nouveau sujet, réponse rapide, réponse MP, nouveau MP) partagent un type d'erreur commun et ses textes. L'interface ne change pas, hors textes ; la nouvelle barre de l'éditeur arrive avec R1a-1.

- **Erreurs** : textes réécrits (résumé court, détail précis). Une erreur ne disparaît plus à la frappe ni à la sélection ; elle est levée quand l'opération qu'elle concerne réussit, ou par l'utilisateur.
- **Citation non chargée** : « Envoyer » reste inactif tant qu'une citation demandée manque. Le bouton de la bannière devient « Recharger » (sans rien envoyer), puis « Ignorer la citation » après deux échecs : rien n'est inséré, le texte reste. La demande survit à la fermeture de la réponse rapide, au passage à l'éditeur complet et à un arrêt de l'application ; une citation déjà publiée n'est jamais réinsérée.
- **Brouillon** : un échec d'enregistrement du brouillon a son propre message et ne remplace jamais un « Envoi incertain ».
- **Images** : « Sélecteur absent » quand aucun sélecteur n'est installé ; au-delà de dix images, les dix premières sont gardées avec une information ; un lot arrêté garde son compteur `k/N` et les images déjà insérées.
- **MP** : une réponse refusée comme « sujet verrouillé » est présentée comme envoi incertain (vérifiez la conversation), ce que son texte disait déjà.

## `0.69.3` — `internal` (dev) — 2026-11-07

Offre « Dernière page » après envoi ([#1437](https://github.com/ForumHFR/redface2/issues/1437) ; [#1546](https://github.com/ForumHFR/redface2/pull/1546)) : après une réponse ou une citation depuis une page qui n'est pas la dernière, l'offre apparaît aussi quand le rechargement prend plus d'une seconde.

- La confirmation « Message publié » reste immédiate ; l'offre la complète sans doublon.
- Régression de `0.67.0` ([#1525](https://github.com/ForumHFR/redface2/pull/1525)), signalée par **nicko** sur le topic DEV (post #2805459).

## `0.69.2` — `internal` (dev) — 2026-11-06

Refonte de l'éditeur ([#1417](https://github.com/ForumHFR/redface2/issues/1417)), lot R0m ([#1509](https://github.com/ForumHFR/redface2/issues/1509) ; [#1524](https://github.com/ForumHFR/redface2/pull/1524)) : `material3` passe en **1.5.0-beta02**, épinglé sur la BOM Compose stable 2026.09.00 (foundation, ui et runtime restent en 1.12.1). Prérequis de la refonte ; l'interface ne change pas, sauf sur un point.

- Fermeture d'une feuille par glissé : relâcher en mouvement ferme toujours ; après un arrêt du doigt, il faut avoir tiré la feuille au-delà de la moitié de sa hauteur (auparavant, 120 à 200 px suffisaient). Changement de material3 1.5, accepté.
- Les feuilles d'options de l'éditeur, de pagination du sujet et de pagination des MP gardent leur comportement de la 1.4 ; écran des couleurs adapté à la 1.5 (placeholder des champs).
- Vérifié sur émulateur API 34 et sur Galaxy S10e (API 31) : 15 feuilles sur 17, smileys, menus, navigation ; 140 captures Roborazzi identiques au pixel entre 1.4 et 1.5.
- Porte Gm : au moins trois jours en dev sans retour bloquant avant toute bêta qui contient ce lot.

## `0.69.1` — `internal` (dev) — 2026-11-06

Retour depuis « cité N fois » ([#1447](https://github.com/ForumHFR/redface2/issues/1447) ; [#1541](https://github.com/ForumHFR/redface2/pull/1541)) : après avoir touché un message citant dans la liste, un seul Back ramène au post de départ. Auparavant, le premier Back ne faisait rien et le second quittait le sujet.

- Le correctif couvre aussi les sauts sur la même page, après une arrivée par lien direct sans défilement et pendant une recherche dans le sujet.
- Défaut ancien ([#783](https://github.com/ForumHFR/redface2/issues/783)), rendu visible en `0.67.1` par #1447. Merci à **Dintr-un lemn** pour son retour sur le topic DEV (post #2805442).

## `0.69.0` — `internal` (dev) — 2026-11-06

Refonte de l'éditeur ([#1417](https://github.com/ForumHFR/redface2/issues/1417)), lot R0b, partie 1 ([#1456](https://github.com/ForumHFR/redface2/issues/1456) ; [#1539](https://github.com/ForumHFR/redface2/pull/1539)) : les échecs d'envoi sont classés selon le moment de la coupure, sur les cinq surfaces d'envoi et le signalement.

- Une coupure prouvée **avant** le départ du message (pas de réseau, serveur injoignable, connexion refusée ou expirée) affiche l'erreur réseau habituelle : rien n'est parti, on peut renvoyer. Jusqu'ici, toute erreur réseau était présentée comme « Envoi incertain ».
- Une coupure **après** un départ possible, une réponse HFR inattendue ou une page de connexion reçue après l'envoi restent « Envoi incertain » : vérifier le sujet ou la conversation avant de renvoyer. La page de connexion est désormais traitée ainsi sur toutes les surfaces.
- Une préparation impossible (citation non récupérée, formulaire vide ou illisible) n'envoie rien et le dit.
- Une annulation avant l'envoi est enregistrée comme telle ; si l'app est fermée pendant l'envoi, la tentative est restaurée comme incertaine.
- Les textes affichés ne changent pas (nouveaux messages d'erreur avec la partie 2).

## `0.68.0` — `open` (bêta) — 2026-11-03

Promotion bêta du lot développé en dev de `0.66.0` à `0.67.2`, complété par le formulaire de signalement, depuis la précédente bêta `0.65.0`. Le détail par version dev figure dans les entrées ci-dessous. Contenu :

- **Signalement intégré** ([#1531](https://github.com/ForumHFR/redface2/issues/1531), [#1532](https://github.com/ForumHFR/redface2/pull/1532), [#1534](https://github.com/ForumHFR/redface2/pull/1534)) : formulaire dans Réglages → Compte HFR → « Signaler un contenu ou un problème », et dans le menu compte → « Signaler un contenu ». Choix du motif (dont la sécurité des enfants), description et lien facultatif ; envoi par MP HFR au compte du projet XaTriX, sans quitter l'app. Une connexion HFR est nécessaire ; sans connexion, « Écrire par email » reste disponible. La page CSAE décrit ce parcours, ajouté à la suite du refus Play « normes pour la sécurité des enfants ». L'action « Alerter » les modérateurs HFR reste distincte.
- **Accusés d'envoi** ([#1437](https://github.com/ForumHFR/redface2/issues/1437), [#1446](https://github.com/ForumHFR/redface2/issues/1446), [#1525](https://github.com/ForumHFR/redface2/pull/1525)) : une seule confirmation « Message publié » ou « Message modifié » dans la vue Topic, y compris depuis les drapeaux, sans disparition prématurée au rafraîchissement. Après une citation depuis une ancienne page, le bouton « Dernière page » rejoint la dernière page réelle ; cette offre survit à une rotation ou au retour dans l'app.
- **Envoi plus sûr** ([#1301](https://github.com/ForumHFR/redface2/issues/1301), [#1522](https://github.com/ForumHFR/redface2/pull/1522)) : doubles envois évités et texte publié retiré des brouillons sur les cinq surfaces d'envoi (réponse/citation, nouveau sujet, réponse MP, nouveau MP, réponse rapide). Si l'envoi est incertain, l'app le signale, garde la saisie et invite à vérifier avant de renvoyer (exception : à la déconnexion ou au changement de compte, les brouillons privés — MP et signalement — sont effacés, même incertains) ; si le brouillon ne peut pas être enregistré avant l'envoi, rien ne part. Aucun renvoi automatique ni envoi sous un autre compte.
- **Citations** ([#1447](https://github.com/ForumHFR/redface2/issues/1447), [#1527](https://github.com/ForumHFR/redface2/pull/1527)) : un saut vers un message absent de la page affichée recharge la page une fois ; la position de lecture n'est plus bloquée sur cette page.
- **Accessibilité** ([#1448](https://github.com/ForumHFR/redface2/issues/1448), [#1529](https://github.com/ForumHFR/redface2/pull/1529)) : TalkBack n'annonce plus deux fois les boutons « Première page » et « Dernière page » du sélecteur de page des sujets et des MP.
- **Refus HFR** ([#1532](https://github.com/ForumHFR/redface2/pull/1532)) : meilleure reconnaissance du refus « pseudo inexistant » lors d'un nouveau MP et de l'anti-flood lors de la création d'un sujet.
- Dépendances : mises à jour AndroidX ([#1460](https://github.com/ForumHFR/redface2/pull/1460)), réseau et images ([#1518](https://github.com/ForumHFR/redface2/pull/1518)), outillage de build ([#1458](https://github.com/ForumHFR/redface2/pull/1458)) et action CI paths-filter ([#1457](https://github.com/ForumHFR/redface2/pull/1457)).

---

## `0.67.2` — `internal` (dev) — 2026-11-03

Accessibilité du sélecteur de page ([#1448](https://github.com/ForumHFR/redface2/issues/1448) ; [#1529](https://github.com/ForumHFR/redface2/pull/1529)) : TalkBack n'annonce plus deux fois les boutons « Première page » et « Dernière page » (vue Topic et MP).

## `0.67.1` — `internal` (dev) — 2026-11-03

Saut de citation dans la vue Topic ([#1447](https://github.com/ForumHFR/redface2/issues/1447) ; [#1527](https://github.com/ForumHFR/redface2/pull/1527)) : un saut vers un message absent de la page affichée (par exemple « voir le message citant » contre une page en cache) recharge la page une fois puis atterrit sur le message ; la position de lecture n'est plus bloquée sur cette page.

## `0.67.0` — `internal` (dev) — 2026-11-02

Accusés d'envoi dans la vue Topic ([#1437](https://github.com/ForumHFR/redface2/issues/1437), [#1446](https://github.com/ForumHFR/redface2/issues/1446), volet Topic de [#1301](https://github.com/ForumHFR/redface2/issues/1301) ; [#1525](https://github.com/ForumHFR/redface2/pull/1525)) : une seule confirmation par envoi, qui ne disparaît plus en un éclair.

- **« Message publié »** après une réponse ou une citation, **« Message modifié »** après une édition (premier message compris). Aussi depuis les drapeaux.
- Durée fixe : 4 s, ou 10 s quand un bouton est proposé, allongée selon les réglages d'accessibilité. La fin du rafraîchissement ne la coupe plus.
- **« Message supprimé »** s'affiche de la même façon (plus de bulle système).
- Après une citation d'une page ancienne : « Message publié » avec le bouton **« Dernière page »**, au lieu d'un numéro de page deviné. Le bouton va à la vraie dernière page au moment du toucher.
- Si la page tarde à se rafraîchir, la confirmation arrive au bout d'1 s au plus, une seule fois ; un échec du rafraîchissement est signalé à part.
- L'offre « Dernière page » survit à une rotation ou au retour dans l'app, et disparaît au changement de compte.

---

## `0.66.0` — `internal` (dev) — 2026-11-02

Envoi des messages plus sûr ([#1301](https://github.com/ForumHFR/redface2/issues/1301), [#1522](https://github.com/ForumHFR/redface2/pull/1522)), premier lot de la refonte de l'éditeur ([#1417](https://github.com/ForumHFR/redface2/issues/1417)) : un envoi confirmé part au plus une fois, et un message publié n'est plus reproposé comme brouillon. Concerne la réponse et la citation, le nouveau sujet, la réponse et la composition de MP, et la réponse rapide.

- **Après la publication**, plus de second envoi possible, et le texte publié n'est plus réenregistré en brouillon au retour.
- **« Envoi incertain »** : si la connexion se coupe après l'émission, l'éditeur le dit au lieu de proposer de renvoyer. Le texte reste modifiable et revient dans cet état à la réouverture : vérifier le sujet avant de renvoyer.
- **« Brouillon non écrit »** : si le brouillon ne peut pas être enregistré avant l'envoi, rien ne part.
- Bouton de confirmation : un second toucher trop rapproché (moins de 400 ms) ne publie pas ; le délai de confirmation suit l'horloge, aussi avec « Supprimer les animations », et s'allonge selon les réglages d'accessibilité. Préférence illisible = confirmation demandée.
- Aucun envoi n'est relancé ni redirigé automatiquement. Un envoi demandé sous un compte n'est jamais émis sous un autre.
- Journal de diagnostic : étapes et durées des envois, sans texte ni identifiant d'éditeur.

---

## `0.65.0` — `open` (bêta) — 2026-10-31

Promotion bêta du lot développé en dev de `0.63.0` à `0.64.9`, depuis la précédente bêta `0.62.0`. Le détail par version dev figure dans les entrées ci-dessous. Contenu :

- **Smileys** ([#1154](https://github.com/ForumHFR/redface2/issues/1154)) : onglet Favoris du sélecteur (favoris HFR du compte, favoris de l'appareil, « Les plus utilisés »), ajout et retrait des favoris HFR depuis l'app, détail du smiley à l'appui long (code, nombre d'envois, favoris, insertion, copie, mots-clés du wiki HFR) ; les favoris HFR restent propres au compte connecté.
- **Profil** ([#1467](https://github.com/ForumHFR/redface2/issues/1467)) : lien « Configuration matérielle » dans la carte et la page profil, qui ouvre la configuration du membre dans une feuille dédiée. Suggestion d'AnthonyD.
- **Drapeaux** ([#984](https://github.com/ForumHFR/redface2/issues/984)) : refresh plus fiable (plus de liste « réussie » sans les épinglés, requêtes réellement annulées, drapeau supprimé qui ne revient plus, liste incomplète signalée avec « Réessayer »), et mesures détaillées du refresh dans Diagnostic → Copier, avec le contexte réseau, sans pseudo ni sujet ni URL. Depuis cette bêta, « Copier » n'exporte plus que ces mesures et les événements du sélecteur de smileys, précédés de la version, du canal, de l'API Android et du modèle d'appareil ; les autres entrées du journal restent visibles à l'écran.
- Compose BOM 2026.09.00 (correctifs).

Review de promotion : double relecture indépendante du diff `main...dev`, Astra (`gpt-6-astra`, xhigh) et Claude Fable 5.1. Astra a bloqué la promotion : après un changement de compte, un éditeur resté ouvert montrait les favoris HFR de l'ancien compte dans le sélecteur. Corrigé avant merge ([#1507](https://github.com/ForumHFR/redface2/pull/1507)) : favoris et commandes HFR masqués jusqu'à un formulaire du nouveau compte, compte du geste revérifié avant toute requête ; gate Fable GO (la revérification par Astra n'a pas pu tourner, quota épuisé). Fable : guide des diagnostics, ligne « À venir » des Réglages et limites connues corrigés avant merge ; mineurs fichés ([#1506](https://github.com/ForumHFR/redface2/issues/1506), [#984](https://github.com/ForumHFR/redface2/issues/984)).

Limites connues : les favoris de l'appareil et le Top d'usage restent sur l'appareil, sans synchronisation ; le lien « Configuration matérielle » n'apparaît que si HFR le propose sur la page profil du membre (quelques membres ont une configuration que HFR ne lie pas) ; l'appui long sur un smiley pendant la lecture n'ouvre pas encore son détail ([#1498](https://github.com/ForumHFR/redface2/issues/1498)). Nouvelle permission `ACCESS_NETWORK_STATE` (« voir les connexions réseau », accordée d'office) pour le contexte réseau des diagnostics.

---

## `0.64.9` — `internal` (dev) — 2026-10-31

Configuration matérielle derrière un lien ([#1467](https://github.com/ForumHFR/redface2/issues/1467), [#1503](https://github.com/ForumHFR/redface2/pull/1503)), retour de XaTriX sur la 0.64.8.

- **La carte et la page profil n'affichent plus la configuration en ligne** : un lien « Configuration matérielle » ouvre une feuille dédiée, avec le texte complet et sélectionnable.
- Le lien n'apparaît que si HFR le propose sur la page profil du membre. La configuration n'est lue qu'au toucher.
- Retour, toucher à côté ou glisser vers le bas ferment la feuille et laissent la carte ouverte.

---

## `0.64.8` — `internal` (dev) — 2026-10-30

Configuration matérielle dans la carte profil ([#1467](https://github.com/ForumHFR/redface2/issues/1467), [#1501](https://github.com/ForumHFR/redface2/pull/1501)), suggestion d'AnthonyD.

- **La carte profil ouverte depuis un post affiche la configuration matérielle du membre**, après les actions, repliée à quatre lignes avec « Tout afficher ». Le texte est sélectionnable pour recopier une référence.
- **Page profil complète** : même section, sans repli.
- La configuration est lue sans compte, à part du profil : elle n'en retarde pas l'affichage. Membre sans configuration : rien ne s'affiche. Échec réseau : « Configuration indisponible » avec « Réessayer ».

---

## `0.64.7` — `internal` (dev) — 2026-10-30

Retours sur le détail du smiley ([#1154](https://github.com/ForumHFR/redface2/issues/1154), [#1499](https://github.com/ForumHFR/redface2/pull/1499)).

- **Toutes les commandes du détail sont visibles sans défiler** : en-tête compact (smiley à gauche, code, nombre d'envois et favoris à droite), puis « Insérer dans le message », « Copier le code » et les favoris. Les mots-clés passent en dernier, sur deux lignes, avec « Tout afficher » s'il y en a plus.
- **La feuille ne se ferme plus pendant l'appui long** : un léger glissement du doigt après l'ouverture du détail pouvait être pris pour un « glisser pour fermer ». Le reste du geste est désormais ignoré.
- **Diagnostic** : le sélecteur de smileys note ses ouvertures, fermetures et chargements de mots-clés, sans aucun code de smiley. Réglages → Réseau et cache → Maintenance → Diagnostic → Copier.

---

## `0.64.6` — `internal` (dev) — 2026-10-30

Mots-clés du wiki dans le détail du smiley ([#1154](https://github.com/ForumHFR/redface2/issues/1154), [#1496](https://github.com/ForumHFR/redface2/pull/1496)), lot 2 de la maquette B.

- **Le détail d'un smiley perso affiche ses mots-clés du wiki HFR**, en puces sous le code et le compteur. Lecture publique, sans compte.
  - « Aucun mot-clé sur le wiki » quand le smiley n'en a pas ou n'est pas dans le wiki ;
  - « Mots-clés indisponibles » avec « Réessayer » en cas d'échec réseau ;
  - rien pour les smileys standard, qui ne sont pas dans le wiki.
- Les mots-clés déjà chargés restent en mémoire : revenir sur un smiley ou tourner l'écran ne recharge rien.
- **Correctif** : un échec d'ajout ou de retrait d'un favori HFR ne s'affiche plus dans le détail d'un autre smiley.

---

## `0.64.5` — `internal` (dev) — 2026-10-30

Détail du smiley à l'appui long ([#1154](https://github.com/ForumHFR/redface2/issues/1154), [#1494](https://github.com/ForumHFR/redface2/pull/1494)), forme choisie par XaTriX sur maquettes.

- **L'appui long sur un smiley ouvre son détail** dans le sélecteur, à la place du petit menu. On y trouve :
  - le smiley en grand, son code et le nombre d'envois sur cet appareil ;
  - son appartenance aux favoris de l'appareil et aux favoris HFR ;
  - « Insérer dans le message » et « Copier le code » ;
  - les actions de favoris.
- **Le retour** (flèche ou geste) ramène à la grille, sur le même onglet et au même endroit, sans perdre la recherche Wiki ; la feuille reste ouverte.
- **TalkBack** : chaque smiley propose « Afficher le détail », en plus des actions directes de favoris.
- Les mots-clés du wiki HFR arrivent dans un prochain lot.

---

## `0.64.4` — `internal` (dev) — 2026-10-29

Onglet Favoris du sélecteur de smileys ([#1154](https://github.com/ForumHFR/redface2/issues/1154), [#1492](https://github.com/ForumHFR/redface2/pull/1492)), proposé par nicko sur le topic DEV.

- **Trois onglets : Favoris | Standard | Wiki.** L'onglet Favoris regroupe trois sections : « Favoris de l'appareil », « Favoris HFR » (déplacés depuis Standard) et « Les plus utilisés » (Top local des smileys envoyés). Il s'ouvre en premier dès qu'il a du contenu ; une recherche Wiki en cours rouvre toujours le Wiki.
- **Appui long sur n'importe quel smiley**, builtins compris : « Gérer les favoris », pour ajouter ou retirer des favoris de l'appareil (256 au plus), en plus des actions HFR existantes sur les persos. Chaque action est aussi disponible avec TalkBack.
- Données conservées sur l'appareil, par compte ; pas encore de synchronisation entre appareils.

---

## `0.64.3` — `internal` (dev) — 2026-10-29

Correctif du sélecteur de smileys signalé sur le topic DEV ([#1154](https://github.com/ForumHFR/redface2/issues/1154), [#1490](https://github.com/ForumHFR/redface2/pull/1490)).

- **Smileys perso du compte** (`[:pseudo:1]`, `[:pseudo:2]`…) : ils ne disparaissent plus de la section Favoris après l'ajout ou le retrait d'un favori HFR. Le formulaire de rédaction les mêle aux favoris, alors que la page de gestion de HFR ne liste que les favoris retirables.
- **Retrait** : un smiley qui ne figure pas dans les favoris HFR (smiley perso du compte) n'affiche plus « Retiré » à tort ; l'app indique qu'il ne peut pas être retiré, puis ne propose plus son retrait.

---

## `0.64.2` — `internal` (dev) — 2026-10-29

Finition du sélecteur de smileys après la gestion des favoris HFR ([#1154](https://github.com/ForumHFR/redface2/issues/1154), [#1488](https://github.com/ForumHFR/redface2/pull/1488)).

- **Onglet Wiki** : le message (ajouté, retiré, échec…) s'affiche brièvement en bas, sans plus décaler le champ de recherche ni la grille, puis disparaît (après 4 s par défaut, plus longtemps si les réglages d'accessibilité le demandent).
- **Messages** : effacés à la fermeture du sélecteur. Un succès obtenu sélecteur fermé reste silencieux ; un échec s'affiche à la réouverture.
- **Échec sans réponse exploitable de HFR** (réseau, réponse inattendue) : l'app ne fige plus l'ancienne liste de favoris si une liste plus récente a été chargée entre-temps.
- **Textes** du sélecteur alignés sur le vouvoiement du reste de l'app (« Tapez », « Réessayez »).

---

## `0.64.1` — `internal` (dev) — 2026-10-29

Deuxième lot du chantier « smileys favoris » ([#1154](https://github.com/ForumHFR/redface2/issues/1154)).

### Éditeur : gérer ses favoris HFR depuis le sélecteur ([#1484](https://github.com/ForumHFR/redface2/pull/1484), [#1486](https://github.com/ForumHFR/redface2/pull/1486))

- **Ajouter un favori HFR** : appui long sur un smiley perso de l'onglet Wiki, puis « Ajouter aux favoris HFR ». **Retirer** : appui long dans la section Favoris (ou sur un smiley du Wiki déjà en favori), puis « Retirer des favoris HFR ». Actions aussi disponibles avec TalkBack.
- Ce sont les favoris du compte HFR, les mêmes que sur le site : 10 au plus, smileys perso seulement. Un message indique le résultat (ajouté, retiré, déjà présent, liste pleine, échec).
- Sécurité : avant chaque retrait, l'app relit la liste sur HFR et vérifie le résultat ensuite (HFR réécrit toute la liste à chaque retrait) ; une seule opération à la fois.

### Moteurs sans affichage ([#1483](https://github.com/ForumHFR/redface2/pull/1483), [#1485](https://github.com/ForumHFR/redface2/pull/1485))

- **Favoris locaux** : liste personnelle de smileys sur l'appareil, distincte des favoris HFR, préparée pour une synchronisation future entre appareils. Pas encore visible.
- **Top d'usage** : l'app compte désormais, sur l'appareil et par compte, les smileys de vos messages envoyés avec succès (hors citations et code), pour proposer plus tard les plus utilisés. Seuls le code du smiley, un compteur et une date sont gardés. Pas encore visible.

---

## `0.64.0` — `internal` (dev) — 2026-10-28

Premier lot du chantier « smileys favoris » ([#1154](https://github.com/ForumHFR/redface2/issues/1154)).

### Éditeur : smileys favoris du compte HFR ([#1154](https://github.com/ForumHFR/redface2/issues/1154), [#1481](https://github.com/ForumHFR/redface2/pull/1481))

- **Les smileys favoris de votre compte HFR** apparaissent dans une section « Favoris » en tête de l'onglet Standard du sélecteur de smileys, dans le même ordre que sur le site : réponse, citation, édition, nouveau sujet et MP.
- Ce sont les favoris gérés sur le site (wiki smilies, « Supprimer des smilies favoris ») ; la section n'apparaît pas si le compte n'en a aucun.
- Lecture seule : pas d'ajout ni de retrait depuis l'app pour l'instant, et aucune requête réseau en plus (la liste vient du formulaire déjà chargé).

---

## `0.63.2` — `internal` (dev) — 2026-10-15

Troisième lot du chantier « refresh des drapeaux lent ou bloqué » ([#984](https://github.com/ForumHFR/redface2/issues/984)) : donner du contexte aux mesures des testeurs.

### Diagnostics : contexte réseau et appareil ([#984](https://github.com/ForumHFR/redface2/issues/984), [#1478](https://github.com/ForumHFR/redface2/pull/1478))

- **Chaque refresh des drapeaux exporte le contexte réseau** pris à son début : type de réseau (wifi, mobile, ethernet, VPN distinct), réseau limité ou non, connexion validée, DNS privé actif, secondes depuis le démarrage du téléphone et depuis le retour dans l'app (démarrage froid compris).
- **Chaque appel détaillé indique la famille de la connexion** utilisée (IPv4 ou IPv6).
- Toujours en champs fermés : ni pseudo, ni sujet, ni URL, ni adresse IP, ni nom de réseau ou de serveur DNS, ni opérateur.
- **Nouvelle permission** `ACCESS_NETWORK_STATE` (« voir les connexions réseau », permission normale accordée d'office) pour lire le type de réseau.

---

## `0.63.1` — `internal` (dev) — 2026-10-14

Deuxième lot du chantier « refresh des drapeaux lent ou bloqué » ([#984](https://github.com/ForumHFR/redface2/issues/984)) : défauts établis par lecture du code, indépendants des mesures de 0.63.0.

### Drapeaux : refresh plus fiable ([#984](https://github.com/ForumHFR/redface2/issues/984), [#1473](https://github.com/ForumHFR/redface2/pull/1473))

- **Plus de refresh « réussi » sans les épinglés** : un refresh demandé ne rejoint plus un chargement lancé avant un changement et devenu périmé ; un chargement remplacé est annulé au lieu de finir ses requêtes.
- **Les requêtes en cours sont vraiment annulées** quand on quitte l'écran ou qu'un refresh est remplacé, au lieu d'aller jusqu'au timeout.
- **Un drapeau supprimé ne réapparaît plus** quand un chargement en cours se termine.
- **Liste incomplète signalée** : si les épinglés d'une catégorie ou une page ne se chargent pas, la liste fraîche s'affiche avec « Liste incomplète : … » et un bouton Réessayer, rattaché à son onglet (agrégé pour Super), au lieu d'une liste trouée présentée comme complète. Le délai minimal entre deux refresh automatiques est conservé, le prochain essai n'est pas retardé.

### Dépendances

- Compose BOM 2026.09.00 (Compose 1.12.1, correctifs seulement) ([#1459](https://github.com/ForumHFR/redface2/pull/1459)).

---

## `0.63.0` — `internal` (dev) — 2026-10-14

Premier lot du chantier « refresh des drapeaux lent ou bloqué » ([#984](https://github.com/ForumHFR/redface2/issues/984)) : mesurer avant de corriger.

### Diagnostics : mesures du refresh des drapeaux ([#984](https://github.com/ForumHFR/redface2/issues/984), [#1469](https://github.com/ForumHFR/redface2/pull/1469))

- **Chaque refresh des drapeaux est chronométré** : déclencheur (lancement, retour d'un sujet, reprise, onglet, pull), refresh ignoré (délai minimal, refresh déjà en cours), durée de chaque phase (catalogue, drapeaux par catégorie, épinglés, écriture locale, affichage), compteurs et issue (complet, incomplet, échec). Retours de styx42, minux et Colonel MythO sur le fil TU.
- **Chaque appel au forum est mesuré** : attente, DNS, connexion, TLS, connexion réutilisée, réponse, total, statut, échec ou annulation. Seuls les appels lents (≥ 1 s), en échec ou annulés sont détaillés, au plus 12 par refresh.
- **Diagnostics → Copier n'exporte plus que ces mesures**, précédées de la version, du canal, de l'API Android et du modèle d'appareil : ni pseudo, ni sujet, ni URL, ni message d'erreur brut. Les autres entrées restent visibles à l'écran.
- Aucun changement de comportement : mêmes requêtes, même ordre, mêmes délais.

---

## `0.62.0` — `open` (bêta) — 2026-09-22

Promotion bêta du lot développé en dev de `0.61.0` à `0.61.1`, depuis la précédente bêta `0.60.0`. Le détail par version dev figure dans les entrées ci-dessous. Contenu : le premier lot des retours de la bêta `0.60.0` (milestone « Vue · Topic 2 ») — raccourcis de page, position de lecture restaurée au retour de page, retour explicite après l'envoi d'un message — puis la correction des trois défauts que ce dernier point a révélés aux testeurs.

Review de promotion : double relecture indépendante du diff `main...dev` — Sol (`gpt-5.6-sol`, xhigh) et Claude Fable 5.1. Findings traités avant merge : notes Play rectifiées (le parcours depuis la liste des drapeaux affiche un accusé court, pas le bandeau de progression) et pages publiques alignées sur la bêta. Findings fichés : [#1446](https://github.com/ForumHFR/redface2/issues/1446), [#1447](https://github.com/ForumHFR/redface2/issues/1447), [#1448](https://github.com/ForumHFR/redface2/issues/1448).

Limites connues : la position de lecture restaurée au retour de page ([#1300](https://github.com/ForumHFR/redface2/issues/1300)) ne concerne que les **sujets** — en message privé, une page précédente jamais ouverte atterrit toujours en haut ; les confirmations d'action sur un message (« publié », « publié page N », « supprimé ») ne sont pas encore uniformisées ([#1437](https://github.com/ForumHFR/redface2/issues/1437)) ; l'envoi d'un message privé n'affiche toujours aucun accusé ([#1438](https://github.com/ForumHFR/redface2/issues/1438)).

## `0.61.1` — `internal` (dev) — 2026-09-20

Retours de nicko sur le premier lot ([#1301](https://github.com/ForumHFR/redface2/issues/1301)).

### Écriture : confirmation d'envoi manquante ou dédoublée ([#1301](https://github.com/ForumHFR/redface2/issues/1301))

- **Répondre depuis la liste des drapeaux confirme enfin l'envoi** : « Poster un message » ouvre l'éditeur au-dessus de la liste, qui n'a aucune page de sujet à rafraîchir — on revenait donc à la liste sans le moindre signe que le message était parti. Un accusé « Message publié » s'affiche désormais sur la liste, sans rafraîchissement ni navigation, et passe devant un retour de retrait de drapeau encore à l'écran (retour de nicko sur le fil DEV, [#1301](https://github.com/ForumHFR/redface2/issues/1301)).
- **Plus de double confirmation quand le message atterrit sur une autre page** : « Message publié » puis « Message publié en page N » s'affichaient l'un après l'autre. Les deux passent maintenant par un seul coordinateur : l'offre « page N » remplace la confirmation au lieu de faire la queue derrière elle, et le saut « Y aller » ne ramène plus une confirmation générique (retour de nicko sur le fil DEV, [#1301](https://github.com/ForumHFR/redface2/issues/1301)).

---

## `0.61.0` — `internal` (dev) — 2026-09-20

Premier lot des retours de la bêta `0.60.0` (milestone « Vue · Topic 2 »).

### Lecture : sélecteur de page ([#1299](https://github.com/ForumHFR/redface2/issues/1299))

- **« Aller à une page » raccourcit vers les extrémités** : dans le sélecteur de page du sujet et de la conversation privée, les boutons Précédent / Suivant — redondants avec les flèches ‹ › de la barre du bas — laissent place à « Première page » et « Dernière page », désactivés quand on y est déjà. Le saut direct par numéro est inchangé, et l'écran d'erreur garde son pas de récupération page par page (retour de CAMPEDEL sur le fil bêta, [#1299](https://github.com/ForumHFR/redface2/issues/1299)).

### Écriture : retour explicite après l'envoi d'un message ([#1301](https://github.com/ForumHFR/redface2/issues/1301))

- **Envoyer un message ne ressemble plus à un bug** : la page du sujet rouvrait sur son contenu d'avant, sans le message et sans le moindre indicateur, puis se mettait à jour plusieurs secondes plus tard — le temps de l'aller-retour avec HFR. Une confirmation « Message publié » s'affiche désormais dès que HFR a accepté le message, accompagnée du bandeau de progression sous la barre du haut, jusqu'à l'arrivée du contenu à jour ; en cas d'échec du rafraîchissement, la confirmation laisse la place au message d'erreur. Le retour couvre aussi l'envoi qui déborde sur une page nouvellement créée (retour de tryptique sur le fil bêta, [#1301](https://github.com/ForumHFR/redface2/issues/1301)).

### Lecture : position restaurée au retour de page ([#1300](https://github.com/ForumHFR/redface2/issues/1300))

- **Le swipe vers la page précédente revient là où on l'avait laissée** : la position de lecture d'une page déjà ouverte est restaurée telle quelle, et une page jamais ouverte s'ouvre en bas — on revient en arrière pour lire la fin. Le garde-fou qui empêche d'enregistrer la position d'une page sous une autre restait fermé après un remontage de l'écran (rotation, retour depuis un autre écran) : plus aucune position n'était mémorisée et le retour ramenait une ancre périmée, souvent le point d'entrée dans le sujet. L'étape d'atterrissage est désormais un échange explicite entre le moteur de pagination et l'écran, ce qui permet à un écran remonté de retrouver son état sans rejouer de défilement (retour de garath_ sur le fil bêta, [#1300](https://github.com/ForumHFR/redface2/issues/1300)).

---

## `0.60.0` — `open` (bêta) — 2026-09-20

Promotion bêta du lot développé en dev de `0.59.0` à `0.59.8`, depuis la précédente bêta `0.58.0`. Le détail par version dev figure dans les entrées ci-dessous. Review de promotion : Claude Opus sur la PR [#1427](https://github.com/ForumHFR/redface2/pull/1427) (`1427-review-opus.md`, findings bloquants traités avant merge : contexte Activity conservé sous le champ, docs alignées ; points mineurs suivis dans [#1417](https://github.com/ForumHFR/redface2/issues/1417)), puis review de la PR de promotion en commentaire. Limites connues : la migration complète des ViewModels vers `TextFieldState` est reportée à [#1417](https://github.com/ForumHFR/redface2/issues/1417) ; en paysage avec le clavier ouvert, les contrôles restent accessibles dans leur zone défilante mais la hauteur du champ de saisie demeure contrainte.

### Éditeur : sélection et champ BTF2 ([#447](https://github.com/ForumHFR/redface2/issues/447), [#1404](https://github.com/ForumHFR/redface2/issues/1404), [#1420](https://github.com/ForumHFR/redface2/issues/1420), [#1415](https://github.com/ForumHFR/redface2/issues/1415), [#872](https://github.com/ForumHFR/redface2/issues/872))

- **La sélection reste pilotable au-delà de l'écran** : le champ BBCode à hauteur bornée défile désormais en interne, les poignées restent attachées au doigt et le label flotte au-dessus du contenu ([#447](https://github.com/ForumHFR/redface2/issues/447), [#1406](https://github.com/ForumHFR/redface2/issues/1406), [#872](https://github.com/ForumHFR/redface2/issues/872)).
- **Le curseur reste visible quand l'espace change** : ouverture du clavier, retour de l'aperçu, bannière ou citations gardent la ligne active à l'écran ; la réponse MP rejoint les autres éditeurs et réserve au moins 160 dp à la saisie quand la fenêtre le permet ([#447](https://github.com/ForumHFR/redface2/issues/447), [#872](https://github.com/ForumHFR/redface2/issues/872)).
- **Petit écran, clavier ouvert : le champ garde ses 160 dp et la bannière de brouillon ses boutons** — l'éditeur de post range son titre, sa barre d'outils et l'aperçu dans la zone défilante comme les autres éditeurs ; les bannières passent en tête ([#447](https://github.com/ForumHFR/redface2/issues/447)).
- **La sélection tactile est déterministe** : dans le champ BBCode, le double-tap sélectionne le mot (frontières ICU, plus de bloc multi-lignes sur les jetons à tirets) et le triple-tap la ligne ; l'élargissement automatique de la « sélection intelligente » Android est désactivé dans cet éditeur uniquement, la barre garde Couper/Copier/Coller/Tout sélectionner et les actions des autres applications ([#447](https://github.com/ForumHFR/redface2/issues/447)).
- **Android 10 : le clavier ne masque plus la saisie** : sous API 29, la fenêtre utilise `adjustResize` pour transmettre correctement l'inset IME à l'éditeur, sans modifier le comportement retenu à partir d'Android 11 ([#1404](https://github.com/ForumHFR/redface2/issues/1404)).
- **Un retour vide du sélecteur d'images est expliqué** : une bannière propose l'explorateur de fichiers ou un redémarrage, sans confondre annulation et échec du sélecteur ([#1420](https://github.com/ForumHFR/redface2/issues/1420)).
- **La restauration de brouillon attend une décision explicite** : l'offre reste proposée jusqu'à « Restaurer » ou « Ignorer », une version ignorée n'est pas proposée à nouveau, le corps en cache n'est jamais écrasé par un corps vide et « Restaurer » ajoute le brouillon au texte déjà saisi au lieu de le remplacer ([#1415](https://github.com/ForumHFR/redface2/issues/1415)).

### Vue Topic / MP : relâchement de sélection ([#1391](https://github.com/ForumHFR/redface2/issues/1391))

- **Un tap hors du texte relâche la sélection dans les sujets et les messages privés** : les conteneurs visibles ne sont recréés qu'après un geste de sélection plausible, sans perdre l'état des spoilers, citations repliées ou médias.

### Fiabilité : hotfix ICU [#1414](https://github.com/ForumHFR/redface2/issues/1414) (`0.59.4`), visionneuse [#1388](https://github.com/ForumHFR/redface2/issues/1388), journal upload [#1410](https://github.com/ForumHFR/redface2/issues/1410)

- **Le retour du sélecteur d'images ne plante plus sur Android** : la regex refusée par le moteur ICU est corrigée et un motif de caviardage invalide se replie désormais vers `<redacted>` au lieu de faire tomber l'application ([#1414](https://github.com/ForumHFR/redface2/issues/1414)).
- **La visionneuse respecte le mode immersif et ses propres contrôles** : à l'ouverture, barres d'actions et système sont visibles sans chevauchement ; un tap les masque ou les ramène ensemble, avec des icônes lisibles et une restauration fiable à la fermeture ([#1388](https://github.com/ForumHFR/redface2/issues/1388)).
- **Le journal Diagnostic couvre le chemin avant l'upload** : il consigne le contrat lancé, le retour brut du sélecteur et l'entrée dans l'envoi pour les quatre éditeurs, y compris un résultat vide, sans conserver chemin, URI complète ni identifiant ([#1410](https://github.com/ForumHFR/redface2/issues/1410)).

---

## `0.59.8` — `internal` (dev) — 2026-09-19

- **Le champ BBCode passe au `TextFieldState` moderne ([#447](https://github.com/ForumHFR/redface2/issues/447), [#872](https://github.com/ForumHFR/redface2/issues/872))** — les poignées de sélection et le curseur sont suivis nativement, sans recalage maison, tout en conservant le label flottant. L'écran de réponse MP rejoint la structure des autres éditeurs et la zone de saisie garde un minimum de 160 dp partout tant que la fenêtre le permet.
- **Sélection tactile déterministe dans le champ BBCode ([#447](https://github.com/ForumHFR/redface2/issues/447))** — le double-tap sélectionne le mot (frontières ICU : plus de bloc multi-lignes sur les jetons à tirets) et le triple-tap la ligne. L'élargissement automatique de la « sélection intelligente » Android est désactivé dans cet éditeur uniquement ; la barre garde Couper/Copier/Coller/Tout sélectionner et les actions des autres applications.

## `0.59.7` — `internal` (dev) — 2026-09-19

- **La sélection de texte reste pilotable au-delà de l'écran ([#447](https://github.com/ForumHFR/redface2/issues/447), [#1406](https://github.com/ForumHFR/redface2/issues/1406), [#275](https://github.com/ForumHFR/redface2/issues/275), [#410](https://github.com/ForumHFR/redface2/issues/410))** — les quatre éditeurs retrouvent un champ à hauteur bornée et son défilement interne : les poignées restent attachées au doigt quand la sélection dépasse l'écran. Un recalage bref du curseur après redimensionnement garde sa ligne visible à l'ouverture du clavier, au retour de l'aperçu et quand les bannières ou citations réduisent le champ. Le label redevient flottant au-dessus de la décoration, hors du contenu qui défile ; il n'est plus épinglé sur une ligne dédiée.

## `0.59.6` — `internal` (dev) — 2026-09-19

- **Un tap hors du texte relâche désormais la sélection dans les sujets et les messages privés ([#1391](https://github.com/ForumHFR/redface2/issues/1391))** — les conteneurs de sélection visibles ne sont recréés qu'après un appui long plausible, tandis que l'état interne des spoilers et médias est conservé.
- **La proposition de restauration d'un brouillon reste unique sans perdre les autosauvegardes ([#1415](https://github.com/ForumHFR/redface2/issues/1415))** — les préremplissages serveur n'empêchent plus la bannière, une recréation ne la duplique pas et une version plus récente redevient proposée après perte de l'état vivant.

---

## `0.59.5` — `internal` (dev) — 2026-09-19

- **Android 10 : le clavier ne masque plus la saisie ([#1404](https://github.com/ForumHFR/redface2/issues/1404))** — sous API 29, la fenêtre demande `adjustResize` afin que l'inset IME atteigne l'éditeur ; Android 11 et versions ultérieures conservent le comportement `adjustNothing` choisi pour éviter le double déplacement sur Samsung.
- **Une bannière explique désormais les retours vides du sélecteur d'images ([#1420](https://github.com/ForumHFR/redface2/issues/1420))** — les quatre éditeurs indiquent qu'aucune image n'a été reçue et proposent l'explorateur de fichiers ou un redémarrage, sans prétendre distinguer une annulation d'un échec du sélecteur.

---

## `0.59.4` — `internal` (dev) — 2026-09-16

Hotfix #988/#1402 : correction d'une regex du caviardage des diagnostics refusée par le moteur ICU d'Android (accolade non échappée) qui faisait planter l'app à chaque retour du sélecteur d'images depuis la 0.59.3 ; une regex du rédacteur qui refuse de compiler ne fait plus planter l'app (repli fail-closed sur `<redacted>`) ; garde de syntaxe en test.

---

## `0.59.3` — `internal` (dev) — 2026-09-15

Diagnostic du chemin de sélection d'images avant tout upload ([#988](https://github.com/ForumHFR/redface2/issues/988), contrat de sélecteur [#1128](https://github.com/ForumHFR/redface2/issues/1128)).

### Diagnostic

- **Le journal distingue désormais lancement, retour du sélecteur et entrée dans l'upload** — pour chacun des quatre éditeurs (réponse/édition de post, sujet, réponse MP et nouveau MP), le tag `ImagePicker` consigne le mode utilisateur et le contrat Activity Result effectivement lancé, puis chaque retour brut avant filtrage — y compris `count=0` — avec le nombre d'URI et au plus cinq sources distinctes, enfin l'entrée de `onImagesPicked` avec son compte après le plafond propre au contrat. `count=0` signifie seulement que le callback n'a fourni aucune URI : celui-ci ne transporte pas le code résultat permettant de distinguer une annulation volontaire d'un échec du sélecteur. Aucun chemin, nom de fichier local, URI complète, paramètre de requête ou fragment n'est écrit ; les autorités hors liste blanche caviardées par `DiagnosticRedactor` ne sont jamais conservées. L'absence de ligne `UploadReader` ou hébergeur n'exclut pas une garde silencieuse dans le handler, d'où la trace ajoutée dès son entrée. Cette instrumentation cible le trou observé dans la trace de tomtomtls, où deux tentatives montrent le formulaire de réponse mais aucune ligne d'upload ([#988](https://github.com/ForumHFR/redface2/issues/988)). **Aucun correctif fonctionnel dans cette version.**

---

## `0.59.2` — `internal` (dev) — 2026-09-15

Hotfix rédaction après le retour de Dintr-un lemn sur la v335 ([#447](https://github.com/ForumHFR/redface2/issues/447)).

### Corrigé

- **Retrait du suivi qui perturbait le glissement des poignées de sélection ([#447](https://github.com/ForumHFR/redface2/issues/447), retour Dintr-un lemn)** — le suivi ajouté en 0.59.1 déplaçait le conteneur externe pendant le glissement. Or le gestionnaire legacy de `BasicTextField(TextFieldValue)` conserve l'origine du geste dans le repère du texte : quand l'ancêtre défile, ce repère s'éloigne du doigt et la poignée devient erratique. Le hotfix retire donc le suivi des sélections étendues, son choix du bord déplacé, sa ligne d'avance et son attente d'une frame de rendu. Le suivi du **curseur réduit** est conservé pendant la frappe, les insertions et les relayouts liés à l'IME ([#449](https://github.com/ForumHFR/redface2/issues/449), [#880](https://github.com/ForumHFR/redface2/issues/880)). Résidu assumé : pour étendre une sélection au-delà du viewport, il faut relâcher la poignée puis faire défiler manuellement ; la poignée d'un caret réduit garde le comportement de la 0.59.0. La solution durable reste [#1406](https://github.com/ForumHFR/redface2/issues/1406) : scroller interne entre la decoration box et l'inner field, ou migration vers `BasicTextField(TextFieldState)`.

---

## `0.59.1` — `internal` (dev) — 2026-09-15

Rédaction : l'affichage suit le bord de la sélection que l'on déplace ([#447](https://github.com/ForumHFR/redface2/issues/447), doublon [#1263](https://github.com/ForumHFR/redface2/issues/1263)).

### Corrigé

- **L'affichage suit la sélection que l'on étend ([#447](https://github.com/ForumHFR/redface2/issues/447) point 2, [#1263](https://github.com/ForumHFR/redface2/issues/1263))** — le champ ne révélait que la fin de la sélection, or c'est le seul bord qui ne bouge PAS quand on tire la poignée du haut : la vue restait immobile pendant que la sélection grandissait hors écran (« on ne voit pas ce qu'on sélectionne », signalé par tinc, Dintr-un lemn et nicko, vidéos sur builds v125 et 301). L'éditeur suit désormais le bord réellement déplacé, dans le sens où il se déplace, avec une ligne d'avance pour voir où l'on va ; une sélection créée d'un coup (appui long sur un mot, tout sélectionner, insertion depuis la barre d'outils) révèle sa fin sans dépasser. Le suivi attend une image avant de choisir sa cible : une rafale de sélections pendant un glissement ne provoque plus qu'un défilement, vers l'état sur lequel l'image s'est arrêtée. Les trois éditeurs (message, sujet, MP) en bénéficient par le contrat commun `BbcodeTextField`.
- **Non couvert** : le défilement CONTINU pendant qu'on maintient une poignée contre le bord de l'écran. C'est une limitation du **contrat actuel** (champ `BasicTextField(TextFieldValue)` en scroll externe), pas de la plateforme : les poignées sont dessinées dans leur propre fenêtre `Popup` et le gestionnaire de sélection de Compose (`TextFieldSelectionManager`, constat de lecture du bytecode de foundation 1.11.2) ne porte aucun code de défilement — il cumule des deltas de pointeur bruts sur une origine capturée dans le repère du texte, si bien que faire défiler un conteneur parent désynchronise le glissement au lieu d'étendre la sélection. Deux voies de sortie, toutes deux rendant un défilement interne au champ (ce que #422/#434 avaient retiré) : un scroller entre la decoration box et l'inner text field, ou la migration vers `BasicTextField(TextFieldState)`. Chantier distinct, suivi par [#1406](https://github.com/ForumHFR/redface2/issues/1406).

---

## `0.59.0` — `internal` (dev) — 2026-09-14

Visionneuse : les barres système suivent la barre d'actions, bornées par le réglage immersif ([#1388](https://github.com/ForumHFR/redface2/issues/1388)). Premier lot dev après la promotion bêta `0.58.0`.

### Corrigé

- **La visionneuse n'impose plus le plein écran ([#1388](https://github.com/ForumHFR/redface2/issues/1388))** — elle masquait les deux barres système à l'ouverture, sans regarder le réglage « mode immersif » (#518) ni la barre d'actions qu'un tap fait apparaître/disparaître depuis #1308. Désormais une policy pure `appSystemBars(immersive, navBarRevealed, viewerActive, chromeVisible, darkTheme)`, appliquée par un écrivain unique au niveau du shell, décide : la barre d'état suit la barre d'actions, la barre de navigation Android la suit aussi mais reste masquée en permanence si le mode immersif est actif (arbitrage : cohérence avec le reste de l'app). Modèle Google Photos : à l'ouverture tout est visible, un tap fait tout disparaître ensemble, un second tap ramène tout. Signalé par nicko (×3) et thibw (×2).
- **Plus de chevauchement entre la barre d'actions de la visionneuse et la barre Android (#1388)** — corrigé par construction : tant que rien n'est masqué, les barres système sont « réelles », Android dépêche leurs insets et la barre d'actions se pose au-dessus. Le mode transitoire (`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`), qui ne dépêche aucun inset, n'est plus armé qu'en plein écran explicitement demandé.
- **L'état des barres ne saute plus au retour d'un partage (#1388)** — le shell réappliquait son propre réglage à chaque `ON_RESUME`, y compris par-dessus une visionneuse ouverte (retour du partage, du navigateur ou du sélecteur de sauvegarde). Il n'y a désormais qu'un **seul** écrivain de la fenêtre, le shell : la visionneuse publie une intention, le shell recalcule et applique. Un panneau ou une route modale ouverts par-dessus la visionneuse, un retour prédictif ou une rotation ne peuvent donc plus lui reprendre la main.
- **Heure et icônes système lisibles dans la visionneuse en thème clair ([#1388](https://github.com/ForumHFR/redface2/issues/1388))** — la visionneuse dessine un fond noir, et le shell forçait des icônes système sombres dès que le thème de l'app était clair : maintenant que les barres restent visibles à l'ouverture, l'heure, les icônes d'état et les glyphes de navigation devenaient noirs sur noir. Le contraste des icônes est devenu une sortie de la même policy — icônes claires tant que la visionneuse est là, contraste du thème partout ailleurs — écrite par le même écrivain unique, et recalculée (pas restaurée) à la fermeture.
- **Restauration fiable à la fermeture de la visionneuse (#1388)** — il n'y a plus d'instantané des barres à restaurer (l'ancien repli « les deux barres étaient visibles » rallumait la barre de navigation d'un utilisateur en mode immersif) : à la disparition réelle de la visionneuse, le shell recalcule son état depuis les faits **courants** et écrit en dernier. Le mode immersif masque la barre de navigation sans exception tant que la visionneuse est ouverte : la révélation au défilement appartient aux écrans de lecture, qui la re-signalent d'eux-mêmes après la fermeture.

---

## `0.58.0` — `open` (bêta) — 2026-09-13

Promotion bêta du lot développé en dev de `0.56.0` à `0.57.7`, depuis la précédente bêta `0.55.0`. Le détail par version dev figure dans les entrées ci-dessous. Review de promotion : Opus 5 (deux passes), Sol 5.6 (review puis challenge) et Fable 5.1 sur la PR [#1366](https://github.com/ForumHFR/redface2/pull/1366) ; les réserves convergentes (rédaction du journal Diagnostic, mécanique de promotion, pages publiques) sont levées par la `0.57.7` et par cette entrée. Restent ouvertes pour les retours des testeurs : [#988](https://github.com/ForumHFR/redface2/issues/988) (photos refusées à l'envoi), [#1128](https://github.com/ForumHFR/redface2/issues/1128) (sélecteur d'images), [#1343](https://github.com/ForumHFR/redface2/issues/1343) (recette QHD+).

### Images : taille et rendu (chapeau [#1334](https://github.com/ForumHFR/redface2/issues/1334) — [#1343](https://github.com/ForumHFR/redface2/issues/1343), [#1335](https://github.com/ForumHFR/redface2/issues/1335), [#1336](https://github.com/ForumHFR/redface2/issues/1336), [#1337](https://github.com/ForumHFR/redface2/issues/1337), [#1338](https://github.com/ForumHFR/redface2/issues/1338), [#1339](https://github.com/ForumHFR/redface2/issues/1339), [#1340](https://github.com/ForumHFR/redface2/issues/1340), [#1341](https://github.com/ForumHFR/redface2/issues/1341), [#1342](https://github.com/ForumHFR/redface2/issues/1342), [#1344](https://github.com/ForumHFR/redface2/issues/1344), [#1369](https://github.com/ForumHFR/redface2/issues/1369))

- **Images plus larges** : une image plus petite que la colonne est agrandie jusqu'à `min(densité, 3)`, comme un navigateur ou Redface 1, au lieu de rester à ses pixels natifs (une photo de 820 px passe de 85 % à 95 % de la colonne à densité 3) ; caps de largeur et de hauteur inchangés, smileys et cc-images intouchés. **Retiré** : le profil d'agrandissement des GIF (S/M/L) de Réglages → Affichage, absorbé par ce plafond ; la préférence enregistrée est ignorée.
- **Un seul décodage par image à froid, géométrie stable** : la cible de décodage est figée à sa première résolution ; sans géométrie connue, le painter attend la sonde d'en-tête (budget de 30 s, hors terminaison ; un hôte trop lent bascule sur le slot d'erreur) puis décode une seule fois. La géométrie mesurée vit pour la durée du process : plus de saut tardif ni de re-sonde après éviction du cache. Le type MIME n'est plus déduit de l'URL (GIF sans extension).
- **Échec de chargement partagé par URL** : image évincée ou hôte hors ligne → chaque occurrence affiche « Image indisponible » avec « Réessayer » au lieu d'un cadre vide ; icône « image cassée » aussi sur le slot bloc.
- **Retouches de rendu** : une cc-image isolée reste inline ; plus de ligne vide autour d'une image bloc quand les sauts de ligne sont imbriqués dans un style ; une image inline ne dépasse plus sa boîte d'un pixel ; plancher 1 sp du slot froid inline ; arrondis des caps bloc fractionnaires jusqu'au calcul final.
- **Accessibilité** : les emplacements d'image en chargement annoncent l'alt, le rôle Image et l'état « Chargement » ; une occurrence détachée ou périmée cesse de l'annoncer.

### Images : réseau ([#1350](https://github.com/ForumHFR/redface2/issues/1350), [#972](https://github.com/ForumHFR/redface2/issues/972), [#1359](https://github.com/ForumHFR/redface2/issues/1359), [#1367](https://github.com/ForumHFR/redface2/issues/1367), [#1368](https://github.com/ForumHFR/redface2/issues/1368))

- **Les images reho.st reviennent** : l'app envoie le `Referer` hardware.fr exigé par reho.st, pour cet hôte seulement ; les `http://reho.st` sont chargées en https (même image, URL d'origine intacte dans le post et la visionneuse), à l'affichage comme à « Enregistrer l'image ».
- **Les images `http://` des anciens posts s'affichent** (pages perso free.fr, chez-alice…) : l'application autorise le trafic en clair pour le chargement des images. Mesure avant code : 10 % des images http des vieux posts vivantes en http seulement, 85 % mortes. Garde-fous : les images passent par un client HTTP dédié, sans cookies, seul à suivre les redirections `https → http` ; les échanges avec HFR (session, écriture, envoi de fichiers, lectures anonymes) restent en https et refusent ces redirections, garde prouvée par un test de comportement. La permission cleartext est déclarée pour l'application entière (Android ne permet pas de la restreindre à un client) ; côté code, seul le chemin image l'emprunte.

### Upload d'images ([#1128](https://github.com/ForumHFR/redface2/issues/1128), [#988](https://github.com/ForumHFR/redface2/issues/988))

- **Réglages → Édition et publication → « Sélecteur d'images »** : sélecteur de photos Android (défaut, inchangé), sélecteur de photos avec « Parcourir » (à l'essai : selon le constructeur, une galerie ou un choix d'applications peut s'ouvrir à la place) ou explorateur de fichiers comme Redface 1 (il voit aussi les photos que le sélecteur de photos n'a pas encore remontées, vu sur Pixel). Sélection multiple plafonnée à 10 dans les trois modes.
- **Journal Diagnostic de l'upload** (Réglages → Maintenance → Diagnostic) : chaque envoi vers l'hébergeur y écrit ses faits (origine du fichier sans identifiant, type MIME, taille annoncée et lue, code et durée de la réponse, exception éventuelle), sans changement des messages affichés ni du comportement d'envoi. Le journal est rédigé avant écriture (URL, URI, chemins, longues suites de chiffres et champs identifiants masqués) et peut être copié sur le forum tel quel ; il vit en mémoire seule : reproduire l'échec, puis « Copier » avant de quitter l'app.

### Infra ([#1376](https://github.com/ForumHFR/redface2/issues/1376))

- Test `RedfaceApplicationImageLoaderTest` rendu déterministe : le disk cache par défaut de Coil est partagé entre les JVM de test, la requête du test ignore désormais les caches.

---

## `0.57.7` — `internal` (dev) — 2026-09-13

Rédaction du journal Diagnostic de l'upload (#988, PR #1384) — suite du challenge de promotion.

### Corrigé

- **Le journal Diagnostic de l'upload ne contient plus rien d'identifiant (#988)** — la 0.57.6 journalisait l'identifiant diberie de l'image envoyée (dont l'URL publique se déduit), les corps de réponse bruts des hébergeurs et les messages d'exception tels quels. Désormais : URL, URI `content://`, chemins, longues suites de chiffres et champs JSON identifiants sont masqués avant écriture, avec repli « tout masqué » en cas de doute ; le succès n'indique plus que la présence d'un identifiant. Le journal peut être copié sur le forum tel quel. Aucun changement pour l'utilisateur en dehors du contenu du journal.

---

## `0.57.6` — `internal` (dev) — 2026-09-13

Instrumentation diagnostique de l'upload d'images (#988, PR #1377) et correctif d'un test instable (PR #1375).

### Ajouté

- **Journal Diagnostic de l'upload d'images (#988)** — chaque envoi vers l'hébergeur écrit ses faits dans Réglages → Maintenance → Diagnostic : origine du fichier (schéma et autorité du `content://`, jamais l'identifiant), type MIME renvoyé par le système ou repli `image/*`, extension, taille annoncée et taille lue, puis nom et type envoyés, code et type de la réponse, durée, début du corps en cas d'échec ; en cas d'exception, sa classe, son message et sa cause. Aucun changement des messages affichés ni du comportement d'envoi : on mesure avant de corriger. Pour aider : reproduire l'échec, puis ouvrir Diagnostic et « Copier » avant de quitter l'app (journal en mémoire seule).

### Corrigé

- **Test instable `RedfaceApplicationImageLoaderTest` (#1367, #1376)** — le disk cache par défaut de Coil est partagé entre les JVM de test ; la requête du test ignore désormais les caches.

---

## `0.57.5` — `internal` (dev) — 2026-09-13

Lot F de l'audit du contrat de rendu des images (chapeau #1334, PR #1372) — correctifs issus de la review de la PR de promotion #1366, amendement v1.6-13 (PR #1371).

### Corrigé

- **Le clair n'est plus accessible aux lectures HFR anonymes (#1367)** — le chargement des images passe par un client HTTP dédié, sans cookies, seul à suivre les redirections `https → http` ; le client HFR anonyme (pages lues sans session, API REST) refuse désormais ces redirections comme les clients authentifié, mutation et upload. Garde prouvée par un test de comportement (serveur TLS répondant `302` vers `http://`, aucun client HFR ne suit) et non plus par la seule lecture du drapeau ; vérification live : aucun endpoint HFR ne redirige vers http. Précision sur la note de la 0.57.4 : la permission cleartext est déclarée pour l'application entière (Android ne permet pas de la restreindre à un client) ; côté code, seul le chemin image l'emprunte.
- **« Enregistrer l'image » sur reho.st retrouve le cache et passe en https (#1368)** — la bascule `http://reho.st → https` quitte la chaîne Coil pour le client image lui-même : affichage et enregistrement partagent la même requête, la même clé de cache disque et le même transfert chiffré ; la règle d'hôte (reho.st et sous-domaines stricts) est la même que celle du Referer.
- **Trois retouches du rendu (#1369)** — politique de cache disque de retour dans les clés de mémoïsation de la requête du bloc image ; plancher 1 sp du slot froid inline (plus de placeholder de largeur nulle) ; une occurrence détachée ou périmée cesse d'annoncer « Chargement » au lecteur d'écran.

---

## `0.57.4` — `internal` (dev) — 2026-09-13

Lot E de l'audit du contrat de rendu des images (chapeau #1334, PR #1363) — amendement v1.6-12 (PR #1361), demande de XaTriX : « lire les images http ».

### Corrigé

- **Les images `http://` des anciens posts s'affichent (#1359, #972)** — l'application autorise le trafic en clair pour le chargement des images (configuration de sécurité réseau) : les hébergeurs encore vivants en http seulement (pages perso free.fr, chez-alice…) sont enfin rendus au lieu du slot « Image indisponible ». Mesure avant code : 10 % des images http des vieux posts étaient vivantes en http seulement, 85 % mortes. Garde-fous : les échanges avec HFR (session, écriture, envoi de fichiers) restent en https par construction et ne suivent aucune redirection vers http ; seul le client image anonyme, sans cookies, utilise le clair *(rectifié en 0.57.5 : la permission est déclarée pour l'application entière ; côté code, seul le chemin image l'emprunte)*. La bascule `http://reho.st` → https du lot D est conservée.

---

## `0.57.3` — `internal` (dev) — 2026-09-13

Lot B de l'audit du contrat de rendu des images (chapeau #1334, PR #1360) — implémentation de l'amendement v1.6-10 (PR #1353) ; contrat v1.6-12 (images http, PR #1361) publié, code au lot E.

### Corrigé

- **Deux décodages painter par image à froid (#1338)** — la cible de décodage est figée à sa première résolution : géométrie connue → painter immédiat ; sinon le painter attend la fin de la sonde d'en-tête (budget de 30 s, hors terminaison) puis décode une seule fois à une cible rectangulaire figée. Une géométrie tardive ajuste la boîte, jamais la requête. En MP, plus de sonde d'en-tête : un seul transfert, un seul décodage.
- **Verrou géométrique porté par un cache évictable (#1339)** — la géométrie d'une image de contenu vit désormais dans le registre des tentatives pour toute la durée du process : une éviction du cache ne peut plus re-sonder ni re-corriger une image visible. Les smileys gardent leur mémo.
- **GIF sans extension et métadonnées (#1344)** — le type MIME n'est plus jamais déduit de l'URL ni corrigé après coup : il n'est complété que par une sonde fiable de la génération courante, un type connu est immuable, les résultats périmés sont ignorés ; le type ne dimensionne plus rien.

---

## `0.57.2` — `internal` (dev) — 2026-09-13

Lots C et D de l'audit du contrat de rendu des images (chapeau #1334, PR #1354 et #1356) ; contrat amendé v1.6-10 (PR #1353, lot B à venir) et v1.6-11 (PR #1355).

### Corrigé

- **Aucune image reho.st ne s'affichait (#1350)** — reho.st exige un `Referer` hardware.fr : l'app l'envoie désormais, pour cet hôte seulement. **Images `http://reho.st` (#972)** — chargées en https (même image), l'URL d'origine restant intacte dans le post et la visionneuse ; les autres hôtes `http://` restent bloqués par Android.
- **Ligne vide avant ou après une image bloc quand les sauts de ligne sont imbriqués dans un style (#1341)** — les séparateurs au bord d'un bloc sont consommés même à l'intérieur d'un gras, d'un italique, d'une couleur ou d'un lien ; les styles et les cibles de lien sont conservés.
- **Image inline pouvant dépasser sa boîte d'un pixel (#1340)** — la largeur du bitmap et le padding sont convertis en sp en une seule opération ; sur le chemin de secours sans dimensions connues, un petit painter n'est plus agrandi par l'emplacement froid.
- **Couverture de la matrice d'invariants (#1342, E10)** — correspondance des tests promis établie ; deux trous fermés : boîte d'un GIF invariante arrêt/animation, activation lecteur d'écran d'une image inline liée.

---

## `0.57.1` — `internal` (dev) — 2026-09-12

Lot A de l'audit du contrat de rendu des images (chapeau #1334, PR #1351) : cinq écarts corrigés, sans changement de géométrie hors arrondis sub-pixel.

### Corrigé

- **Image évincée ou hôte hors ligne après un premier succès (#1335)** — l'échec du painter est désormais partagé par URL : chaque occurrence affiche le slot « Image indisponible » avec son « Réessayer » au lieu d'un cadre vide sans glyphe ni action. Un nouvel essai manuel rouvre une génération ; la géométrie mesurée et la sonde survivent.
- **cc-image isolée promue en bloc (#1336)** — une image portant le marqueur `hfr-cc-image=true` reste inline même seule dans son paragraphe, sa citation ou son spoiler (parser) ; les anciens contenus persistés avec un bloc cc sont reroutés vers le rendu inline sans sonde.
- **Accessibilité des slots en chargement (#1337)** — les emplacements d'image bloc et inline en attente annoncent l'alt, le rôle Image et l'état « Chargement » jusqu'au résultat, sans action fantôme.
- **Smiley builtin partageant l'URL d'une image de contenu (#1342, E8)** — le smiley garde sa taille pré-semée.
- **Arrondis des caps bloc (#1342, E9)** — les plafonds restent fractionnaires jusqu'au calcul final (plancher 400 dp et fraction 0,70 en Float) ; le slot inline froid respecte la largeur disponible padding déduit.

### Modifié

- Slot d'erreur d'une image bloc : icône « image cassée » au-dessus du libellé, comme le slot inline.

---

## `0.57.0` — `internal` (dev) — 2026-09-12

Audit du contrat de rendu des images (v1.5) et protocole des 5 liens de tinc sur S10e (fil DEV) : les « images pas assez larges » viennent de la règle no-upscale en pixels physiques, pas d'un bug. Décision XaTriX : option A, contrat v1.6-1 ([#1343](https://github.com/ForumHFR/redface2/issues/1343), chapeau [#1334](https://github.com/ForumHFR/redface2/issues/1334)), plan challengé par Astra. Code Astra sous gate Fable, validation CI locale déportée sur la box de build ; PR [#1346](https://github.com/ForumHFR/redface2/pull/1346).

### Modifié

- **Images de contenu (bloc et inline) : plafond d'agrandissement par densité** — une image plus petite que la colonne peut désormais être agrandie jusqu'à `min(densité, 3)` (contrat v1.6-1, `max(1, min(densité, 3))`), comme un navigateur ou Redface 1, au lieu de rester à ses pixels natifs. Une photo de 820 px passe de 85 % à 95 % de la colonne sur un écran de densité 3, de 63 % à 95 % en QHD+. Caps de largeur (réglage 90/95/99/100 %) et de hauteur inchangés, décodage au natif inchangé, smileys et cc-images intouchés.

### Retiré

- **Réglages → Affichage → profil d'agrandissement des GIF (S/M/L)** — absorbé par le plafond par densité (S = M = L dès densité 2,5). La préférence enregistrée est ignorée, sans migration.

---

## `0.56.1` — `internal` (dev) — 2026-09-12

Retour antiseptiqueIncolore (fil DEV, MetaPurge montre « Parcourir » sur le même sélecteur), vérification Sol, décision XaTriX. Code Astra sous gate Fable, validation locale = commande CI ; PR [#1332](https://github.com/ForumHFR/redface2/pull/1332) ([#1128](https://github.com/ForumHFR/redface2/issues/1128)).

### Ajouté

- **Réglages → Édition et publication → « Sélecteur d'images »** — troisième valeur à l'essai, **« Sélecteur de photos avec Parcourir »** : le même sélecteur de photos Android, ouvert par le mécanisme d'import `ACTION_GET_CONTENT`, ce qui fait apparaître le menu ⋮ → « Parcourir » vers l'explorateur (c'est ce que fait MetaPurge). Le défaut reste « Sélecteur de photos ». Selon le constructeur, une galerie ou un choix d'applications peut s'ouvrir à la place : retours multi-appareils attendus avant d'en faire le défaut. Sélection multiple plafonnée à 10 dans les trois modes.

---

## `0.56.0` — `internal` (dev) — 2026-09-12

Retours thom@s, tomtomtls et antiseptiqueIncolore (Pixel), décision XaTriX. Code Astra sous gate Fable, validation locale = commande CI ; PR [#1329](https://github.com/ForumHFR/redface2/pull/1329) ([#1128](https://github.com/ForumHFR/redface2/issues/1128)).

### Ajouté

- **Réglages → Édition et publication → « Sélecteur d'images »** — choix entre le sélecteur de photos Android (défaut, inchangé) et l'explorateur de fichiers (comme Redface 1) pour l'upload d'images dans les quatre éditeurs (réponse, nouveau sujet, réponse MP, nouveau MP). L'explorateur lit le disque directement : il voit aussi les photos que le sélecteur de photos n'a pas encore remontées (base du picker en retard sur la galerie, vu sur Pixel). Sélection multiple plafonnée à 10 dans les deux modes. L'entrée « Parcourir » du sélecteur n'est pas activable par l'application : Android ne l'affiche qu'aux lancements par `ACTION_GET_CONTENT`.

---

## `0.55.0` — `open` (bêta) — 2026-09-07

Promotion bêta du lot développé en dev de `0.54.0` à `0.54.14` (plus le correctif [#1319](https://github.com/ForumHFR/redface2/issues/1319)), depuis la précédente bêta `0.53.6`. Le détail par version dev figure dans les entrées ci-dessous. Les issues du lot restent ouvertes jusqu'à validation par les retours des testeurs. Review de promotion : Astra, Opus 5 et Fable 5.1 sur la PR [#1317](https://github.com/ForumHFR/redface2/pull/1317).

### Images ([#182](https://github.com/ForumHFR/redface2/issues/182), [#985](https://github.com/ForumHFR/redface2/issues/985), [#1279](https://github.com/ForumHFR/redface2/issues/1279), [#1308](https://github.com/ForumHFR/redface2/issues/1308))

- Visionneuse plein écran : un tap sur une image de post ouvre un fond noir avec pincement, déplacement, double tap 2×, partage, ouverture externe et Retour. Un tap simple masque et ramène la barre d'actions (plein écran) ; barre du bas à la bonne hauteur, croix de fermeture à droite. Les miniatures liées à une grande image ouvrent la grande image. Coins des images réglables (Arrondis, Légers, Carrés). Sélection de texte en zoom corrigée.

### Modération ([#293](https://github.com/ForumHFR/redface2/issues/293), [#294](https://github.com/ForumHFR/redface2/issues/294))

- « Alerter un post » dans le menu de post, fidèle à la page modo.php de HFR (motif, alerte existante, alerte traitée). Un lien d'alerte tapé dans un message ouvre une feuille sur place sans déplacer le drapeau HFR. « Mes sanctions » dans Réglages → Compte → Compte HFR : historique des sanctions du compte avec badge « En cours ».

### Forum et drapeaux ([#1025](https://github.com/ForumHFR/redface2/issues/1025), [#1303](https://github.com/ForumHFR/redface2/issues/1303), [#1319](https://github.com/ForumHFR/redface2/issues/1319))

- Vue catégorie : deux commandes de repli (sous-catégories, filtre et recherche ; sujets épinglés), mémorisées. Badge « +N » des drapeaux iso userscripts web : pages restantes après celle que le tap ouvre. Super favoris rangés par compte HFR ; la migration des anciennes épingles n'atterrit plus sur le compte anonyme.

### Sujets et affichage ([#326](https://github.com/ForumHFR/redface2/issues/326), [#340](https://github.com/ForumHFR/redface2/issues/340), [#1296](https://github.com/ForumHFR/redface2/issues/1296), [#1297](https://github.com/ForumHFR/redface2/issues/1297))

- Icône de l'application au choix (Classique, Redface 1 avec le vrai fond d'origine) ; la mise à jour du lanceur peut prendre quelques secondes et les raccourcis épinglés d'une ancienne icône peuvent rester orphelins. Ton du message affiché sur la ligne de date. Sondage déplié après le vote. Liseré des cartes sur fond « Blanc ». Citations tronquées proprement (URL, smileys, balises), citation rapide en double corrigée, atterrissage sur le message visé plus robuste, pile de navigation dédoublonnée, couleur au démarrage fiabilisée.

### Infra ([#650](https://github.com/ForumHFR/redface2/issues/650), [#1307](https://github.com/ForumHFR/redface2/issues/1307))

- CI allégée sur les PR documentation — **requalifié le 08/09** : le filtre livré par #1267 était sans effet (quantificateur `some` de dorny/paths-filter, négations ignorées), la matrice tournait toujours ; corrigé sur `dev` par #1326 ([#650](https://github.com/ForumHFR/redface2/issues/650)), effectif à partir de la release dev suivante. Test DataStore instable rendu déterministe.

---

## `0.54.14` — `internal` (dev) — 2026-09-07

Retours tinc et styx42, décisions XaTriX. Code Astra sous gate Fable, build socadisc ; PRs [#1314](https://github.com/ForumHFR/redface2/pull/1314) ([#1296](https://github.com/ForumHFR/redface2/issues/1296)), [#1315](https://github.com/ForumHFR/redface2/pull/1315) ([#1025](https://github.com/ForumHFR/redface2/issues/1025)), [#1313](https://github.com/ForumHFR/redface2/pull/1313) ([#1307](https://github.com/ForumHFR/redface2/issues/1307)).

### Modifié

- **Drapeaux, badge « +N »** — compte désormais les pages restantes après celle que le tap ouvre, comme les userscripts web : dernier lu en bas de la page 59/60 → pas de badge ; en milieu de page 59 → « +1 ». La tonalité du badge suit.

### Corrigé

- **Sondages** — avec « replier les sondages sauf non répondus », le sondage reste déplié après le vote tant qu'on reste sur la page (résultat visible) ; il se replie au changement de page, à la sortie du sujet ou au rafraîchissement explicite. Le repli manuel garde la priorité.
- **Tests** — test DataStore des replis de catégorie rendu déterministe (instable en CI).

---

## `0.54.13` — `internal` (dev) — 2026-09-07

Suite de la visionneuse (XaTriX) et retour d'antiseptiqueIncolore sur le fond blanc. Code Astra sous gate Fable, preuves émulateur socadisc ; PRs [#1310](https://github.com/ForumHFR/redface2/pull/1310) ([#1308](https://github.com/ForumHFR/redface2/issues/1308)) et [#1311](https://github.com/ForumHFR/redface2/pull/1311) ([#1297](https://github.com/ForumHFR/redface2/issues/1297)).

### Ajouté

- **Visionneuse d'images** — un tap simple sur l'image masque la barre d'actions du bas (mode plein écran), le tap suivant la ramène ; double tap, pincement et défilement inchangés. La barre est visible par défaut à chaque image. Action TalkBack « Afficher / Masquer les actions ». Connu : un balayage vertical que l'image ne peut pas consommer est traité comme un tap ([#1309](https://github.com/ForumHFR/redface2/issues/1309)).

### Modifié

- **Thème, fond clair « Blanc »** — les cartes de post et les cadres de citation reçoivent un liseré de 1 dp pour se détacher du blanc pur ; les bordures de sélection et de modération gardent la priorité. Autres tons et thème sombre inchangés.

---

## `0.54.12` — `internal` (dev) — 2026-09-06

Deux retours de XaTriX : la visionneuse d'images et la place perdue en haut de la vue catégorie. Code Astra sous gate Fable, preuves émulateur socadisc ; PRs [#1304](https://github.com/ForumHFR/redface2/pull/1304) et [#1305](https://github.com/ForumHFR/redface2/pull/1305) ([#1303](https://github.com/ForumHFR/redface2/issues/1303)).

### Ajouté

- **Forum → catégorie** — deux commandes de repli : un chevron sur la ligne du nom de catégorie replie sous-catégories, filtre drapeaux et recherche (une loupe reste disponible, un rappel « Sous-cat · Filtre » réapparaît si quelque chose est actif) ; un en-tête « Épinglés (N) » / « N épinglés masqués » replie les sujets épinglés. Les deux états sont mémorisés. L'en-tête remplace le séparateur « Autres sujets ».

### Corrigé

- **Visionneuse d'images** — la barre translucide du bas réservait l'encoche haute de l'écran après masquage des barres système, d'où une hauteur doublée (104 dp au lieu de 56) ; elle ne réserve plus que le bas et les côtés. La croix de fermeture passe tout à droite dans un cercle translucide, séparée des quatre autres actions.

---

## `0.54.11` — `internal` (dev) — 2026-09-06

Raccords de l'écran « Mes sanctions » avec le reste des Réglages ([#294](https://github.com/ForumHFR/redface2/issues/294)), après une revue de cohérence UI demandée par XaTriX. Code Astra sous gate Fable, build socadisc ; PR [#1294](https://github.com/ForumHFR/redface2/pull/1294).

### Modifié

- **Réglages → Compte** — « Mes sanctions » passe en tête de la section Compte HFR ; le réglage à venir (avatars, signatures, messages par page) et sa note sont regroupés dans une sous-section « Réglages du profil HFR », la note ne parle plus d'editprofil.php.
- **Menu compte** — présent dans la barre supérieure de « Mes sanctions » et de « Mes images », comme sur les autres sous-pages.
- **Mes sanctions** — messages d'erreur réseau/serveur identiques au reste de l'app ; titres de sanction annoncés comme en-têtes par les lecteurs d'écran, cartes regroupées, chargement nommé ; états « Connexion requise » et vide alignés sur Mes images.

---

## `0.54.10` — `internal` (dev) — 2026-09-06

Feuilles d'alerte modération : affichage seulement une fois chargées ([#1287](https://github.com/ForumHFR/redface2/issues/1287), retour XaTriX sur la 0.54.9). Diagnostic et conception Astra (avis lecture seule), implémentation Astra sous gate Fable, build socadisc ; PR [#1292](https://github.com/ForumHFR/redface2/pull/1292).

### Modifié

- **Feuilles « Alerte modération »** (lien et menu « Alerter ») — elles n'apparaissent plus pendant le chargement : une fine barre de progression en haut de l'écran signale la lecture, puis la feuille s'ouvre directement à sa hauteur finale, sans mouvement. Retour annule la lecture. Réessayer et un changement de compte gardent la feuille ouverte. Le champ « raison » ne prend le focus qu'une fois la feuille développée, le clavier ne la déplace plus.
- **Mise en page** — date « traitée le » en texte secondaire, sous-titre « sujet, page N » au-dessus d'un bouton « Voir le message » épuré, « Fermer » en bouton texte.

---

## `0.54.9` — `internal` (dev) — 2026-09-06

Correctif de la feuille d'alerte modération ouverte depuis un lien ([#1287](https://github.com/ForumHFR/redface2/issues/1287)), signalé par XaTriX sur la 0.54.8. Code Astra sous gate Fable, build socadisc, mesure vidéo sur émulateur ; PR [#1290](https://github.com/ForumHFR/redface2/pull/1290).

### Corrigé

- **Feuille « Alerte modération »** — elle sautait quand le texte de HFR remplaçait l'indicateur de chargement (changement de hauteur brutal). La zone de contenu a désormais une hauteur minimale et une transition animée : une fois posée, la feuille ne bouge plus.

---

## `0.54.8` — `internal` (dev) — 2026-09-06

Lien d'alerte modération, option B choisie par XaTriX sur le fil DEV ([#1287](https://github.com/ForumHFR/redface2/issues/1287)). Code Astra (Codex gpt-6-astra, xhigh) sous gate Fable, build socadisc ; PR [#1288](https://github.com/ForumHFR/redface2/pull/1288).

### Modifié

- **Lien d'alerte modération tapé dans un message** — n'emmène plus sur le message visé (le chargement d'une page de sujet en connecté déplace le drapeau HFR). Une feuille s'ouvre sur place, ne consulte que la page d'alerte HFR et affiche son texte tel quel, avec un bouton « Voir le message » (titre du sujet et page). Si rien n'a encore été déposé (formulaire ou proposition de se joindre), on va d'abord sur le message comme avant. Hors session : invitation à se connecter, sans requête. Un lien ouvert depuis l'extérieur de l'app (mail, navigateur) garde le comportement de la 0.54.7.

---

## `0.54.7` — `internal` (dev) — 2026-09-06

Correctif de release. La 0.54.6 annonçait le lien d'alerte modération mais ne le contenait pas : le squash de la PR [#1281](https://github.com/ForumHFR/redface2/pull/1281) avait annulé par erreur les fichiers de [#1280](https://github.com/ForumHFR/redface2/pull/1280). Signalé par XaTriX. PR [#1284](https://github.com/ForumHFR/redface2/pull/1284).

### Corrigé

- **Lien d'alerte modération** ([#293](https://github.com/ForumHFR/redface2/issues/293)) — réapplication à l'identique : un lien `user/modo.php?…numreponse=…` (intent ou lien tapé dans un post) ouvre le sujet sur le message visé et la feuille d'alerte ; hors session, atterrissage sur le message avec invitation à se connecter.

---

## `0.54.6` — `internal` (dev) — 2026-09-06

Trois livraisons demandées par XaTriX, code Astra (Codex gpt-6-astra, xhigh) sous gate Fable, builds socadisc ; PR [#1280](https://github.com/ForumHFR/redface2/pull/1280), [#1281](https://github.com/ForumHFR/redface2/pull/1281) et [#1282](https://github.com/ForumHFR/redface2/pull/1282).

### Ajouté

- **Mes sanctions** ([#294](https://github.com/ForumHFR/redface2/issues/294)) — Réglages → Compte → Compte HFR : l'historique des sanctions du compte (type, catégorie, dates, modérateur, raison, badge « En cours » si non levée). Première brique de la vue Compte HFR. Désactivé avec « Connexion requise » hors session.
- **Lien d'alerte modération** ([#293](https://github.com/ForumHFR/redface2/issues/293)) — un lien `user/modo.php?…numreponse=…` (intent ou lien tapé dans un post) ouvre le sujet sur le message visé et la feuille d'alerte ; hors session, atterrissage sur le message avec invitation à se connecter.

### Corrigé

- **Visionneuse** ([#1279](https://github.com/ForumHFR/redface2/issues/1279)) — une miniature liée à une image en pleine taille, posée sur la même ligne qu'un texte, ouvre désormais la visionneuse plein écran sur la grande image au lieu du navigateur (contrat images v1.5). Signalé par XaTriX.

---

## `0.54.5` — `internal` (dev) — 2026-09-05

Alerter un post à la modération ([#293](https://github.com/ForumHFR/redface2/issues/293), demandé par XaTriX). Code Astra (Codex gpt-6-astra, xhigh) sous gate Fable, build socadisc ; PR [#1277](https://github.com/ForumHFR/redface2/pull/1277).

### Ajouté

- **Alerter un post** — nouvelle entrée du menu de post. La feuille suit la page `modo.php` de HFR : motif de l'alerte, proposition de se joindre à une alerte déjà déposée par un autre membre, alerte en attente ou déjà traitée (avec la date). Le texte de HFR est affiché tel quel, la réponse d'envoi aussi. Hors connexion, l'entrée est désactivée avec la mention « Connexion requise ». Recette live à faire : l'agent n'a envoyé aucune alerte réelle.

---

## `0.54.4` — `internal` (dev) — 2026-09-05

Clôture de la relecture ciblée du périmètre codé en gpt-5.5 : dernier défaut corrigé, 13 sur 13. Code Astra (Codex gpt-6-astra, xhigh) sous gate Fable, build socadisc ; PR [#1276](https://github.com/ForumHFR/redface2/pull/1276). Documentation : la séquence de validation locale d'AGENTS.md, README et du guide de contribution inclut désormais `test` et `:app:lintProdDebug` ([#1275](https://github.com/ForumHFR/redface2/pull/1275)).

### Corrigé

- **Couleur au démarrage** — le miroir qui peint la première frame était écrit avant la confirmation de l'enregistrement ; un crash à cet instant pouvait afficher au redémarrage une couleur jamais enregistrée. Le miroir n'est plus alimenté qu'après hydratation ou commit confirmé, en écriture durable.

---

## `0.54.3` — `internal` (dev) — 2026-09-05

Correctif du dernier lot de la relecture 5.5 et vrai fond de l'icône Redface 1. Code Astra (Codex gpt-6-astra, xhigh) sous gate Fable, builds socadisc ; PR [#1272](https://github.com/ForumHFR/redface2/pull/1272) et [#1273](https://github.com/ForumHFR/redface2/pull/1273).

### Corrigé

- **Sélection de texte en zoom** — en zoom, appuyer longuement sur du texte puis glisser étendait le défilement au lieu de la sélection : le pan à un doigt est désormais arbitré après les enfants et laisse le glisser à la sélection ; le pincement à deux doigts garde sa priorité. Seul défaut majeur relevé par la relecture du reste du périmètre 5.5 (réglages, bootstrap du thème, forum, MP, éditeur, zoom, recherche, liens).
- **Icône Redface 1** ([#326](https://github.com/ForumHFR/redface2/issues/326)) — le fond redessiné en 0.54.2 ne ressemblait pas à l'original ; l'icône utilise maintenant le vrai fond du dépôt ForumHFR/Redface (Apache 2.0, chevrons montants reliés).

### Note

Trois dessins d'icône supplémentaires (monogramme, bulles, puce) ont été proposés et refusés à la validation visuelle ; le catalogue reste Classique et Redface 1. La relecture ciblée du périmètre codé en gpt-5.5 est terminée : 12 des 13 défauts confirmés sont corrigés (0.54.1 et 0.54.3), reste le mineur du miroir de thème de démarrage.

---

## `0.54.2` — `internal` (dev) — 2026-09-05

Reprise de [#326](https://github.com/ForumHFR/redface2/issues/326) après retour de XaTriX : le réglage de la 0.54.0 (quatre fonds du même drapeau) ne répondait pas à la demande d'icônes alternatives complètes. Cadrage Codex gpt-6-astra, code Astra sous gate Fable, build et preuve visuelle Opus ; PR [#1271](https://github.com/ForumHFR/redface2/pull/1271).

### Modifié

- **Icône de l'application** — Réglages → Affichage → Icône de l'application devient une sous-page avec aperçus réels : **Classique** (drapeau RF2) et **Redface 1** (l'icône originale de Redface 1, reprise du dépôt ForumHFR/Redface sous licence Apache 2.0, fond rouge à chevrons redessiné). Sélection provisoire, badge « Actuelle », bouton **Appliquer** ; l'application redémarre d'elle-même sur la nouvelle icône et rouvre la galerie. Les variantes Sombre, Rose et Rouge sont retirées ; une installation dev 0.54.0 qui en utilisait une est ramenée automatiquement sur Classique au démarrage. Une image personnelle ne peut pas remplacer l'icône dans la liste des applications (limite Android) ; la page le dit et renvoie aux lanceurs qui le permettent.

### Note

Prochaines étapes du chantier : essais sur lanceurs réels (One UI, tiers, icônes thématiques Android 13+), puis dessins supplémentaires. Mentions de licence : `app/THIRD_PARTY_NOTICES.md`.

---

## `0.54.1` — `internal` (dev) — 2026-09-05

Correctifs issus de la relecture ciblée du lot produit en gpt-5.5 (0.51 → 0.53.6, bêta) : douze défauts confirmés par deux relecteurs indépendants, onze corrigés. Produit par Sol (Codex gpt-5.6, xhigh) sous gate Fable, builds Opus ; PR [#1269](https://github.com/ForumHFR/redface2/pull/1269) (topic, citations, navigation) et [#1270](https://github.com/ForumHFR/redface2/pull/1270) (drapeaux, couleurs).

### Corrigé

- **Citations tronquées** — la troncature ne coupe plus au milieu d'une URL, d'un smiley (`[:x]` ou `:x:`) ni d'une balise `[url]` ouverte, et ne sépare plus un emoji en deux ; une citation déjà tronquée n'est plus retronquée à tort.
- **Citation rapide en double** — cartes de citation désactivées, une rotation de l'écran ne rajoute plus un second `[quotemsg]` au brouillon.
- **Atterrissage sur un message perdu** — un pull-to-refresh, un vote, une suppression ou une clôture de sondage survenant avant la page fraîche n'annule plus le défilement vers le message visé.
- **Réancrage des images** — le réancrage d'une page ne continue plus sur la page suivante quand on change de page pendant le chargement des images.
- **Pile de navigation** — rouvrir un écran déjà présent deux fois dans la pile dépile jusqu'à l'occurrence la plus récente au lieu de détruire l'écran courant.
- **Super favoris** — un super favori dont le sujet a disparu du cache ne propose plus « Retirer le drapeau » et n'envoie plus de suppression de drapeau au serveur (ADR-017 : une épingle est locale).
- **Super favoris par compte** — les épingles sont désormais rangées par compte HFR (migration automatique des épingles existantes vers le compte connecté) ; changer de compte ne montre plus celles de l'autre.
- **Rafraîchissement des drapeaux** — tirer sur un onglet pendant qu'un autre se rafraîchit ne lance plus deux rafraîchissements concurrents et l'indicateur reste affiché jusqu'au bout ; un tirage sur Super pendant un rafraîchissement n'est plus perdu.
- **Couleurs** — quitter l'écran pendant l'enregistrement d'une couleur ne remet plus l'ancienne valeur en mémoire pendant que la nouvelle est écrite sur disque.
- **Libellés de sous-catégorie** — un échec de chargement n'empêche plus de réessayer à l'émission suivante.

### Note

Reste différé du même audit : le miroir de thème de démarrage peut être écrit avant la confirmation du commit (un flash de couleur possible au redémarrage après un crash au mauvais instant). Détail de l'audit : `redface2-work/reports/AUDIT-perimetre-gpt55-0103sept.md` (hors dépôt).

---

## `0.54.0` — `internal` (dev) — 2026-09-04

Premier lot du chantier « vieilles issues » (session hfr2-27) : quatre chantiers anciens livrés d'un coup. Produit par Sol (Codex gpt-5.6, xhigh) sous gate Fable, builds Opus (local + socadisc) ; PR #1265, #1266, #1267, #1268.

### Ajouté

- **Viewer d'image plein écran** ([#182](https://github.com/ForumHFR/redface2/issues/182) volet C) — un tap sur une image de post ouvre un viewer noir plein écran : pincement, déplacement, double-tap 2×, fermeture par bouton, Retour ou geste prédictif, barres système masquées puis restaurées. La miniature déjà affichée sert d'aperçu immédiat, la pleine résolution est rechargée sans le plafond de décodage des posts (Telephoto 0.19). Une image liée vers une autre image ouvre directement la source pleine taille ; un lien vers autre chose continue d'ouvrir le navigateur. Actions : Partager, Copier l'URL, Ouvrir dans le navigateur, Enregistrer. Depuis les messages privés, rien n'est écrit sur disque. Le bouton « Afficher en taille réelle (à venir) » du menu image devient « Afficher en plein écran » (clôt la promesse notée aux entrées #831).
- **Icône de l'application au choix** ([#326](https://github.com/ForumHFR/redface2/issues/326)) — Réglages → Affichage : Classique, Sombre, Rose, Rouge RF1 (même drapeau, fond différent). Le lanceur peut mettre quelques secondes à se rafraîchir.
- **Ton du message** ([#340](https://github.com/ForumHFR/redface2/issues/340)) — l'icône de ton choisie par l'auteur (le petit pictogramme HFR à côté du numéro de message) s'affiche sur la ligne de date quand elle n'est pas celle par défaut ; dans l'éditeur (réponse, édition, nouveau sujet), une ligne « Ton du message » repliée permet d'en choisir un parmi les 16 du forum. Le cache local des messages migre (v19) ; les messages déjà en cache affichent le ton au prochain rafraîchissement.
- **Coins des images** ([#985](https://github.com/ForumHFR/redface2/issues/985)) — Réglages → Affichage : Arrondis (actuel), Légers, Carrés.

### Infra

- **CI** ([#650](https://github.com/ForumHFR/redface2/issues/650)) : une PR qui ne touche que de la documentation ne relance plus les jobs lourds ; les gardes rapides et le test de cohérence des docs restent exécutés.

### Note

Le lot précédent (0.51 → 0.53.6, bêta) avait été produit par Codex gpt-5.5 au lieu de gpt-5.6 : une relecture ciblée des zones à état complexe est en cours (atterrissage post-envoi, onglet Super, moteur de couleurs) ; ses correctifs éventuels suivront en 0.54.x.

---

## `0.53.6` — `open` (bêta) — 2026-09-03

Promotion bêta du lot développé en dev de `0.51.0` à `0.53.6`, depuis la précédente bêta `0.50.2`. Le détail par version dev figure dans les entrées ci-dessous. Les issues du lot restent ouvertes jusqu'à validation par les retours des testeurs.

### Couleurs ([#296](https://github.com/ForumHFR/redface2/issues/296), [#883](https://github.com/ForumHFR/redface2/issues/883), [#978](https://github.com/ForumHFR/redface2/issues/978), [#1240](https://github.com/ForumHFR/redface2/issues/1240), [#1245](https://github.com/ForumHFR/redface2/issues/1245))

- Nouvelle sous-page Réglages → Affichage → Couleurs : accent parmi 8 presets ou hexa personnalisé, ton du fond, sélecteur Clair / Système / Sombre, option d'en-tête des messages Discret / Vif, aperçu fidèle aux vraies couleurs de lecture. Fond gris « esprit RF1 » par défaut en clair. AMOLED garde l'accent et rend le spoiler visible.

### Drapeaux ([#737](https://github.com/ForumHFR/redface2/issues/737), [#741](https://github.com/ForumHFR/redface2/issues/741), [#742](https://github.com/ForumHFR/redface2/issues/742), [#743](https://github.com/ForumHFR/redface2/issues/743), [#814](https://github.com/ForumHFR/redface2/issues/814), [#739](https://github.com/ForumHFR/redface2/issues/739), [#740](https://github.com/ForumHFR/redface2/issues/740))

- Onglet « Super » des super-favoris (cache-only, zéro appel réseau, pull-to-refresh, groupement et réglages par onglet honorés), sous-catégorie dans la ligne du sujet, swipe entre onglets sans saut, pastille « +N » colorée selon le retard, recherche insensible aux accents, état vide hors-ligne.

### Sujets et écriture ([#974](https://github.com/ForumHFR/redface2/issues/974), [#1137](https://github.com/ForumHFR/redface2/issues/1137), [#1243](https://github.com/ForumHFR/redface2/issues/1243), [#1246](https://github.com/ForumHFR/redface2/issues/1246), [#1182](https://github.com/ForumHFR/redface2/issues/1182), [#949](https://github.com/ForumHFR/redface2/issues/949), [#327](https://github.com/ForumHFR/redface2/issues/327), [#831](https://github.com/ForumHFR/redface2/issues/831), [#1106](https://github.com/ForumHFR/redface2/issues/1106), [#991](https://github.com/ForumHFR/redface2/issues/991))

- Poster depuis une page en retard ne téléporte plus ; répondre en citant ramène au message cité ; marqueur « dernier message lu » visible à l'ouverture ; résultats de sondage en barres avec pourcentages HFR ; réponse rapide jusqu'à 15 lignes ; « Citer le début » ; « Partager » une image ; zoom pincé interactif ; largeur maximale des images réglable.

### Liens HFR et navigation ([#1251](https://github.com/ForumHFR/redface2/issues/1251), [#1252](https://github.com/ForumHFR/redface2/issues/1252))

- Retour cohérent depuis un topic ouvert par un lien dans un post ; destination du lien honorée (drapeaux, catégorie, topic) ; « Y aller » recharge la page cible depuis HFR.

### Divers ([#969](https://github.com/ForumHFR/redface2/issues/969), [#1149](https://github.com/ForumHFR/redface2/issues/1149), [#1216](https://github.com/ForumHFR/redface2/issues/1216), [#1220](https://github.com/ForumHFR/redface2/issues/1220))

- Œil « afficher le mot de passe » à la connexion ; marge corrigée sous la barre d'état en vue Forum ; compileSdk 37, AGP 9.3.1, Kotlin 2.4.10, Compose BOM 2026.08.00.

Audit complet du câblage de l'onglet Super après le retour XaTriX sur la 0.53.5 (Opus 5 + Codex). Produit par Sol (Codex) sous gate Fable ; PR #1262.

### Corrigé

- **Drapeaux, onglet Super : pull-to-refresh réellement câblé** — le corps dédié de l'onglet n'avait aucun `PullToRefreshBox`, le geste n'était jamais capté (pas d'animation) et le rafraîchissement livré en 0.53.5 restait inatteignable depuis l'écran. L'onglet Super passe par le même corps de liste que les autres onglets : geste, indicateur, barre de chargement, rendu groupé, tous les réglages d'affichage.
- **Feuille de configuration rapide sur Super** — « Non-lus uniquement » est désactivé (sans effet sur cet onglet) et l'en-tête indique que les réglages sont globaux.
- **Premier test d'interface du corps de liste** (Robolectric Compose) : le geste de rafraîchissement déclenche bien le rechargement, le rendu groupé affiche les en-têtes, l'état vide affiche le placeholder.

### Note

« Masquer les catégories sans non-lu » suit sur Super la convention des vues « +lus » (#825) : seules les sections vides disparaissent, un super favori entièrement lu reste visible.

---

## `0.53.5` — `internal` (dev) — 2026-09-03

Retour XaTriX sur la 0.53.4. Produit par Sol (Codex) sous gate Fable ; PR #1261.

### Corrigé

- **Drapeaux, onglet Super : pull-to-refresh** — le geste était sans effet ; il rafraîchit maintenant les trois listes (Cyan, Rouge, Favoris) puis re-résout les sujets marqués depuis le cache. Toujours aucun rafraîchissement automatique sur cet onglet.
- **Drapeaux, onglet Super : « Grouper par catégorie » et « Masquer les catégories sans non-lu »** sont honorés comme sur les autres onglets.
- **Réglages › Drapeaux** — quand « Réglages différents par onglet » est actif, les deux interrupteurs d'affichage globaux sont grisés avec un texte renvoyant à la feuille de configuration rapide des Drapeaux, au lieu d'écrire une valeur que les onglets n'utilisent pas.

---

## `0.53.4` — `internal` (dev) — 2026-09-03

Correctifs issus de la double revue LLM (Opus 5 + Codex) de la PR de promotion dev → main #1250. Produit par Sol (Codex) sous gate Fable ; PRs #1256, #1257, #1258.

### Corrigé

- **Drapeaux, onglet Super : zéro appel réseau** — chaque épingle déclenchait un fan-out REST par catégorie (onglet blanc, ~150 requêtes) ; la résolution est maintenant cache-only avec repli sur le titre stocké. Une épingle orpheline (catégorie inconnue) peut de nouveau être retirée par appui long. Les libellés de sous-catégorie (#741) sont rafraîchis une fois par catégorie au démarrage. Un second pull pendant un rafraîchissement en vol est ignoré ; le toggle super favori est transactionnel.
- **Sondages : pourcentages HFR** — les barres affichent le pourcentage parsé (votes exprimés) au lieu d'un recalcul incluant les votes blancs (19 % au lieu de 20.1 % sur un cas réel).
- **Snackbar « Message publié en page N » non bloquante** — elle suspendait la file d'effets de l'écran pendant 10 s, retardant les défilements. Après une réponse simple depuis une page servie provisoirement, le défilement en bas de page est de nouveau armé.
- **Liens HFR dans un post : destination honorée** — un lien vers la liste des drapeaux ou une catégorie bascule sur le bon onglet ; un lien vers un topic reste sur l'onglet courant (#1251). `page<=0` dans un lien externe est ramené à 1.
- **Couleurs** — l'écriture groupée des préférences passe sous mutex (deux taps rapprochés ne persistent plus l'ancien accent) ; la saisie hexadécimale en cours n'est plus écrasée par une émission de préférences.
- **Specs** — `mvi.md`, `navigation.md`, `reading-parity.md` alignées sur le code.

---

## `0.53.3` — `internal` (dev) — 2026-09-03

Correctifs du matin sur les retours des testeurs de la nuit. Produit par Sol (Codex) sous gate Fable ; PR #1255.

### Corrigé

- **Retour depuis un topic ouvert par un lien HFR dans un post ramenait à la liste des drapeaux** (#1251, thibw) — les liens `forum.hardware.fr` tapés dans un message sortaient par le système et revenaient dans l'app comme un lien externe, dont la politique réinitialise la pile de l'onglet. Ils sont maintenant traités dans l'app et empilés sur l'onglet actif : Retour revient au topic d'origine, à la même page. Les liens ouverts depuis l'extérieur (navigateur, mail) gardent le comportement actuel.
- **« Y aller » après un envoi depuis une page en retard ouvrait la page cible sans le nouveau message** (#1252, Dintr-un lemn) — la page était servie depuis le cache local encore frais ; elle est maintenant rechargée depuis HFR avant d'atterrir en bas (ou sur le message).

---

## `0.53.2` — `internal` (dev) — 2026-09-03

Mandat de nuit, troisième lot. Produit par Sol (Codex) sous gate Fable ; PR #1249.

### Ajouté

- **Couleurs : option « En-tête des messages » Discret / Vif** (retours styx42, nicko, XaTriX) — « Vif » peint l'en-tête d'identité des messages (sujets et MP) avec la couleur d'accent choisie au lieu de la surface secondaire discrète ; défaut inchangé (Discret). L'aperçu de la page Couleurs suit l'option ; le message d'ancrage « dernier lu » et les messages de modération gardent leur traitement.

---

## `0.53.1` — `internal` (dev) — 2026-09-03

Mandat de nuit, second lot (issues anciennes du backlog). Produit par Sol (Codex) sous gate Fable ; PR #1247, PR #1248.

### Ajouté

- **Drapeaux : l'onglet « Super » liste enfin les super-favoris** ([#737](https://github.com/ForumHFR/redface2/issues/737)) — l'action « Super favori » de l'appui long persistait des sujets que rien n'affichait. Stockage `(cat, topicId)` avec un instantané du titre (les anciens marquages sont migrés, rien n'est perdu), métadonnées live quand le sujet est encore flaggé, sinon l'instantané.
- **Drapeaux : la sous-catégorie apparaît dans la ligne du sujet** ([#741](https://github.com/ForumHFR/redface2/issues/741)) — résolue depuis le cache des sous-catégories uniquement (aucun appel réseau au démarrage) ; rien n'est affiché tant que le cache est froid.
- **Éditeur : « Citer le début »** ([#327](https://github.com/ForumHFR/redface2/issues/327), demande Dintr-un lemn) — seconde entrée du menu de message qui n'insère que le début d'un long message (300 caractères, coupe en fin de mot, `[...]`, jamais au milieu d'une balise) ; « Citer » et le panier multi-citation sont inchangés.
- **Images : « Partager » dans le menu d'appui long** ([#831](https://github.com/ForumHFR/redface2/issues/831), retour Jungledede) — à côté de Enregistrer / Copier l'URL / Ouvrir dans le navigateur. « Afficher en taille réelle » reste lié à #182.

### Corrigé

- **Drapeaux : le swipe entre onglets ne saute plus en haut de liste avant de se recaler** ([#742](https://github.com/ForumHFR/redface2/issues/742), retour nicko, présent depuis des dizaines de builds) — l'onglet et sa liste sont désormais exposés d'un seul tenant au rendu ; un panneau ne peut plus se composer une frame avec les données de l'onglet précédent.

---

## `0.53.0` — `internal` (dev) — 2026-09-03

Mandat de nuit (retours du fil DEV du 02/09). Produit par Sol (Codex) sous gate Fable ; PR #1245, #1246.

### Ajouté

- **Couleurs : sélecteur Clair / Système / Sombre dans la page** — plus besoin d'aller dans Affichage pour voir l'aperçu dans l'autre thème ; le réglage d'Affichage reste (même préférence). Retour XaTriX.

### Corrigé

- **Drapeaux : l'accent choisi se voit enfin dans la liste** ([#1245](https://github.com/ForumHFR/redface2/pull/1245), retour CharLee build 298) — le style de bandeau « Doux » et la puce du style « Puce » utilisent la surface secondaire du thème, qui survit aux fonds « Blanc » et « Gris RF1 » (avant : `surfaceContainer`, aplati en blanc par ces deux fonds, d'où des en-têtes invisibles). Le style par défaut « Minimal » garde son fond mais teinte l'icône de catégorie avec l'accent. Style réglable dans les réglages d'affichage des Drapeaux.
- **Couleurs : un accent « Neutre » ou un hex gris ne donne plus un schéma vert** (retour styx42) — une graine de faible chroma (HCT ≤ 12) construit un schéma monochrome au lieu de recevoir une teinte arbitraire.
- **Topic : répondre en citant ne téléporte plus en bas** ([#1246](https://github.com/ForumHFR/redface2/pull/1246), retour nicko build 297, suite de #974/#1243) — avec les cartes de citation désactivées (défaut) la citation partait comme une réponse simple et suivait la règle de débordement vers la dernière page. Désormais une réponse qui cite reste sur sa page et reprend sur le message cité ; si la réponse a créé une page de plus, la snackbar « Message publié en page N » propose d'y aller. Message cité absent de la page d'arrivée : la position de lecture est conservée (plus de saut en bas).
- **Réponse rapide : la page envoyée à HFR est celle où le volet est ouvert** — le ViewModel, scopé au sujet, gardait la page de sa première ouverture ; les envois suivants depuis une autre page postaient une page périmée et atterrissaient au mauvais endroit.

---

## `0.52.3` — `internal` (dev) — 2026-09-02

Hotfix issu du topic bêta (Eife, thom@s). Produit par Sol (Codex) sous gate Fable.

### Corrigé

- **Poster depuis une page en retard ne téléporte plus en dernière page** ([#1243](https://github.com/ForumHFR/redface2/issues/1243)) — quand on rédige un message depuis une page qui n'est pas la dernière, l'app reste sur la page lue, à la même position, et affiche « Message publié en page N » avec une action pour y aller. La dernière page n'est plus chargée à l'insu du lecteur : les pages non lues gardent leur drapeau (le POST seul ne déplace pas le drapeau côté HFR, seul le chargement d'une page le fait). Le cas « ma réponse crée une nouvelle page alors que j'étais en dernière page » garde son saut automatique (#226) ; citation et édition inchangées.

---

## `0.52.2` — `internal` (dev) — 2026-09-02

Retour testeurs sur le fil DEV (nicko, XaTriX) après 0.52.1. Produit par Sol (Codex) sous gate Fable.

### Corrigé

- **Couleurs : l'aperçu reprend les vraies couleurs de lecture** ([#1240](https://github.com/ForumHFR/redface2/issues/1240)) — l'en-tête du faux message utilisait la surface primaire (rouge vif en Rouge RF1 sombre) alors que les vrais posts ont un bandeau sur la surface secondaire (brun). L'en-tête, la citation (avec son rail d'accent), le spoiler, le lien, le bouton Répondre et la pastille drapeau de l'aperçu utilisent désormais exactement les tokens du rendu réel. Le rendu de lecture lui-même est inchangé.

---

## `0.52.1` — `internal` (dev) — 2026-09-02

Correctifs issus de la recette visuelle de 0.52.0 (émulateur API 34, rapport : https://forumhfr.github.io/artifacts/couleurs-296-recette/). Produit par Sol (Codex) sous gate Fable.

### Corrigé

- **Couleurs : le champ hexa ne s'active plus tout seul** ([#296](https://github.com/ForumHFR/redface2/issues/296)) — valider (Entrée ou perte de focus) le champ « Couleur personnalisée » sans l'avoir modifié ne bascule plus l'accent en personnalisé et ne désélectionne plus le preset. Quand un preset est actif, le champ est vide et sa couleur graine s'affiche en indication ; saisir exactement cette valeur ne change rien.
- **Couleurs : aperçu fidèle en Gris RF1** ([#296](https://github.com/ForumHFR/redface2/issues/296)) — le faux message de l'aperçu utilise la même surface que les vraies cartes de posts (blanche sur fond gris RF1) au lieu d'un gris sur gris.

---

## `0.52.0` — `internal` (dev) — 2026-09-02

Lot « Couleurs » (#296), demandé de longue date par les testeurs (Lt Ripley, Stylken, Azgor, antiseptiqueIncolore) et par XaTriX (#883). Produit par Sol (Codex) sous gate Fable, en deux PR (#1237 moteur, #1238 réglages).

### Ajouté

- **Réglages → Affichage → Couleurs** ([#296](https://github.com/ForumHFR/redface2/issues/296)) — nouvelle sous-page : **accent** parmi 8 presets (Rose, Rouge RF1, Bleu, Vert, Violet, Orange, Sarcelle, Neutre) ou **couleur personnalisée en hexa** (`#RRGGBB`) ; **ton du fond** en clair (Teinté M3, Blanc, Gris RF1) et en sombre (Teinté M3, AMOLED) ; **Couleurs du système** (Material You, Android 12+) ; **aperçu en direct** d'un faux message en tête de page ([#595](https://github.com/ForumHFR/redface2/issues/595) pour les couleurs). Le choix rose/rouge et l'interrupteur AMOLED déménagent dans cette sous-page.
- **Fond gris « esprit RF1 » par défaut en thème clair** ([#883](https://github.com/ForumHFR/redface2/issues/883)) — page légèrement grisée, messages sur cartes blanches. S'applique aussi aux installations existantes ; pour retrouver l'ancien rendu : Couleurs → Ton du fond → Teinté M3 (ou Blanc pour du blanc pur).

### Corrigé

- **AMOLED : spoiler visible** ([#978](https://github.com/ForumHFR/redface2/issues/978)) — le bloc spoiler fermé ne se confond plus avec le fond noir. Plus largement, l'AMOLED garde désormais la couleur d'accent choisie (Rouge RF1 + AMOLED affiche enfin du rouge) ; Rose + AMOLED est inchangé.

### Technique

- Schémas Material 3 générés depuis une couleur graine avec `material-color-utilities` 5.0.1 (sans dépendance Compose) ; tertiaire slate forcé (pas de retour du jaune). Rose et Rouge RF1 gardent leurs schémas manuels à l'identique en clair/sombre teinté. Tests de contraste sur chaque preset × mode × ton, palettes fixes comprises. Préférences `ThemeColorPreferences` (migration tolérante, mirror anti-flash au démarrage).

---

## `0.51.2` — `internal` (dev) — 2026-09-02

Deux chantiers en retard sur la bêta, produits par Sol (Codex) sous gate Fable.

### Ajouté

- **Réglage « Largeur maximale des images »** ([#991](https://github.com/ForumHFR/redface2/issues/991)) — dans Affichage, un choix 90 %, 95 % (défaut, identique à aujourd'hui), 99 % ou 100 % de la largeur du message pour les images de contenu, appliqué aux trois chemins (image inline mesurée, image bloc mesurée, slot bloc en attente), indépendamment des GIF et du mode pleine largeur. Demandé par thom@s et XaTriX.

### Corrigé

- **Zoom pincé interactif** ([#1106](https://github.com/ForumHFR/redface2/issues/1106)) — au-delà de 1×, les liens, images, boutons et la sélection de texte redeviennent utilisables dans les sujets comme dans les MP/DT ; le pan à un doigt ne s'engage qu'après un vrai déplacement et le double-tap de rafraîchissement est suspendu en zoomé. Signalé par antiseptiqueIncolore.

### Technique

- Dependabot `gradle-misc` ([#1222](https://github.com/ForumHFR/redface2/pull/1222)) : Gradle 9.7.1, KSP 2.3.11, Roborazzi 1.73.0, androidx-tracing 2.0.1, hilt-navigation-compose 1.4.0, JSpecify 1.0.1.

---

## `0.51.1` — `internal` (dev) — 2026-09-02

Suite de la nuit du 01→02/09 : deux suggestions du fil DEV.

### Ajouté

- **Résultats de sondage en barres** ([#1182](https://github.com/ForumHFR/redface2/issues/1182)) — chaque réponse d'un sondage affiche une barre proportionnelle à sa part des votes, avec le compteur et le pourcentage ; la réponse en tête est accentuée, le vote blanc reste une ligne à part (il compte dans le total, comme sur HFR). Suggestion de thibw.
- **Réponse rapide plus haute** ([#949](https://github.com/ForumHFR/redface2/issues/949)) — le champ de la réponse rapide (surface d'écriture optionnelle) grandit jusqu'à 15 lignes comme sur RF1, avec un plafond réduit quand le clavier ou le paysage serrent l'écran pour garder le bouton Envoyer visible. Suggestion de tinc.

---

## `0.51.0` — `internal` (dev) — 2026-09-02

Premier lot dev après la promotion bêta `0.50.2` : nuit de correctifs et de suggestions des testeurs (nicko, styx42, thibw, tinc), plus le passage à `compileSdk 37` qui débloque les mises à jour androidx / Compose.

### Ajouté

- **Pastille « pages à lire » colorée selon le retard** ([#814](https://github.com/ForumHFR/redface2/issues/814)) — dans la liste des drapeaux, la pastille « +N » prend sa couleur du nombre de pages en retard (1-2 : neutre, 3-9 : accentuée, 10 et plus : alerte) et non plus de la couleur du drapeau ; identique en clair, sombre et AMOLED. Suggestion de thibw.
- **Œil « afficher le mot de passe » sur l'écran de connexion** ([#969](https://github.com/ForumHFR/redface2/issues/969)) — un bouton dans le champ mot de passe bascule son affichage en clair pour vérifier sa saisie.
- **Recherche insensible aux accents** ([#739](https://github.com/ForumHFR/redface2/issues/739)) — la recherche dans les drapeaux et les discussions (et le filtre de sujets de la vue Forum, la recherche des réglages) ignore désormais accents, ligatures (œ, æ) et casse : « Élément » trouve « element » et inversement.

### Corrigé

- **Répondre en citant ramène au message cité quand il est sur la page d'arrivée** ([#974](https://github.com/ForumHFR/redface2/issues/974)) — après l'envoi d'une réponse avec citation(s), inline ou en cartes, la lecture reprend au niveau du message cité le plus récent lorsqu'il se trouve sur la page où la réponse a été publiée ; sans citation, ou si le message cité est sur une autre page, l'arrivée en bas de page est conservée (cas suivi dans [#1224](https://github.com/ForumHFR/redface2/issues/1224)). Signalé par nicko.
- **Ouvrir un drapeau montre le marqueur « dernier message lu »** ([#1137](https://github.com/ForumHFR/redface2/issues/1137)) — quand le dernier post lu est plus haut que l'écran, l'arrivée ne s'aligne plus sur son haut (qui laissait tous les non-lus hors champ) mais sur le marqueur, la fin du post juste au-dessus ; l'ajustement suit le chargement des images. Signalé par nicko.
- **Onglets Drapeaux : plus d'onglet figé après un changement rapide** ([#743](https://github.com/ForumHFR/redface2/issues/743)) — la fenêtre anti-rafale de l'actualisation automatique est désormais par onglet, et un onglet ouvert pendant l'actualisation d'un autre est rafraîchi dès que celle-ci se termine. Signalé par styx42.
- **Vue Forum : marge doublée sous la barre d'état** ([#1149](https://github.com/ForumHFR/redface2/issues/1149)) — la liste d'une catégorie appliquait deux fois les marges des barres système (haut partout, bas et côtés selon la navigation) ; elles sont appliquées une seule fois.
- **État vide « humoristique » des Drapeaux hors-ligne** ([#740](https://github.com/ForumHFR/redface2/issues/740)) — le smiley de l'état vide est désormais embarqué dans l'application au lieu d'être chargé depuis le forum, il s'affiche donc aussi sans réseau.

### Technique

- **compileSdk 37** ([#1216](https://github.com/ForumHFR/redface2/issues/1216)) — prérequis des mises à jour androidx / Compose / coil depuis août 2026 ; `targetSdk` reste 36. L'outillage local (`docker-dev.sh`) installe lui-même les plateformes SDK dans son cache ; `:core:ui` épingle Robolectric sur l'API 34.
- **Toolchain** ([#1220](https://github.com/ForumHFR/redface2/pull/1220)) — AGP 9.3.1, Kotlin 2.4.10, KSP 2.3.10, Hilt 2.60.1 (jspecify en `compileOnly` pour KTLC-363).
- **Dépendances** — androidx.core 1.19 ([#747](https://github.com/ForumHFR/redface2/pull/747)), Compose BOM 2026.08.00 ([#1009](https://github.com/ForumHFR/redface2/pull/1009)), coil 3.6 et groupe réseau/imagerie ([#1218](https://github.com/ForumHFR/redface2/pull/1218)).

---

## `0.50.2` — `open` (bêta) — 2026-09-01

Promotion bêta du lot développé en dev de `0.44.0` à `0.50.2`, depuis la précédente bêta `0.43.0` (parité de lecture MP). Le détail par version dev figure dans les entrées ci-dessous.

### Sondages ([#779](https://github.com/ForumHFR/redface2/issues/779), [#1170](https://github.com/ForumHFR/redface2/issues/1170), [#1201](https://github.com/ForumHFR/redface2/issues/1201))

- Voter depuis l'application (choix simple ou multiple, vote blanc), voir l'état clos et la date d'expiration, et déplier les sondages non répondus si on le souhaite.
- Pour le créateur du sujet : clore le sondage depuis n'importe quelle page. Envoi durci — aucun rejeu réseau, aucune redirection inconnue prise pour un succès, clôture verrouillée après coup et lors d'un changement de compte.

### Liens HFR ([#1032](https://github.com/ForumHFR/redface2/issues/1032), [#1207](https://github.com/ForumHFR/redface2/issues/1207), [#1184](https://github.com/ForumHFR/redface2/issues/1184), [#1203](https://github.com/ForumHFR/redface2/issues/1203))

- Les liens externes s'ouvrent sans rebondir dans l'application ; réglage du gestionnaire par défaut ; option « toujours demander quelle app » ; aide Firefox. Un lien HFR retapé rouvre bien le post attendu.

### Modération & rôles du staff ([#1112](https://github.com/ForumHFR/redface2/issues/1112), [#221](https://github.com/ForumHFR/redface2/issues/221))

- Posts du compte « Modération » surlignés en rouge fidèle à RF1 ; pastilles de rôle du staff (Modérateur, Admin, SupAdmin, Dev, Architecte).

### Vue Forum ([#1129](https://github.com/ForumHFR/redface2/issues/1129)–[#1132](https://github.com/ForumHFR/redface2/issues/1132))

- Filtre mémorisé d'une catégorie à l'autre, recherche avec croix et sortie, sujets épinglés regroupés et séparés, bouton « + » qui ne recouvre plus la pagination.

### Citations & lecture ([#783](https://github.com/ForumHFR/redface2/issues/783), [#1193](https://github.com/ForumHFR/redface2/issues/1193), [#1188](https://github.com/ForumHFR/redface2/issues/1188), [#1138](https://github.com/ForumHFR/redface2/issues/1138))

- Badge « cité N fois » cliquable listant les citeurs ; feuilles citeurs/smileys plus stables ; plus de flash des libellés de la barre de navigation au démarrage.

---

## `0.50.1` — `internal` (dev) — 2026-09-01

### Corrigé

- **Deep links HFR retapés de nouveau honorés** ([#1203](https://github.com/ForumHFR/redface2/issues/1203)) — retaper le même lien après avoir navigué ailleurs déclenche désormais bien le changement d'onglet et la navigation vers le post, sans devoir tuer l'application. Les recréations d'Activity continuent de ne pas rejouer le lien déjà consommé.

---

## `0.50.0` — `internal` (dev) — 2026-09-01

### Ajouté

- **Ouvrir les liens dans une autre app** ([#1207](https://github.com/ForumHFR/redface2/issues/1207)) — nouvelle option de réglage **« toujours demander quelle app »** : quand elle est activée, les liens ouverts « dans le navigateur » (permalien d'un post, image, drapeau) passent par le sélecteur Android **« Ouvrir avec… »**, pour choisir une autre app que le navigateur par défaut à chaque fois (un autre navigateur, une app dédiée…). Redface 2 est exclu de la liste. Demandé par XaTriX.
- **Aide Firefox dans les réglages** ([#1184](https://github.com/ForumHFR/redface2/issues/1184)) — une phrase d'aide sous « Ouverture des liens HFR » explique le réglage Firefox (« ouvrir les liens dans les applications ») responsable du rebond des liens vers l'app, et renvoie vers l'option ci-dessus.

---

## `0.49.2` — `internal` (dev) — 2026-08-31

### Corrigé

- **Clore un sondage : bouton accessible depuis toutes les pages** ([#1206](https://github.com/ForumHFR/redface2/issues/1206)) — le bouton **« Clore ce sondage »** (#1201) n'apparaissait qu'en page 1 du topic. Il est désormais visible sur **toutes** les pages, comme le sondage lui-même : le droit de clore est déduit de la présence du lien natif « Clore la partie sondage » que HFR rend pour l'auteur du sujet sur chaque page (au lieu d'un proxy limité à la page 1). Durcissement associé ([#1204](https://github.com/ForumHFR/redface2/issues/1204)) : le ViewModel re-vérifie ce droit avant d'envoyer la clôture (fail-close). Signalé par XaTriX.

---

## `0.49.1` — `internal` (dev) — 2026-08-31

### Corrigé

- **Écriture HFR : plus de rejeu réseau des mutations** ([#1205](https://github.com/ForumHFR/redface2/issues/1205)) — les requêtes qui modifient le forum (publier/citer/éditer un message, créer un sujet, voter, clore un sondage, poser/retirer un drapeau, envoyer une image) passent désormais par un client réseau dédié où le retry automatique de connexion est désactivé (`retryOnConnectionFailure(false)`). Sans cela, une coupure réseau au mauvais moment (après que HFR a traité la requête mais avant la réception de la réponse) pouvait faire **rejouer** la requête : double message pour une réponse, ou faux échec affiché pour un vote/une clôture pourtant bien pris en compte. Les lectures conservent le retry. Aligne le code sur la spec (`protocol-hfr.md` : « aucun retry automatique » sur les mutations). Trouvé par la revue de promotion bêta.

---

## `0.49.0` — `internal` (dev) — 2026-08-31

### Ajouté

- **Clore un sondage depuis l'app** ([#1201](https://github.com/ForumHFR/redface2/issues/1201)) — le créateur d'un sujet peut désormais clore le sondage de son topic directement depuis l'application (jusqu'ici il fallait passer par le web). Un bouton **« Clore ce sondage »** apparaît sous le sondage, visible uniquement pour l'auteur du sujet tant que le sondage est ouvert ; une confirmation est demandée car l'action est **définitive** (plus personne ne peut voter, pas de réouverture). Contrat HFR `close_sondage.php` capturé live. Demandé par XaTriX.

---

## `0.48.3` — `internal` (dev) — 2026-08-31

### Corrigé

- **Barre de navigation basse : plus de « flash » des libellés au démarrage** ([#1138](https://github.com/ForumHFR/redface2/issues/1138)) — quand les libellés de la barre du bas étaient masqués (réglage #666), ils s'affichaient brièvement au lancement avant que la préférence (DataStore, asynchrone) ne se résolve et ne les masque. L'état initial est désormais semé par un miroir SharedPreferences lu **synchronement** à la construction du ViewModel (même pattern bootstrap que le thème et l'écran de démarrage), écrit à chaque changement et rempli en backfill quand la valeur DataStore se résout : plus de flash dès le prochain démarrage à froid (un dernier flash résiduel possible au tout premier lancement après mise à jour, le temps que le miroir se remplisse). Signalé par nicko.

---

## `0.48.2` — `internal` (dev) — 2026-08-31

### Corrigé

- **Feuilles (bottom sheet) : résidu d'oscillation à l'ancre haute** ([#1193](https://github.com/ForumHFR/redface2/issues/1193)) — après le fix `skipPartiallyExpanded` de 0.48.1, un fling vers le haut alors que la feuille est déjà pleine faisait encore déborder le settle à ressort M3 1.4.0. Ajout d'un clamp nested-scroll directionnel (`Modifier.clampSheetTopOverscroll`) sur le contenu des feuilles citeurs et picker smileys : absorbe la vélocité montante résiduelle à l'ancre haute, sans toucher au scroll normal ni au swipe-de-fermeture. (Route drag direct du handle non couverte → fix upstream material3 1.5.0, [#1196](https://github.com/ForumHFR/redface2/issues/1196). À confirmer sur device.)

---

## `0.48.1` — `internal` (dev) — 2026-08-31

### Corrigé

- **Feuilles (bottom sheet) : oscillation/rebond de l'animation d'ouverture** ([#1193](https://github.com/ForumHFR/redface2/issues/1193)) — la liste des citeurs et le picker de smileys persos rebondissaient en butée haute à l'ouverture. Cause : défaut Material 3 1.4.0 (`skipPartiallyExpanded = false`) + contenu haut/scrollable. Forcé `skipPartiallyExpanded = true` sur les deux feuilles + hauteur de contenu stabilisée côté citeurs. (À confirmer sur device.)
- **Vue Topic : saut de navigation tardif après tap sur un citeur** ([#1188](https://github.com/ForumHFR/redface2/issues/1188)) — un changement de page pendant la probe de résolution (≤ 3 s) pouvait arracher l'utilisateur à sa page. Garde générationnelle + annulation du job sur changement de page.

---

## `0.48.0` — `internal` (dev) — 2026-08-31

### Ajouté

- **Liste des citations d'un post (#783)** — le badge **« cité N fois »** d'un post devient cliquable : un tap ouvre une feuille listant les messages qui citent ce post (pseudo, date et heure, extrait), et un tap sur un citeur saute directement vers son message (avec la pile de retour existante). L'index inverse est servi nativement par HFR (endpoint `quote_only=1`), interrogé en anonyme (aucun drapeau marqué lu). La feuille gère les états chargement / vide / erreur et les profils supprimés. Note : la liste n'est pas forcément égale au compteur du badge (dédoublonnage côté serveur) — le titre reprend le compteur, le corps liste ce que le serveur renvoie. La pill cliquable ne gonfle pas la hauteur des cartes (densité préservée). Preuve visuelle Roborazzi (carte + feuille, light/dark/AMOLED).

---

## `0.47.0` — `internal` (dev) — 2026-08-30

### Ajouté

- **Ouverture correcte des liens HFR (#1032)** — chantier en trois volets. **Sortant** : « Ouvrir dans le navigateur » (permalien de post, sujet depuis les drapeaux, image) ne reboucle plus sur Redface 2 quand l'app est handler du domaine — ouverture directe du navigateur par défaut (résolu via un probe neutre, jamais l'URL HFR), repli sur un sélecteur excluant les variantes de l'app. **Entrant** : les liens HFR « jolis » partagés (`…-sujet_<post>_<page>.htm#tN`, la forme la plus courante) ouvrent désormais le bon sujet dans l'app (20 catégories mappées) en plus des formes `forumN.php` ; un lien HFR non routable (MP, profil, recherche, catégorie inconnue) part proprement au navigateur au lieu d'échouer en silence. **Réglage** : nouvelle ligne (section Réseau) affichant si Redface 2 est l'app par défaut pour les liens `forum.hardware.fr` (Android 12+), avec un raccourci vers l'écran système « Ouvrir par défaut » — l'association de domaine n'étant pas vérifiable automatiquement (domaine tiers, pas d'`autoVerify`), l'activation reste un opt-in manuel désormais découvrable.

---

## `0.46.1` — `internal` (dev) — 2026-08-30

### Ajouté

- **Sondages : état fermé, expiration, vote blanc et repli intelligent (#1170)** — les sondages **clos** sont reconnus (marqueur « Ce sondage est clos ») et affichent une pillule dédiée ; la **date d'expiration** (« Expire le … » / « A expiré le … ») est parsée et affichée ; le **vote blanc** est pris en charge à l'affichage (compteur « N vote blanc ») comme à l'écriture (bouton « Voter blanc », POST `vote.php` avec `sondage_submit=Voter` sans `reponse` — contrat capturé live). Nouveau réglage opt-in **« Déplier les sondages non répondus »** : quand le repli des sondages est actif, ceux où l'on peut encore voter restent dépliés. Radios mono désormais déselectionnables (le vote blanc reste atteignable). Persistance JSON (sans migration Room), preuve visuelle Roborazzi (clos / expiration / vote blanc, light/dark/AMOLED).

---

## `0.46.0` — `internal` (dev) — 2026-08-30

### Ajouté

- **Vote de sondage depuis l'app (#779)** — voter à un sondage d'un sujet : choix simple (radios) ou multiple (cases, avec borne « N choix maximum ») ; POST authentifié vers `vote.php`, puis rafraîchissement de la page vers les résultats. Réponses « vote pris en compte » / « déjà voté » gérées, sélection préservée en cas d'échec. Contrat capturé live (mono + multi, sans Referer). Couche domaine (`PollVoteForm`/parser de réponse/`HfrClient.submitPollVote`/`PollVoteRepository`/règle cache) + slice MVI + UI `TopicPollCard`. Résultats et sondages sans jeton restent en lecture seule. Preuve visuelle Roborazzi (light/dark/AMOLED).

---

## `0.45.2` — `internal` (dev) — 2026-08-29

Correctif du rendu « Modération » (retour device XaTriX).

### Corrigé

- **Header « Modération » resté bleu sur le dernier message lu** ([#1112](https://github.com/ForumHFR/redface2/issues/1112)) : un post du compte « Modération » qui est aussi le dernier message lu affichait sa barre de titre en bleu (surbrillance de position) au lieu du rouge. Le rouge de modération prime désormais sur la surbrillance de position — le header reste rouge.

---

## `0.45.1` — `internal` (dev) — 2026-08-29

Renforcement du rendu des posts « Modération » (retour dogfood XaTriX) : le fond rosé était trop discret pour un message de modération.

### Modifié

- **Posts « Modération » en rouge, façon RF1** ([#1112](https://github.com/ForumHFR/redface2/issues/1112)) : le fond rosé pâle est remplacé par le rendu de Redface 1 — **tout le post en rouge, texte blanc** (header rouge soutenu, corps rouge, citations/spoiler/code en rouge médian, liseré rouge autour du post). Beaucoup plus visible. Coexiste avec la surbrillance de vos propres citations (qui reste bleutée quand le post est le vôtre). Topic et MP, thèmes clair / sombre / AMOLED.

---

## `0.45.0` — `internal` (dev) — 2026-08-28

Modération et rôles du staff dans la lecture des posts (topic et messages privés). Demandé par XaTriX.

### Ajouté

- **Fond rosé sur les posts du compte « Modération »** ([#1112](https://github.com/ForumHFR/redface2/issues/1112)) : les messages postés par le compte partagé « Modération » sont surlignés en rosé sur tout le post, comme sur HFR web / Redface 1, détecté structurellement (classe HTML `messageModo`). Actif par défaut, sans réglage. Coexiste avec la surbrillance EgoQuote (le ego reste bleuté). Topic et MP.

- **Pastilles de rôle du staff** ([#221](https://github.com/ForumHFR/redface2/issues/221)) : une pastille (Modérateur, Admin, SupAdmin, Dev, Architecte) s'affiche à côté du pseudo des membres du staff HFR qui s'expriment sous leur propre nom, distincte du fond rosé « Modération ». Alimentée par l'annuaire staff (1 requête, best-effort, cache 24 h). Topic et MP.

### Interne

- Socle hybride du rôle d'auteur ([#1158](https://github.com/ForumHFR/redface2/issues/1158), PR A de #1112/#221) : annuaire staff par pseudo + rôle par profil, sans UI.
- Parser du formulaire de vote de sondage ([#779](https://github.com/ForumHFR/redface2/issues/779), lot 1/3), sans écriture live.

---

## `0.44.0` — `internal` (dev) — 2026-08-27

Polish de la Vue Forum (liste des sujets d'une catégorie) : recherche, pagination, sujets épinglés et mémorisation du filtre. Demandé sur le fil TU (Tronklou, kikou2419).

### Ajouté

- **Mémoriser le dernier filtre de la Vue Forum** ([#1132](https://github.com/ForumHFR/redface2/issues/1132)) : le choix Tout / Participé / Lus / Favoris est conservé et réappliqué en changeant de catégorie, sans réglage à configurer. Rétabli à « Tout » à la déconnexion, sans effacer la préférence mémorisée.

- **Effacer et quitter la recherche** ([#1130](https://github.com/ForumHFR/redface2/issues/1130)) : le champ de recherche d'une catégorie a maintenant une croix d'effacement du texte et une flèche de sortie (le retour système quitte aussi la recherche), au lieu de devoir vider le champ caractère par caractère.

### Modifié

- **Sujets épinglés distincts** ([#1129](https://github.com/ForumHFR/redface2/issues/1129)) : les sujets épinglés sont regroupés en tête et séparés des sujets normaux par un séparateur « Autres sujets », avec un badge de statut plus lisible (fond tonal) placé avant le titre. La liste des vues « Mes drapeaux » (Participé/Lus/Favoris) reste plate.

### Corrigé

- **Le bouton « + » ne recouvre plus « Suivant »** ([#1131](https://github.com/ForumHFR/redface2/issues/1131)) : la liste réserve la place du bouton flottant de création de sujet, de sorte que le bouton « Suivant » de la pagination reste atteignable — en résultats de recherche comme sur la dernière page d'une catégorie.

---

## `0.43.0` — `open` (bêta) — 2026-08-25

Promotion bêta du chantier de **parité de lecture Sujet ↔ Conversations privées** ([#1040](https://github.com/ForumHFR/redface2/issues/1040)), livré en dev de `0.42.0` à `0.42.8`.

Les conversations privées lisent désormais avec la même surface que les sujets : même carte, mêmes gestes, même chrome de pagination, mêmes affordances.

### Ajouté

- **Zoom pincé, balayage de page, double-tap pour rafraîchir, tirer-pour-rafraîchir** dans les conversations privées, sur les moteurs partagés avec les sujets. Pendant un zoom, les autres gestes sont **désarmés**, pas seulement leur effet.

- **Le chrome de pagination des sujets** : sélecteur de page en barre, cluster de boutons flottants dont l'appui long saute à la première ou à la dernière page.

- **La position de lecture de chaque page est retrouvée** en revenant dessus. L'atterrissage est arbitré : message cité explicite, puis position mémorisée, puis haut de page.

- **Citer plusieurs messages d'un coup**, avec un panier et une affordance directe au pied de chaque carte — comme dans les sujets.

- **Le menu d'un message s'ouvre par le `⋯` de l'en-tête.** L'appui long sur la carte ne fait plus rien : il levait deux gestes à la fois, la sélection de texte et le menu.

- **Liste noire, EgoQuote/EgoPost, pleine largeur, densité, signatures, marqueur d'édition** : les préférences de lecture des sujets s'appliquent aux messages privés.

- **Cache disque des conversations privées**, opt-in, **désactivé par défaut** — la seule fonction qui écrit vos messages privés sur le disque. Désactiver efface immédiatement, et les octets sont réellement écrasés.

### Corrigé

- **Les images des conversations privées ne sont plus écrites sur le disque** et ne survivent plus à la déconnexion.
- **Le saut vers un message cité fonctionne en authentifié**, sujets compris.
- Le préchargement des pages voisines est **borné** : jamais depuis la liste, jamais sur disque.

### Interne

- Migration de schéma 16 → 17, **irréversible sans désinstallation**, sans écriture de données.
- Matrice de parité : **29 fonctions livrées sur 32**, 2 impossibles côté serveur, 1 en attente de preuve.

---

## `0.42.8` — `internal` (dev) — 2026-08-25

Lot 7 du chantier de parité de lecture Sujet ↔ Conversations privées ([#1040](https://github.com/ForumHFR/redface2/issues/1040), lot [#1097](https://github.com/ForumHFR/redface2/issues/1097)) : le cache disque des conversations privées, **désactivé par défaut**.

### Ajouté

- **Garder les conversations privées en cache sur l'appareil** ([#1097](https://github.com/ForumHFR/redface2/issues/1097)), nouveau réglage dans « Messages privés », **désactivé par défaut**. Activé, il permet d'afficher immédiatement une page déjà lue, même après avoir fermé l'application — la page s'affiche à titre **provisoire** et le rechargement réseau reste obligatoire.

  **C'est la seule fonction de l'application qui écrit le contenu de vos messages privés sur le disque de l'appareil**, d'où le défaut à « désactivé » et la confirmation explicite avant activation. Le réglage vaut pour **tous les comptes** utilisés sur l'appareil.

  **Désactiver efface immédiatement.** La déconnexion et le changement de compte effacent aussi les données du compte sortant. L'effacement ne se contente pas de supprimer les lignes : les octets sont réellement écrasés dans le fichier de base de données — décision documentée en [ADR-018](https://forumhfr.github.io/redface2/adr/018-mp-cache-disque-opt-in). Si un effacement échoue, la fonction se verrouille en lecture comme en écriture et réessaie au démarrage suivant, plutôt que de se réactiver silencieusement.

  Le préchargement des pages voisines n'écrit **jamais** sur le disque, réglage activé ou non.

### Interne

- **Migration de schéma de base de données 16 → 17** ([#1135](https://github.com/ForumHFR/redface2/issues/1135)). Elle est **irréversible sans désinstallation** : une fois la base migrée, revenir à un binaire antérieur demande de réinstaller l'application. **Aucune donnée n'est écrite** par cette migration — les tables ajoutées restent vides tant que le réglage ci-dessus n'est pas activé.

- Outillage de capture des preuves serveur manquantes du chantier ([#1107](https://github.com/ForumHFR/redface2/issues/1107)) : quatre cas ajoutés au script de capture, dont un contrôle positif qui était structurellement inopérant depuis sa livraison.

---

## `0.42.7` — `internal` (dev) — 2026-08-25

Lot 6 du chantier de parité de lecture Sujet ↔ Conversations privées ([#1040](https://github.com/ForumHFR/redface2/issues/1040), lot [#1103](https://github.com/ForumHFR/redface2/issues/1103)) : les conversations privées reçoivent les affordances de lecture qui leur manquaient encore.

### Ajouté

- **Les conversations privées retrouvent la position de lecture de chaque page** ([#1103](https://github.com/ForumHFR/redface2/issues/1103)). Revenir sur une page déjà lue reprend là où on s'était arrêté, au lieu de remonter en haut. L'atterrissage est arbitré : un message cité explicite l'emporte sur la position mémorisée, qui l'emporte sur le haut de page. La position vit uniquement en mémoire, le temps de la session d'affichage — rien sur disque, tout purgé à la déconnexion.

- **Les conversations privées ont le chrome de pagination des sujets** ([#1103](https://github.com/ForumHFR/redface2/issues/1103)) : sélecteur de page en barre, et cluster de boutons flottants dont l'appui long saute à la première ou à la dernière page. Les rangées de boutons inline disparaissent.

- **La carte d'un message privé a les affordances de la carte de sujet** ([#1117](https://github.com/ForumHFR/redface2/issues/1117), [#1102](https://github.com/ForumHFR/redface2/issues/1102)) : le menu s'ouvre par le `⋯` de l'en-tête, et l'ajout au panier de citations est une affordance directe au pied de la carte.

  **L'appui long sur la carte ne fait plus rien**, par parité stricte avec les sujets. Il levait jusqu'ici deux gestes d'un coup — la barre de sélection Android *et* la feuille de menu.

- **Le double-tap rafraîchit une conversation privée**, comme dans les sujets ([#1103](https://github.com/ForumHFR/redface2/issues/1103)).

### Corrigé

- **Le balayage horizontal de page des conversations privées est durci au niveau de celui des sujets** ([#1103](https://github.com/ForumHFR/redface2/issues/1103), [#936](https://github.com/ForumHFR/redface2/issues/936), [#752](https://github.com/ForumHFR/redface2/issues/752)) : glissement de la page sortante, annulation dès qu'un second doigt se pose, et zone morte le long des bandes système. Quand la page visée n'est pas en cache, la page courante reste lisible sous l'indicateur au lieu de glisser dans le vide, et un échec réseau laisse le geste réarmable.

### Interne

- Correction des affirmations périmées des pages de specs et câblage aux issues correspondantes ([#1115](https://github.com/ForumHFR/redface2/issues/1115)).

---

## `0.42.6` — `internal` (dev) — 2026-08-18

### Ajouté

- **Citer plusieurs messages d'une conversation privée à la fois** ([#1074](https://github.com/ForumHFR/redface2/issues/1074), chantier de parité [#1040](https://github.com/ForumHFR/redface2/issues/1040)). Le menu d'un message permet de l'ajouter à un panier de citations, et un bouton « Citer N » ouvre l'éditeur avec toutes les citations. Appui long pour vider le panier. Un message masqué par la liste noire quitte le panier automatiquement.

- **Le zoom pincé fonctionne dans les conversations privées** ([#1040](https://github.com/ForumHFR/redface2/issues/1040) lot 6). Le moteur est désormais partagé avec les sujets, à rendu identique au pixel près. Pendant un zoom, le défilement, le balayage de page et le tirer-pour-rafraîchir sont suspendus — le geste lui-même est désarmé, pas seulement son effet.

- **Appuyer sur l'en-tête d'une citation amène au message cité**, dans les conversations privées ([#1074](https://github.com/ForumHFR/redface2/issues/1074)). La page se charge si nécessaire, puis l'atterrissage se fait sur le bon message.

### Corrigé

- **Les images des conversations privées ne sont plus écrites sur le disque de l'appareil** ([#1096](https://github.com/ForumHFR/redface2/issues/1096)). Elles l'étaient jusqu'ici par défaut, et **survivaient à la déconnexion**. La déconnexion et le changement de compte vident désormais le cache d'images — celui des sujets publics aussi, faute de pouvoir distinguer les entrées déjà écrites.

  Conséquence visible : enregistrer une image d'un message privé la retélécharge au lieu de la lire sur le disque.

- **Le saut vers un message cité fonctionnait pour personne de connecté**, sujets compris ([#625](https://github.com/ForumHFR/redface2/issues/625)). Le lien servi en mode authentifié n'a pas la forme du lien public, et il n'était pas reconnu.

- Un chargement de conversation qui n'aboutissait ni en contenu ni en erreur laissait un indicateur sans issue ; il propose maintenant de réessayer ([#1086](https://github.com/ForumHFR/redface2/issues/1086)).

---

## `0.42.5` — `internal` (dev) — 2026-08-16

### Ajouté

- **Les conversations privées gardent leurs pages en mémoire et préchargent les pages voisines** ([#1080](https://github.com/ForumHFR/redface2/issues/1080), chantier de parité [#1040](https://github.com/ForumHFR/redface2/issues/1040)). Revenir sur une page déjà lue l'affiche immédiatement au lieu de repartir en réseau, et la page suivante ou précédente est chargée d'avance pendant la lecture. Le cache vit uniquement en mémoire : rien sur disque, rien qui survive à la fermeture de l'app, et tout est purgé à la déconnexion comme au changement de compte.

  Le préchargement est **borné** : uniquement les pages adjacentes de la conversation ouverte et affichée, jamais depuis la liste. Prélire une conversation non ouverte effacerait un non-lu que personne n'a vu, et retirerait l'utilisateur de la liste « pas lu par » des autres participants d'un MultiMP.

### Corrigé

- **Quitter un écran interrompt réellement ses requêtes réseau en cours** ([#1079](https://github.com/ForumHFR/redface2/issues/1079)). L'annulation s'arrêtait jusqu'ici à la coroutine sans atteindre la requête elle-même, qui continuait jusqu'à la réponse du serveur. Sans conséquence visible sur les sujets publics, mais c'est la condition qui borne le préchargement des conversations privées.

### Interne

- Outillage de capture des preuves serveur manquantes du lot 4 ([#1082](https://github.com/ForumHFR/redface2/issues/1082), [#1084](https://github.com/ForumHFR/redface2/issues/1084)).

---

## `0.42.4` — `internal` (dev) — 2026-08-16

### Ajouté

- **Citer un message dans une conversation privée** : l'action « Citer » apparaît dans le pied de chaque message et ouvre l'éditeur avec la citation déjà en place ([#1074](https://github.com/ForumHFR/redface2/issues/1074), chantier de parité [#1040](https://github.com/ForumHFR/redface2/issues/1040)). Le serveur exposait ce lien sur les pages `cat=prive` depuis toujours ; c'est l'app qui n'en faisait rien. Le contrat a été mesuré avant d'être implémenté (spike [#1041](https://github.com/ForumHFR/redface2/issues/1041)) et le texte de citation renvoyé par HFR est réutilisé verbatim, jamais reconstruit localement.

  **Limitation en MultiMP (DT)** : les deux formulaires de réponse DT capturés portent un champ que la validation de citation rejette. En DT, l'action est donc masquée ou échoue explicitement, tant que le formulaire de citation DT n'a pas été capturé. La citation multiple reste absente des deux.

### Interne

- La carte de message MP a désormais un **contrôle visuel** (capture Roborazzi record-only à 360 dp), que la surface de lecture privée n'avait pas — c'est ce trou qui avait laissé partir en `0.42.2` un bandeau d'identité décalé vers le bas.

---

## `0.42.3` — `internal` (dev) — 2026-08-16

### Ajouté

- **Les pseudos de la poignée de créateurs de Redface 2 recensés dans la liste statique embarquée sont désormais dorés dans les conversations privées**, comme dans les sujets ([#1060](https://github.com/ForumHFR/redface2/issues/1060), chantier de parité [#1040](https://github.com/ForumHFR/redface2/issues/1040)).

### Corrigé

- **Le contenu du bandeau d'identité des cartes MP était décalé vers le bas depuis son arrivée en 0.42.2 ; il est désormais recentré verticalement.** Ce défaut a été constaté par **XaTriX** sur son téléphone, alors que ni les tests ni les relectures ne l'avaient vu.

### Interne

- `CreatorPseudoText` est promu dans `:core:ui` en feuille de rendu doré constante, partagée entre Topic et MP ; la détection des créateurs reste à la charge de l'appelant.
- Contrat d'accessibilité du slot de pseudo : lorsqu'il est fourni, le pseudo porte lui-même le `heading` du message ; l'en-tête n'en ajoute aucun autour afin d'éviter un doublon.

## `0.42.2` — `internal` (dev) — 2026-08-16

### Ajouté

- **Un appui long sur un message privé ouvre désormais un menu** ([#1051](https://github.com/ForumHFR/redface2/issues/1051)) : copier le texte, ouvrir le profil de l'auteur, ou le bloquer et le débloquer. La réserve de la 0.42.1 est donc levée : il n'est plus nécessaire de passer par un sujet pour bloquer un auteur depuis une conversation privée.
- **Les cartes de messages privés affichent désormais le même bandeau d'identité teinté que les posts de sujet**, en tête de carte.
- **Le menu contextuel d'un message de sujet propose désormais « Copier le texte »** ([#1051](https://github.com/ForumHFR/redface2/issues/1051)).

### Interne

- Un audit slot par slot a confirmé que le bandeau d'identité était le seul écart visuel non tracé entre les cartes Topic et MP : la matrice de parité suit les capacités, pas la composition de la carte. Sa teinte reste fixe et indépendante d'EgoPost, comme côté sujet.
- Le marqueur d'édition et le compteur de citations sont câblés dans la carte et le menu MP, mais restent invisibles : les pages MP observées ne fournissent pas ces données.

## `0.42.1` — `internal` (dev) — 2026-08-15

### Ajouté

- **Les conversations privées suivent désormais le mode pleine largeur quand il est activé** ([#1050](https://github.com/ForumHFR/redface2/issues/1050)). Ce réglage reste désactivé par défaut : la présentation ne change donc pas tant que vous ne l'activez pas.
- **EgoPost donne désormais un fond distinct à vos propres messages privés, et EgoQuote met en évidence les citations qui vous reprennent** ([#1050](https://github.com/ForumHFR/redface2/issues/1050)). Ces deux réglages, indépendants et déjà activés par défaut, s'appliquent maintenant aussi aux MP.
- **Les auteurs inscrits dans votre liste noire sont désormais masqués dans les conversations privées, y compris lorsqu'un tiers les cite** ([#1050](https://github.com/ForumHFR/redface2/issues/1050)). Pour bloquer un auteur depuis un message, il faut encore passer par un sujet : le menu de message n'existe pas encore côté MP.

### Interne

- Une bascule directe de compte purge désormais l'état privé de la conversation avant de charger le nouveau compte. Auparavant, si ce chargement échouait, le contenu du compte précédent pouvait rester affiché.
- Le rendu des signatures est câblé dans la carte MP, mais les pages HFR observées ne fournissent aucune signature : aucun affichage en conditions réelles n'est donc revendiqué.
- La matrice de parité [#1040](https://github.com/ForumHFR/redface2/issues/1040) rattache quatre lignes jusque-là orphelines aux composants qui les portent réellement.

## `0.42.0` — `internal` (dev) — 2026-08-15

### Ajouté

- **Un appui long sur une image d'un message privé ouvre désormais le menu contextuel** ([#1051](https://github.com/ForumHFR/redface2/issues/1051)) : enregistrer l'image, copier son URL ou l'ouvrir dans le navigateur, alors qu'aucune action n'était proposée auparavant.
- **Les conversations privées suivent désormais le préréglage de densité du lecteur** ([#1042](https://github.com/ForumHFR/redface2/issues/1042)) : leurs gouttières et leur inset haut ne restent plus figés à 16 dp ; la gouttière du corps mesure 12 dp avec le préréglage Comfort.
- **Le texte d'un message privé est sélectionnable et copiable**, comme dans un sujet ([#1042](https://github.com/ForumHFR/redface2/issues/1042)).
- **Un tap sur l'avatar ou le pseudo d'un message privé ouvre le profil**, quand la page expose le lien ([#1042](https://github.com/ForumHFR/redface2/issues/1042)).

### Corrigé

- **Le dernier message d'une conversation et sa rangée de pagination passaient sous le bouton flottant « Répondre »** ([#1046](https://github.com/ForumHFR/redface2/issues/1046)). La liste réserve désormais le dégagement nécessaire.

### Interne

- Le chantier de parité de lecture [#1040](https://github.com/ForumHFR/redface2/issues/1040) rend explicite une dette jusque-là invisible : entre le 20 juin et le 12 août, 74 commits ont touché la surface Topic contre 7 pour les MP, sans document pour tracer l'écart. Une matrice ancrée au code et à des fixtures réelles suit désormais chaque fonction.
- La carte `ReadingPostCard` et le menu d'image ont été promus dans `:core:ui` pour servir Topic et MP ; les contrats de citation MP reposent sur des fixtures réduites, et le modèle expose une projection texte complète du contenu des posts.

---

## `0.41.0` — `open` (beta) — 2026-08-11

Promue en bêta le 11/08 sans changement de `versionName` : le lot dev 0.41.0 du 10/08 part tel quel
sur le canal public. La garde de ship compare le `versionName` à la **précédente bêta** (0.40.0), pas
au plus haut tag, précisément pour permettre cette promotion à l'identique.

### Ajouté

- **EgoQuote met en évidence les citations qui reprennent directement un de vos messages** et **EgoPost applique un fond distinct à vos propres messages** ([#874](https://github.com/ForumHFR/redface2/issues/874)). Les deux réglages sont activés par défaut, indépendants, et leur cumul reste visible quand un de vos messages contient une auto-citation.

### Interne

- La détection EgoPost se fie au pseudo de la session authentifiée et ignore le bit `isOwnPost` persisté, qui peut survivre à un changement de compte. EgoQuote ne marque que le premier niveau de citation : les citations imbriquées restent neutres.
- La palette fournit des aplats opaques dédiés aux thèmes clair, sombre et AMOLED. Une surcharge du conteneur de carte conserve l'EgoPost en mode pleine largeur sans réintroduire les limites visuelles du mode cartes.

---

## `0.40.0` — `open` (beta) — 2026-08-06

Promotion en bêta du lot dev 0.38.0 → 0.39.1 : sélecteur de smileys (#989), correctifs
de drapeaux (#638) et favori posé sur un message (#986).

### Ajouté

- **Le sélecteur de smileys affiche 5 colonnes sur tous les téléphones**, et les smileys perso du format dominant (`70×50`) atteignent enfin leur taille d'origine — 61×44 dp contre 44×31 avant ([#989](https://github.com/ForumHFR/redface2/issues/989), demandé par **XaTriX**). La politique de colonnes a basculé d'un « minimum de cellule » vers une **largeur de cellule cible**, seule forme qui tienne la promesse indépendamment de la densité.
- **Délimiteur de cellule réglable** dans Réglages → Affichage : aucun (défaut), liseré par cellule, ou séparateurs continus. Il aide à repérer une vignette dans un corpus très hétérogène et ne change **pas** la taille des smileys — le preset qui agrandissait les petits a été écarté parce qu'il faisait promettre au picker une taille que le message ne respecte pas.
- **« Mettre un favori HFR ici »** dans le menu contextuel d'un message ([#986](https://github.com/ForumHFR/redface2/issues/986), demandé par **thibw**). L'action est au niveau du message et non du sujet parce que le favori HFR s'ancre sur une position. Le libellé devient **« Déplacer le favori HFR ici »**, avec confirmation, quand le sujet porte déjà un favori : HFR n'en conserve qu'un par sujet et n'offre pas d'undo, donc poser ailleurs remplace le repère existant.

### Corrigé

- **Un sujet dont le dernier message lu terminait une page s'ouvrait sur cette page, pas sur la suivante** ([#638](https://github.com/ForumHFR/redface2/issues/638), signalé par **XaTriX**). Le champ `last_position` de l'API était bien désérialisé mais sa valeur jetée : impossible de savoir que la lecture s'était arrêtée en bas de page. Le raccourci « 1er non-lu » de l'appui long souffrait du même défaut ; les deux chemins partagent désormais une règle unique.
- **L'onglet Favoris pouvait ignorer un favori tout juste posé** pendant 30 secondes : la réconciliation de cache ne marquait que les lignes déjà présentes, donc un premier favori sur un sujet sans drapeau ne mettait rien à jour.
- Régression de la promotion elle-même, trouvée en code review : la borne haute de la page à ouvrir avait disparu, et une ligne de cache périmée pouvait viser une page au-delà de la dernière.

## `0.39.1` — `internal` (dev) — 2026-08-06

### Corrigé

- **Le sélecteur de smileys affichait 6 colonnes chez la majorité des utilisateurs** ([#989](https://github.com/ForumHFR/redface2/issues/989), signalé par **XaTriX**). Le preset livré en 0.39.0 annonçait 5 colonnes : il ne les donnait que sur **360 dp**, la largeur du seul appareil sur lequel le spike avait été mesuré — et un écran étroit. La politique de « minimum de cellule » (`Adaptive(56.dp)`) prenait une 6ᵉ colonne dès ~372 dp, donc sur 384–430 dp.
- **Le ratio 7:5 du corpus était inopérant sur TOUS les téléphones**, défaut trouvé au gate et invisible à l'usage : `cellHeight = max(cellWidth / 1.4, 48.dp)` ne dépasse le plancher tactile qu'au-delà d'une cellule de 67,2 dp, jamais atteinte en portrait avec l'ancienne politique — pas même sur un S10e (65,33 / 1,4 = 46,7). `capHeight` restait donc à 44 dp, **identique à avant #989**, le format dominant `70×50` était inatteignable et le paramètre `cellAspectRatio` ne faisait rien. Tout le gain de 0.39.0 venait du seul déblocage du cap en largeur.

Le « minimum de cellule » est remplacé par une **largeur cible dérivée du format dominant** (`max(70 + inset, (50 + inset) × ratio)`), résolue en pixels entiers, encadrée par un plancher de colonnes (5 dès 324 dp de largeur **disponible**, 4 en dessous) et un plafond au minimum tactile. Toutes les valeurs sont lues depuis le spec, jamais en dur — le mode séparateurs et les presets du banc de test mutent ces champs et casseraient en silence sinon. Résultat : **5 colonnes de 360 à 430 dp**, dominant à sa taille **native dès 411 dp**, S10e inchangé, et paysage à 9 colonnes.

- **Plafond de largeur du sélecteur porté de 640 à 840 dp** : la valeur par défaut de Material 3 convient à une feuille de texte, pas à une grille visuelle — elle bridait le paysage à 624 dp. Pas de levée totale : sur une tablette de 1280 dp, cela donnerait des rangées de ~15 vignettes, centre hors zone de pouce.
- **Compensation du mode « quadrillage » rendue structurelle** : les colonnes se résolvent avec l'écart nominal et l'écart de rendu n'entre que dans la largeur de cellule. L'ancienne forme mutait le spec et portait un biais de numérateur masqué par la division entière.

### Rectification du changelog 0.39.0

L'entrée précédente annonçait « 5 colonnes » et « surface doublée » comme résultats généraux. Les deux ne valaient qu'à 360 dp : le facteur de surface tombait à ×1,57 sur un Pixel 7. Corrigé par la présente version.

### Interne

- `round` plutôt que `floor` dans le solveur est un arbitrage **assumé et documenté** : il garantit les 5 colonnes mais peut rétrécir le dominant jusqu'à ~10 % sous son natif sur écran étroit ; `floor` garantirait le natif au prix de 4 colonnes sur un 360 dp. Tranché par XaTriX en faveur de la densité.
- **Le garde-fou qui manquait** : une matrice de 8 écrans réels est désormais pinnée. Un balayage de 7 densités × 115 largeurs existait déjà… pour le minimum tactile, mais aucun test ne vérifiait le nombre de colonnes — le garde-fou visait la mauvaise propriété. `SmileyCellImageSizeTest` passe de 21 à 27 cas.
- Chaîne de production : cahier des charges rédigé par **Claude Fable 5** (matrice recalculée par script), implémentation par **GPT-5 Codex** en worktree isolé, relecture par **Claude Opus 5**, gate final par **Claude Fable 5** — conformité vérifiée valeur par valeur contre un solveur de référence, plus un balayage de ~10 000 largeurs × 7 densités sans violation du minimum tactile.

---

## `0.39.0` — `internal` (dev) — 2026-08-04

### Modifié

- **Sélecteur de smileys : les perso sont bien plus grands** ([#989](https://github.com/ForumHFR/redface2/issues/989), demande **XaTriX**, retour initial de **nicko**). La grille tombait sur 6 colonnes de 48 dp avec un cap image de 44 dp en dur. Or le corpus perso est massivement **paysage 7:5** — `70×50` pèse **31 %** des 74 perso du top 100 HFR mesurés — donc une cellule *carrée* capait ce format sur la largeur en laissant 17 dp de hauteur morts. Les défauts passent au **preset « E »** : cellule au ratio du corpus, 5 colonnes de 65,33×48 dp, marges 8, écart 4, cap 61,33×44. Le format dominant passe de 44×31 à **61×44, surface doublée**, et sature les deux axes à la fois — plus rien n'est gaspillé. Coût : 3 vignettes visibles en moins, contre 18 pour le même gain en cellule carrée. La **règle** de calcul est inchangée, seuls les défauts bougent : un test rejoue l'ancienne géométrie pour le prouver.

### Ajouté

- **Réglage « Délimiteur du sélecteur de smileys »** (Affichage) : aucun (défaut), contour, ou quadrillage. Persisté en DataStore, sur le modèle du profil d'agrandissement des GIF ([#973](https://github.com/ForumHFR/redface2/issues/973)) — enum de domaine, lecture tolérante, mise à jour optimiste avec rollback, `CompositionLocal` semé par le thème (le sélecteur est ouvert depuis quatre écrans).

### Rejeté, et tracé

- **Un plafond d'upscale ×1,5 des petits smileys (preset « F ») est refusé.** Testé sur device puis écarté sur objection de **XaTriX**, confirmée par arbitrage **GPT-5 Codex** : le facteur est nécessairement **non uniforme** — les smileys déjà au cap ne bougent pas, seuls les petits grandissent. Le sélecteur promettait alors une taille que le message ne respecte pas, au moment précis où l'utilisateur choisit. Et l'upscale uniforme est impossible dans une cellule bornée (débordement, ou moins de colonnes, ou un zoom qui ment quand même). `persoScaleCeiling = 1` est désormais **pinné par un test qui cite ce refus**. La piste retenue à la place — aider la sélection sans toucher la taille — est tracée en [#1022](https://github.com/ForumHFR/redface2/issues/1022) (loupe à l'appui long).

### Interne

- Développement à deux mains : couche domain+data par **GPT-5 Codex**, couche UI et géométrie par **Claude Opus 5**. Gate final **Claude Fable 5**, deux bloquants trouvés : (1) l'option « Quadrillage » était **inopérante en production** — des traits continus n'existent que si les cellules sont accolées, et la neutralisation de l'écart ne vivait que dans le banc de test debug, donc le réglage aurait affiché des tirets disjoints ; (2) trois fakes de `UserPreferencesRepository` manquaient dans `feature:editor` et `feature:flags`, CI rouge à la clé.
- Artefact de décision (7 géométries, captures device réelles) : https://forumhfr.github.io/artifacts/smileys-picker-989/
- 1963 tests verts sur `core:ui`, `core:data`, `feature:settings`, `feature:topic`, `feature:editor`, `feature:flags` et `app`.

---

## `0.38.1` — `internal` (dev) — 2026-08-04

### Ajouté

- **« Mettre un favori ici » dans le menu contextuel d'un message** ([#986](https://github.com/ForumHFR/redface2/issues/986), demande **thibw**) : l'action est au niveau du MESSAGE et pas du sujet, parce que `addflag.php` ancre le favori sur une position — le title du bouton HFR lui-même dit « Mettre un favori sur cette position pour y revenir plus tard ». Le `ref` attendu n'est pas recalculé : `Post.quoteRef` porte déjà la valeur émise par HFR dans la toolbar du message (parsée depuis #146, persistée Room v5). Le dériver d'un index de liste serait faux dès la page 2, où le rappel « Reprise du message précédent » porte `ref=0` et ne consomme pas de rang — contrat désormais documenté dans le KDoc de `quoteRef`, qui le déclarait opaque. Aucun undo côté HFR, les libellés n'en promettent pas.

### Interne

- Gate Codex en trois passes, **cinq défauts trouvés dont quatre bloquants**, aucun détectable par la CI, detekt, lint ou les tests initiaux : (1) `Topic.subcat` peut valoir le sentinel `SUBCAT_UNKNOWN` (-1) que le `require` de `FlagAddContext` rejette — l'IAE partait hors du `runCatching` et crashait l'écran ; (2) la position était ancrée sur `request.page`, qui n'est pas la page affichée pendant un changement de page ni en recherche intra-topic — favori posé **silencieusement** sur une page non regardée ; (3) l'entrée s'affichait sur les rappels de page (`quoteRef = 0`) pour échouer à coup sûr ; (4) le post sélectionné survivant à un changement de page, l'action appariait un post périmé avec la page courante ; (5) une `CancellationException` encapsulée dans un `Result.failure` était rapportée comme échec utilisateur.
- Un test annonçant un changement de page sans appeler `switchToPage()` — donc ne prouvant rien — a été remplacé par le scénario réel.
- 121 tests verts sur `TopicViewModelTest`, dont 6 sur cette action.

---

## `0.38.0` — `internal` (dev) — 2026-08-04

### Corrigé

- **Drapeaux — passage à la page suivante quand le dernier lu est en bas de page** ([#638](https://github.com/ForumHFR/redface2/issues/638), retours **thony94** et **MisterDams**) : le tap sur une ligne ouvrait `flag.lastReadPage`, donc quand le dernier message lu était le dernier de sa page et qu'une page suivante existait, l'app rouvrait la page déjà lue avec le message en bas. `lastReadPage + 1` n'était pas le correctif : un arrêt en milieu de page aurait fait sauter les non-lus restants. Le discriminant est REST `last_position` (index global 1-based du dernier message lu) — **déjà désérialisé, mais dont seule la nullité était lue**, la valeur étant jetée. Nouveau `Flag.pageToOpen()` : n'avance que si `last_position % postsPerPage == 0` ET que la page déduite égale `lastReadPage`. Conservative par construction — toute incertitude (pas de non-lu, dernière page, `last_position` absent/`0`/incohérent, dernier lu supprimé [#394](https://github.com/ForumHFR/redface2/issues/394)) retombe sur le comportement précédent : on peut ne pas avancer, on ne saute jamais un message. Décision prise avant navigation, pour ne pas rejouer le flash de [#477](https://github.com/ForumHFR/redface2/issues/477). Aucune bannière à construire : HFR ouvre la page N+1 sur un rappel « Reprise du message précédent ».
- **Drapeaux — « 1er non-lu » sautait un message** (trouvé en corrigeant #638) : le raccourci d'appui long rendait `lastReadPage + 1` dès qu'il y avait du non-lu. Sur la fixture `rest_cat23_participated.json` (`last_position` 479, page 12, 541 messages) il envoyait en page 13 alors que le message 480 n'était pas lu. Les deux chemins partagent désormais la même règle.

### Ajouté

- **Couche protocole pour poser un favori depuis l'app** ([#986](https://github.com/ForumHFR/redface2/issues/986), demande **thibw**) : `HfrClient.addFlag`, `FlagAddContext`, `FlagAddResult`, `FlagAddResponseParser` et `FlagRepository.addFlag`. Contrat `addflag.php` relevé en live : `ref` est le rang 1-based du message dans sa page, `owntopic` est ignoré par HFR (addflag ne pose que des favoris, cyan/red étant automatiques). **Pas encore d'entrée UI** — le point d'entrée et le choix du message d'ancrage restent à cadrer.

### Interne

- Migration Room 15 → 16 : `flag_topics.lastPosition` (nullable) et `flag_topics.postsPerPage` (`DEFAULT 40`, issu de `results_per_page` par sujet — pas un 40 en dur, le serveur normalise et l'option de profil `topicpp` existe).
- KDoc de `TopicSummary.lastReadPage` corrigé : `last_position` est un index global, pas un offset dans la page.
- Relectures croisées : cadrage et review par **GPT-5 Codex**, gate final par **Claude Fable 5**. Trois bloquants trouvés avant merge — trois fakes non compilables (`addFlag` abstraite), les 14 tests de migration cassés par le bump en v16 (`addMigrations` s'arrêtait à 14→15) et le recoupement `lastPosition`/`lastReadPage` manquant.
- 1495 tests verts sur `core:model`, `core:database`, `core:data`, `core:network`, `core:parser`, `feature:flags`, `feature:topic`, `app`.

---

## `0.37.0` — `open` (beta) — 2026-08-01

**Promotion bêta** — première version proposée aux testeurs du canal ouvert depuis la 0.18.0.
Cette entrée synthétise la série dev 0.19.0 → 0.36.1 ; les entrées détaillées ci-dessous restent
la source des changements et correctifs intermédiaires.

### Ajouté et modifié

- **Vue Topic refondue** : top bar et sélecteur de page intégrés, frontières de page et repère de
  dernière lecture plus lisibles, actions de post stabilisées, citations longues repliables et
  option « Posts en pleine largeur » pour gagner de la place de lecture.
- **Moteur de pagination in-ViewModel** : changement de page sans recréer l'écran ni flasher,
  revisite instantanée des pages récentes avec leur position, retour fidèle après un saut de
  citation et transitions de chargement discrètes.
- **Loupe de lecture** : pincement jusqu'à 3× sur toute la page, déplacement borné et glisse amortie ;
  les gestes incompatibles sont suspendus pendant le zoom et l'état se réinitialise au changement
  de page ou de sujet.
- **Images sous contrat** : séparation fiable entre images inline et blocs, taille mesurée sans
  upscale, décodage adapté à la densité, grandes images mieux dimensionnées, miniatures liées et GIF
  plus lisibles, menu d'actions, erreurs visibles et réessai sans recharger les images saines.
- **Surfaces d'écriture consolidées** : réponse rapide ou éditeur plein écran selon le réglage
  (plein écran par défaut, feuille encore expérimentale), citations multiples, brouillons robustes,
  sélecteur de smileys et upload multiple disponibles sur les composeurs concernés ; clavier,
  curseur et bouton d'envoi restent accessibles sur les écrans courts.

---

## `0.36.1` — `internal` (dev) — 2026-08-01

Correctif **N1**, trouvé pendant la review de promotion bêta (coupe 9/10, review GPT-5.6 Codex →
gate Claude Fable 5). Classé bloquant pré-bêta au même titre que F2/F3/F5 de #953 : fonctionnel et
**silencieux**.

### Corrigé

- **Course d'annulation du painter (#960)** : deux occurrences d'une même URL sur une page se
  disputent l'unique réservation du painter. Quand la gagnante était disposée **en plein
  chargement** (un défilement suffit), `rollbackReservation` rendait l'axe à `Untried` sans avancer
  la génération — conforme au verrou #5, mais aucune clé de la perdante ne bougeait alors : ni
  l'`attempt` mémoïsé, ni `failedFresh`. La perdante recomposait sans jamais rappeler
  `reserveIfUntried()` et **restait figée sur son placeholder pour la durée de l'écran**.
  - Aggravation : le **tirer-pour-rafraîchir ne récupérait pas** ce cas — `retryFailedUrls` ne bump
    que les axes portant un `Failed` (verrou #1), et un axe rendu à `Untried` n'a pas de TTL. Seules
    guérisons : recycler la perdante par défilement, une nouvelle occurrence composée plus loin, ou
    quitter l'écran.
  - **Fix** : `MediaAttemptLedger.isUntried(url, kind)` — bit snapshot-observable — devient une clé
    du `LaunchedEffect` de réservation. Le rollback recompose la perdante **et** relance son effet.
    Ni `rollbackReservation` ni `retryFailedUrls` ne sont touchés : verrous #5 et #1 intacts. Le
    corps de l'effet reste gaté sur `failedFresh` **seul** — une failure expirée est encore
    `Failed`, pas `Untried`, et doit continuer d'atteindre `reserveIfUntried()` pour consulter C1.
  - Écarté : avancer la génération au rollback. Trop large — une rollback survient à **chaque**
    défilement disposant un effet en vol, et le bump recréerait tous les `PainterAttempt` de l'URL
    en relançant les effets de mesure, avec annulation possible d'un probe en vol.
  - Surcoût du fix : un `tryReserve` refusé supplémentaire par occurrence observatrice, sans
    écriture, sans bump, sans requête réseau. Aucune boucle de recomposition possible.
  - Résidu consigné, **auto-guérissant** : la course de même forme existe sur l'axe **probe**
    (`IntrinsicMediaSizeMeasurer`), mais `settlePainterGeometry` settle l'axe probe à **chaque**
    succès painter — l'axe painter étant désormais re-armé, tout painter qui aboutit guérit la probe
    coincée. Résidu réel : « painter réussi avec dimensions inexploitables », dont le symptôme est
    une boîte cold, pas une image absente. Durcissement symétrique possible après la bêta.

### Tests

- `PainterAttemptRearmTest` (neuf) — la course de bout en bout : A gagne, B est refusée, A est
  disposée en vol, **B reprend et settle**. **Vérifié en échec avant le fix** — `AssertionError`
  déterministe en phase 3 (« B must re-arm »), reproduite par un validateur distinct.
- `MediaAttemptLedgerTest` — un test épingle que le refresh ne récupère **pas** une entrée rendue à
  `Untried` (la cause traitée au niveau composition, pas au ledger).
- **Faux vert corrigé** : le test du verrou #5 settlait l'axe en `Succeeded` *avant* la rollback
  tardive — sa dernière assertion tenait pour la mauvaise raison, un axe succeeded refusant toute
  réservation que la rollback soit discardée ou non. Réécrit en laissant l'axe **in-flight**, seul
  état où un mauvais scoping serait observable.

---

## `0.36.0` — `internal` (dev) — 2026-07-30

### Ajouté

- **Agrandissement des miniatures-aperçus liées** (#876, `[AMENDEMENT-v1.5-4]` du contrat de rendu) : une
  image de contenu enveloppée d'un lien vers une ressource DISTINCTE du MÊME hôte, et dont le plus grand
  axe natif ne dépasse pas 400 px, voit son plafond no-upscale porté à `min(densité, 3)`. Une vignette
  d'hébergeur de 150 px passe de 7,9 mm à 23,8 mm de large sur un S10e (480 dpi), soit la taille qu'elle
  occupe déjà sur le rendu web. Signalé par tinc sur le fil DEV.
  - Deux gardes ferment les faux positifs : le lien doit pointer **ailleurs** que l'image affichée (les
    auto-liens sont exclus), et au-delà de 400 px natifs une image n'est plus une vignette.
  - `mEffectif = max(mApercu, mGif)` — les deux multiplicateurs ne se cumulent JAMAIS, le plus grand
    gagne, et ce `max` porte aussi le plancher `1,0` (sans lui, une densité < 1 rétrécirait l'image).
  - Décodage inchangé (§7) : la source reste décodée au natif, l'agrandissement se fait au draw.
  - Résiduels assumés et documentés au contrat : hôte à underscore rejeté (limitation du parseur,
    fail-closed), point final terminal conservé, et un `[img]` pointant une URL de smiley perso reste
    indistinguable d'une vignette (la classification se fait sur le token, jamais sur l'URL — I1).

### Modifié

- **Cap de hauteur des images bloc relevé de 50 % à 70 % de la fenêtre utile** (#993, arbitré XaTriX,
  `[AMENDEMENT-v1.5-5]` du contrat de rendu) : sur S10e en portrait, une grande image passe d'un plafond
  de 400 dp à ~496 dp — la cible des ~500 dp. Le plancher 400 dp est conservé et devient le garde des
  fenêtres courtes : sous 571 dp d'utile c'est lui qui gouverne, ce qui préserve à l'identique le
  comportement « cap = fenêtre entière » acté au gate A3 en split-screen (301 dp) et en paysage (288 dp).
  Le changement ne peut jamais RÉDUIRE une image : il l'agrandit ou la laisse identique. Conséquence
  assumée : une capture d'écran occupe au plus environ les deux tiers de l'écran. Aucun cap fixe en dp
  n'est introduit — le cap reste proportionnel, clampé par la fenêtre. Annexe `matrice-invariants-876.md`
  (I3.2) réalignée.
- Banc de test images (topic 148760) : **POST 16** ajouté — 5 cas dont **2 contrôles négatifs** (vignette
  auto-liée, version 800×800 liée). Le banc passe de 45 à 52 cas ; fixture parser recapturée.
- Annexe `matrice-invariants-876.md` : I3.1/I3.4 mentionnent désormais l'exception `mEffectif`
  (péremption qui datait de `[AMENDEMENT-v1.5-2]`, #973).

### Notes de développement

- 37 tests dédiés (22 purs JVM sur l'éligibilité, 15 Robolectric sur le renderer), dont un test qui
  épingle le validateur d'autorité contre un durcissement en `host != null`, et un cas qui prouve le
  non-cumul des deux multiplicateurs. Mutant `scaleCeiling = previewCeiling` vérifié tué.
- Vérifié sur S10e réel : les 5 cas du POST 16 mesurés au pixel (210×450, 450×210, 450×450 pour les
  vignettes liées ; 150×150 et 800×800 **inchangés** pour les deux contrôles négatifs).
- Gouvernance : amendement rédigé par Sol (GPT-5.6 Codex xhigh) et gaté par Claude Fable 5 ; code par
  Claude Fable 5 et gaté par Sol — 3 tours de gate, 2 NO-GO réels levés.

## `0.35.1` — `internal` (dev) — 2026-07-26

Correctif du mode « Posts en pleine largeur » (#983, rapporté par styx42) : espacements
irréguliers et lignes horizontales parasites autour des marqueurs. Le trait de pied d'un post
n'est plus dessiné que d'un post à un autre — là où le marqueur « Dernier message lu », un
placeholder de post masqué ou un îlot de fin (fin de sujet, frontière de page, footers de
recherche) apporte déjà sa propre bordure, il était empilé quelques dp au-dessus d'elle. Et le
marqueur porte désormais son propre rythme vertical, symétrique (il héritait de 8 dp au-dessus
et de rien en dessous) ; il reste traversant, à la largeur des posts qu'il sépare. Le mode encart
est inchangé à l'identique.

## `0.35.0` — `internal` (dev) — 2026-07-26

Agrandissement des GIF (#973, [AMENDEMENT-v1.5-2] au contrat images, arbitrage XaTriX) :
nouveau réglage « Agrandissement des GIF » (Réglages → Affichage) — S (×1, net) / M (×1,5) /
L (×2,5), **défaut M**. S'applique aux GIF de contenu en bloc uniquement (identifiés par le
MIME réel de la probe, jamais l'extension d'URL) ; les images normales, smileys, cc-images et
GIF inline ne changent pas ; les caps de largeur/hauteur continuent de borner le résultat ;
le décodage reste au natif (agrandissement au dessin, net à ×1). Répond aux retours de
l'appel à tests tailles (GIF trop petits depuis le no-upscale strict).

## `0.34.6` — `internal` (dev) — 2026-07-26

Fixes pré-promotion (#953, bloquants F2/F3/F5/F6 de la review beta) : la réponse rapide
survit à une rotation pendant l'envoi (l'état est restauré, plus de rejet fantôme du
résultat) ; les brouillons de réponse rapide sont strictement isolés entre comptes
(re-capture de l'owner à chaque ouverture, sessions scellées, gardes de lecture/suppression
en base — un compte ne peut plus lire ni effacer le brouillon d'un autre) ; la création de
topic n'est plus soumise pendant un upload d'image en vol ; la spec navigation reflète le
défaut plein écran de l'éditeur.

## `0.34.5` — `internal` (dev) — 2026-07-26

Réglage « Posts en pleine largeur » — Lot 5 (#884) de la passe images (#876), arbitrage
XaTriX : optionnel, 2 états, défaut inchangé. Nouveau réglage dans Réglages → Topic :
en pleine largeur, les posts s'affichent bord à bord (fond plat, bande d'identité sur
toute la largeur, fine ligne de séparation) au lieu des encarts — plus de place pour le
texte ET les images (le dimensionnement de la passe images s'applique à la largeur
gagnée). Les gouttières ne disparaissent qu'entre les posts : sondages, frontières de
page et fin de sujet gardent leur respiration. Accessibilité : chaque post est un groupe
TalkBack avec le pseudo en titre (navigation par titres), dans les deux modes. Le mode
encart par défaut est strictement inchangé (rendu byte-identique).

---

## `0.34.4` — `internal` (dev) — 2026-07-22

Les états d'erreur & retry — Lot 4 (#960) de la passe images (#876, contrat v1.5 §6,
la mort de #813/B5) : registre d'essais par URL (UNE tentative probe + UNE tentative
painter par génération — une URL morte n'est plus re-requêtée à chaque recomposition
ni par chaque occurrence), TTL négatif 60 s qui ouvre une NOUVELLE génération (jamais
la courante), slot d'erreur VISIBLE dans la boîte réservée (bloc ET inline — fini le
vide silencieux), retry manuel par TAP sur le slot (« Réessayer », universel : corps
de post, MP, aperçu, signatures), pull-to-refresh scopé aux SEULES images en échec de
la page (les images saines ne sont jamais re-décodées), protocole G2 (une image dont
la mesure échoue prend sa boîte de son propre décodage — SVG s'affiche ainsi), coil-svg
embarqué, AVIF selon décodeur device avec état d'erreur propre + retry sinon. Gates
Sol P1..P4 + gate final (2 NO-GO fermés en TDD : générations qui gelaient un axe en
vol, éviction du cache de géométrie). 513 tests :core:ui.

## `0.34.3` — `internal` (dev) — 2026-07-21

Le sizing & décodage density-aware — Lot 3 (#959) de la passe images (#876, contrat
v1.5 §3/§7/§9) : équation unique en PIXELS PHYSIQUES (no-upscale réel : 1 px source ≤
1 px écran, hauteur dérivée de la largeur arrondie), fraction de largeur dédiée
`fImage = 0,95` sur les 3 chemins ([AMENDEMENT-v1.5-1], levier A #884), cap hauteur
bloc CLAMPÉ à la fenêtre utile (le legacy écran disparaît), probe intrinsèque
header-only (fini l'écrêtage 1024 des grandes photos — B8 ; EXIF gardé, GIF réels
OK), décodage §7 par buckets 256/facteur commun ≤ 2048 avec la taille DANS les clés
de requêtes (netteté — bug nicko #842), GIF gatés (boîte finale ∧ viewport réel ∧
RESUMED — prefetch et arrière-plan figés), floor 16 sp retiré du chemin mesuré
(slots cold/cc seulement). [AMENDEMENT-Lot3-1] : hitbox au-delà du minimum touch
target plateforme (a11y, approbation a posteriori). Gates Sol : cadrage r2 GO,
mini-gate P2 GO, gate final r2 GO.

## `0.34.2` — `internal` (dev) — 2026-07-21

Les interactions images — Lot 2 (#958) de la passe images (#876, contrat v1.5 §5) :
tap sur une image liée = ouvre le lien, appui long = menu image, désormais AUSSI pour
les miniatures liées en pleine phrase (split de la `LinkAnnotation` — le lien
n'intercepte plus le geste, bug CharLee/B6) ; hitbox du geste = le bitmap (hors
padding §4) ; MP, aperçu éditeur et signatures : images totalement inertes
(capability hôte) ; a11y A11Y-1..5 (alt HFR + fallback « [image] », nœud stable en
erreur, aucune action fantôme). [AMENDEMENT-Lot2-1] (garde sélection retirée — le
tap ouvre le lien et ferme la sélection) et [AMENDEMENT-Lot2-2] (`Role.Image` +
`onClickLabel`, `Role.Link` inexistant en Compose stable) approuvés + gatés Sol.

## `0.34.1` — `internal` (dev) — 2026-07-20

Le renderer segmenté branché — Lot 1B (#957, PR #966), le lot visible de la passe
images (#876, contrat v1.4).

- Modifié : la topologie inline/bloc des images est désormais STRUCTURELLE (§2) — les
  galeries deviennent des colonnes de blocs espacés de 8 dp (fini le collage B3), les
  petites images isolées deviennent des blocs à taille native, les images en pleine
  phrase restent dans le flux du texte (fini la rupture de paragraphe), les fragments
  de texte entre galeries survivent à leur place (le tout-ou-rien tinc est mort).
- Ajouté : respiration de 4 dp de chaque côté des images de contenu dans la prose (§4) ;
  boîte d'attente déterministe des blocs non mesurés (cold §6, plafond fenêtre v1.4) ;
  le rafraîchissement explicite (#813) recrée aussi les painters des blocs.
- Retiré : la promotion mesurée (#224 option B) et ses seuils — la mesure ne fait plus
  que dimensionner.
- Verdicts banc S10e (topic 148760) : structure 2.7/3.1/3.x/4.x/5.x/8.x/13.1 verte,
  témoins #175/#256 inchangés ; B1/B4 partiels attendus (Lot 3), B5 au Lot 4.
- Gate GPT-5.6 Sol : GO au r3 (2 NO-GO instructifs, dont un vrai bug §4 corrigé avant
  merge). 427 tests :core:ui.

## `0.34.0` — `internal` (dev) — 2026-07-20

Premier lot applicatif de la passe images (#876, contrat v1.4 gelé) — Lot 1A (#956, PR #964).

- Ajouté : policy pure de segmentation `InlineSegment`/`MediaRun` (topologie inline/bloc
  décidée par la structure de l'AST, contrat §2) + 48 tests dont 14 sur la fixture réelle
  du banc images (topic 148760, 45 cas). AUCUN changement visuel : la policy n'est pas
  encore branchée au renderer (Lot 1B).
- Fixture `topic_page_banc_images_876.html` + provenance ; divergence de canal de capture
  fichée #963.

## `0.33.0` — `internal` (dev) — 2026-07-19

Premier lot du chantier « barres » #882 (P1) — deux reviews indépendantes (Codex GO + code-review
multi-agents, aucune issue retenue).

- Vue Topic : la **rangée d'actions du post** (Répondre, Citer, etc.) passe à une hauteur de
  **48 dp réels** (cible tactile conforme) et la **pill dynamique « Ajouté à la citation »** est
  supprimée. Résultat : **zéro décalage de mise en page** au tap « + Citer » (plus de saut du post)
  et un gain d'environ **16 dp par post** en préset Confort.

## `0.32.0` — `internal` (dev) — 2026-07-15

Décision produit #951 : la feuille de réponse rapide n'est pas correctement terminée.

- Éditeur : la **feuille de réponse rapide passe en expérimental** (opt-in). Le défaut de
  « Surface d'écriture » devient **« Toujours plein écran »** ; les deux presets feuille sont
  étiquetés « (expérimental) » dans les réglages (pattern #805). Les utilisateurs qui avaient
  déjà choisi un preset gardent leur choix.

## `0.31.0` — `internal` (dev) — 2026-07-15

Premier lot du chantier couleurs #883 (arbitrage XaTriX sur la galerie V2 : la refonte
complète des palettes part en phase suivante, seul le tertiaire change maintenant).

- Thème : l'accent tertiaire **ambre** (« jaune ») est remplacé par une **ardoise** dans les
  5 palettes (Rose clair/sombre, AMOLED, Rouge REDFACE1 clair/sombre). Visible sur la bande du
  post ciblé (ancre de scroll), le bouton d'envoi armé, les barres des citations imbriquées
  alternées et le badge sticky/lock des listes forum. Le jaune des drapeaux favoris
  (FlagPalette) est découplé et ne change pas.

## `0.30.1` — `internal` (dev) — 2026-07-15

Lot v1.1 de la loupe — retours communautaires 0.30.0 (fil DEV), même journée.

- Loupe : plafond de zoom relevé à **3×** (demande unanime) ; au-delà, place au futur viewer d'images.
- Loupe : **glisse verticale amortie** après un déplacement zoomé (décélération rapide, bornée, jamais après un pincement — le « lancer en sucette » de RF1 est structurellement impossible) (#182).
- Fix #946 : pincer sur une citation dépliée ne la replie plus (le changement structurel du mode replié jetait l'état des citations).

## `0.30.0` — `internal` (dev) — 2026-07-15

Chantier pinch-to-zoom #182 (option A) — POC #935 GO (3 relevés, matrices émulateur + S10e), durcissement #936, production #937.

- **Loupe globale de lecture** : pinch-to-zoom graphique éphémère de la page topic (esprit RF1) — plafond 2,5×, rubber-band saturant, pan 1 doigt (Y = vrai scroll + complément borné au bord bas), chip « 1× », reset au changement de page/sujet (#182, #935, #937).
- Pendant le zoom : swipe de page, pull-to-refresh, double-tap refresh et sélection suspendus ; **taps/appuis longs inertes (mode replié annoncé sur le fil DEV)** — dézoomer pour interagir.
- `topicPageSwipe` : annulation multi-touch native (2e doigt pendant un drag non commité = spring-back, jamais de navigation) (#936).
- 32 tests ajoutés (maths de mapping, matrice de gestes, multi-touch swipe) ; gates croisés Sol/gpt-5.5/review Claude indépendante.

## `0.29.2` — `internal` (dev) — 2026-07-13

**Batch autonome de l'après-midi** (5 chantiers, gates croisés Claude Fable 5 ↔ GPT 5.6 Sol : deux fixes codés par Sol et gatés par Claude, trois l'inverse).

### Fixes
- **#918 — recherche globale** : la rangée d'onglets catégories ne disparaît plus après une bascule de catégorie (HFR n'embarque pas le pivot dans les réponses mono-catégorie ; il est désormais conservé). [codé par Sol]
- **#545 — édition de ses propres posts** : les profils HFR avec « Affichage des outils » désactivée (affichoutils=0) retrouvent Modifier/Supprimer — l'ownership est reconnu par le pseudo de session quand HFR ne sert pas la toolbar (cause reproduite live ; les gardes MP-à-soi/auto-masquage suivent).
- **#532 — lignes vides alignées sur le web** : contrat serveur capturé live (HFR compresse : n lignes vides → floor(n/2)+1 visibles, sans plafond) ; l'app sous-rendait ces runs depuis #466. Rendu visible sur les posts multi-paragraphes. [codé par Sol]
- **#872 (a) — libellé « Contenu BBCode »** : épinglé au-dessus du viewport scrollable des éditeurs plein écran — il ne peut plus être rogné par le scroll d'ouverture, à aucun fontScale (nom accessible conservé via la sémantique du champ).

### Améliorations
- **#900 (volet 2) — panneau smileys** : la grille se cale sur 62 % de la hauteur d'écran (plancher 320 dp) — la feuille atteint ~3/4 de l'écran (mesuré 73,8 % au dogfood), réponse au retour de CharLee.

## `0.29.1` — `internal` (dev) — 2026-07-13

**Trio multiquote** (#868/#869/#870, PR #920 — le lot retenu de la nuit, mergé après dogfood émulateur complet des 8 contrats du cadrage, au matin post-reboot).

### Vue topic / composer
- **#868 — le FAB « Citer N » survit** à l'ouverture de l'éditeur + retour sans envoi : le panier n'est plus vidé à l'OUVERTURE mais à l'**envoi réussi** d'une session qui l'a consommé (flag explicite porté par le chemin d'ouverture — « Citer » simple, réponse, édition et échecs d'envoi ne le vident jamais ; « Tout vider » reste le reset manuel).
- **#869 — le compteur repart de N**, plus jamais de reset à 1 après un aller-retour.
- **#870 — plus de citations fantômes** : la feuille de réponse remet ses citations exactement au set livré à chaque ouverture (plus de fusion avec une session précédente).

## `0.29.0` — `internal` (dev) — 2026-07-13

**Lot de nuit 12→13/07** (#813 images fantômes, #862 épinglés drapeaux, trio éditeur #873/#900/#872, garde citation #583, fix loupe #913 de la veille). Chantiers cadrés + gatés hors-bande (GPT-5.6 Sol) ; vérification visuelle émulateur non réalisée cette nuit (hôte KVM HS — reboot machine requis), couverture par tests JVM/Robolectric + fixtures serveur réelles.

### Vue topic
- **#813 — les images fantômes se récupèrent** : une image inline dont le premier chargement a échoué (hébergeur en panne, coupure) restait un carré quasi invisible jusqu'à « citer puis revenir ». Le tirer-pour-rafraîchir (et le double-tap) relance désormais mesure ET chargement. (PR #919)
- **#913 — la loupe de recherche reste cohérente** après la fermeture d'une recherche pendant une transition de page (reliquat de la veille). (PR #914)

### Drapeaux
- **#862 — les sujets épinglés flaggés apparaissent dans les listes** (favoris/cyan/rouges) : le serveur les omet de ses buckets dans TOUTES les catégories (prouvé par captures) ; le supplément `topics/last` couvre maintenant les 19 catégories, en UN balayage partagé par les trois types (barrière de génération au refresh — cadrage Sol 5 rounds). (PR #922)

### Éditeur
- **#873 — l'aperçu affiche les smileys standards** (`:jap:`, `:lol:`, `:pt1cable:`… — 51 tokens), validés contre la table canonique (pas de faux positifs type `10:30:45`). Les persos `[:name]` restent en texte (résolution d'URL = suivi) ; les émoticônes ponctuation (`:)`, `:D`) volontairement non converties en aperçu. (PR #921)
- **#900 — panneau smileys wiki compacté** : ligne de titre retirée (les onglets nomment la surface, TalkBack garde une annonce paneTitle) — une rangée de plus visible. (PR #921)
- **#872 — le libellé « Contenu BBCode » ne se rogne plus** aux grandes tailles de police (réservation du label indexée sur l'échelle de police). (PR #921)
- **#583 — une citation qui ne se matérialise pas bloque l'envoi** (erreur retryable) au lieu de poster silencieusement SANS le bloc cité. (PR #922)

## `0.28.1` — `internal` (dev) — 2026-07-13

**Stale-while-switching** (#910, PR #911 — retour immédiat de XaTriX sur la 0.28.0 : « ça saute/flash toujours sur une page non connue »).

### Vue topic
- **Plus de squelette flashé sur un changement de page rapide** : la page quittée reste affichée (hairline discrète) pendant que la nouvelle charge ; le squelette n'apparaît que si le chargement dépasse ~250 ms. Une page en cache Room (session antérieure) bascule sans aucun flash.
- La pilule ne dit plus jamais « Chargement… » par-dessus un contenu affiché ; la barre (loupe, repli auto-hide, titre) ne change plus d'état pendant le chargement d'un switch.
- Gardes : un switch échoué affiche l'erreur (jamais un état figé) ; pull-to-refresh inactif pendant la transition.

## `0.28.0` — `internal` (dev) — 2026-07-12

**Zéro flash au changement de page** (#895 étapes 4-5, PRs #905/#907/#908 — le fond du chantier, après les quick wins de 0.27.3).

### Vue topic — moteur de pagination in-ViewModel
- **Plus aucun flash au changement de page** : la pagination vit dans un seul écran retenu (une seule entrée de navigation pour tout le topic) — plus de squelette plein écran ni de barre recréée entre deux pages ; le squelette ne reste que pour une page jamais visitée.
- **Revisite instantanée** : les 5 dernières pages lues sont gardées en mémoire — y revenir est immédiat, à la position exacte où on les avait laissées.
- **Retour de citation fidèle** (#782 renforcé) : après « aller au message cité », le retour ramène à la position exacte du tap, même en chaîne ; un changement de page manuel réinitialise la chaîne (comportement navigateur), un 2e retour sort du topic.
- **Landing « page précédente » conservé** (#412) : reculer d'une page atterrit en bas (sens de lecture), sauf position déjà connue pour cette page.
- Post-submit : la publication rafraîchit la bonne page dans le MÊME écran (débordement #226 géré en interne, plus de re-navigation) ; la position de lecture survit à la mort de process (page + ancre).
- Nettoyage : transition instantanée topic→topic supprimée (code mort de l'ère « une route par page »).

## `0.27.4` — `internal` (dev) — 2026-07-12

**Duo picker smileys** (retours tinc/nicko du jour sur le fil DEV — fixes livrés en parallèle par sub-agents, gates Codex GO).

### Éditeur — sélecteur de smileys
- **Fini les petits smileys flous** (#871, PR #903) : les persos plus petits que la cellule s'affichent à leur taille intrinsèque (même pipeline de mesure que le rendu des posts, #175), jamais étirés ; cap 44 dp conservé, builtins inchangés.
- **Curseur en fin de mot** (#901, PR #904) : la recherche restaurée à la réouverture du panneau (#824) garde le terme et place le curseur à la FIN — effacer ou compléter est immédiat.

## `0.27.3` — `internal` (dev) — 2026-07-12

**Quick wins zéro-flash** (#895, PR #899 — premier lot du chantier « zéro flash au changement de page » ; le fond, pagination intra-topic dans un même ViewModel, suit dans un lot dédié).

### Vue Topic — changement de page
- **La pilule de la barre dit la vérité** : une page servie du cache pendant son actualisation affiche « page X / Y » (le contenu réellement à l'écran) au lieu de « Chargement… » ; « Chargement… » est réservé au vrai chargement sans contenu.
- **Signal d'actualisation discret** : fine barre de progression (2 dp) sous la top bar pendant l'actualisation d'une page en cache — bande toujours réservée, aucun décalage de mise en page ; annonce d'accessibilité « actualisation en cours » sur la pilule.
- **Prefetch sans réseau inutile** : le préchargement des pages voisines ne refait plus de requête quand la page est déjà en cache (et n'écrase jamais une version authentifiée — garde couverte par tests).

## `0.27.2` — `internal` (dev) — 2026-07-12

**Recherche intra-topic v2** (#894, retours XaTriX sur 0.27.1 — contrat `transsearch` re-vérifié live, cadrage + gates Codex, dogfoods sur le serveur réel).

### Vue Topic — recherche
- **Le mode non-filtré refonctionne** (PR #896) : le form des réponses transsearch (sans `firstnum`) parse à nouveau — le curseur de match n'est plus perdu (« Aucun résultat » systématique corrigé).
- **Ancrage parité web** (PR #897) : la recherche part de la page courante vers la fin (ancre de session explicite) ; nouvelle option « **Chercher depuis le début du sujet** » (défaut décoché).
- **« Afficher les résultats suivants »** (PR #897) : quand HFR tronque sa fenêtre de scan (~200 matches), un footer de continuation reprend au curseur annoncé — le batch suivant remplace la liste et s'ouvre en haut. Le pager `p` de 0.27.1 (sans effet serveur) est supprimé.
- Les étapes ‹ › et le retour au premier résultat re-soumettent les critères figés de la recherche affichée, plus jamais la barre en cours d'édition.

## `0.27.1` — `internal` (dev) — 2026-07-12

**Lot de 4 fixes Vue Topic** (#877, #879, #880, #863 — cadrage groupé, gate Codex par PR, dogfood émulateur de chaque flux dont migration Room v14→v15 en conditions réelles).

### Vue Topic
- #877 : **top bar stable pendant les chargements** (PR #889) — la pilule affiche « Chargement… » tant que la page est provisoire (fini le numéro de page périmé pendant les transitions), la loupe reste visible en mode chargé authentifié, fetch du formulaire de recherche latest-wins.
- #879 : **recherche intra-topic conforme au contrat transsearch** (PR #891) — le mode filtré couvre TOUT le sujet (plus d'ancrage à la page courante), pagination des résultats filtrés (« résultats suivants ») avec critères figés à la soumission et retour en tête de liste.
- #863 : **badge « cité ×N » = compteur serveur** (PR #892) — « Message cité N fois », cross-pages et autoritaire, persisté en cache (migration Room v15) ; l'index local limité à la page courante est supprimé.

### Éditeur & réponse rapide
- #880 : **le curseur reste visible au-dessus du clavier** à l'escalade réponse rapide → plein écran (PR #890) — le suivi du caret se re-déclenche quand le clavier finit de s'installer.

## `0.27.0` — `internal` (dev) — 2026-07-12

**Lot d'arbitrages et reliquats de la phase** (#792, #809, #881, #805-exp — cadrage + gates Codex par PR, review multi-angles sur #809, dogfood émulateur de chaque flux).

### Vue Topic
- #809 (#tagsuggestion tinc) : **appui long sur le titre → retirer le drapeau** du sujet courant (PR #887) — confirmation avant retrait, résultat en toast, la liste Drapeaux se met à jour sans refetch. Un drapeau d'un onglet jamais ouvert est retrouvé à la demande. Le tap court (dépliage du titre) est inchangé.
- #792 (suggestion Dintr-un lemn) : **« Envoyer un MP »** dans le menu contextuel « … » d'un post (PR #886) — ouvre le composeur avec l'auteur pré-rempli. Absent sur ses propres posts et hors session.

### Éditeur & réponse rapide
- #881 (arbitrage du fil) : **le curseur démarre sous la citation** (PR #885) — un retour à la ligne unique après le bloc [quotemsg] quand il termine le champ, feuille et plein écran.
- #805 : le réglage **« Citations en cartes » est étiqueté (expérimental)** (PR #885) — défaut inchangé (désactivé) ; le chantier design des cartes est reporté à l'itération Vue · Topic 2.

## `0.26.3` — `internal` (dev) — 2026-07-10

**Suite de la nuit rf2-12** (lot d'issues non démarrées de la phase).

### Éditeur
- #816 (suggestion thibw) : le **sélecteur de smileys respecte l'échelle du forum** (PR #865) — les standards s'affichent près de leur taille native (petits, pixel-art net), les persos remplissent la cellule. Fini l'uniforme 30 dp qui rendait les standards énormes et flous et les persos à l'étroit.

### Messages privés
- #812 : **tourner l'écran dans une conversation ne ramène plus à la liste des MP** (PR #866) — le nettoyage de session se rejouait à chaque recréation d'activité et résetait la pile de navigation Messages ; il est désormais limité aux vraies transitions de session (login, logout, changement de compte).

## `0.26.2` — `internal` (dev) — 2026-07-10

**Écriture sur écran court** (retour de la checklist de test, thibw — PR #861, cadrage + gate Codex GO, dogfood émulateur 1080×1700 et 1080×2400).

### Éditeur & réponse rapide
- Le **champ de saisie n'est plus jamais écrasé par le clavier** (réf #555) : dans l'éditeur plein écran, tout ce qui concurrence le champ (bannière de brouillon, bandeaux d'erreur, cartes de citation) vit dans une zone haute budgétée qui défile au-delà de son budget — le champ garde 96 dp minimum par construction. À l'apparition d'une alerte, la zone se recale en haut.
- **« Envoyer » toujours visible dans la réponse rapide** (réf #855) : seule la zone des champs défile, la rangée « Envoyer » est épinglée au-dessus du clavier.
- **Fermer la réponse rapide = un seul retour** (réf #854) : la feuille ne s'arrête plus à mi-hauteur quand un petit écran l'avait forcée en pleine hauteur (fini le « 3× retour pour revenir au sujet »).

## `0.26.1` — `internal` (dev) — 2026-07-07

**Réponses aux deux premiers retours du fil DEV sur la 0.26.0** (même soirée).

### Lecture (vue Topic)
- #842 : le **plafond de hauteur des images bloc est recalibré pour mobile** — `max(400 dp, 0,5 × hauteur d'écran)` au lieu du flat 200 dp de #610 (PR #844). Une image quasi carrée/portrait remplit maintenant ~90 % de la largeur (mesurée à ~48 % sur le retour du fil) ; paysage inchangé ; toujours borné (pas d'explosion du scroll), aucun upscale. Le 200 n'avait pas de base web réelle (la seule règle HFR est `max-width: 90%`) — l'étiquette « parité web » de #610 est corrigée dans le code. Chemin inline inchangé (200 sp, conservateur dans la prose).

### Éditeur & brouillons
- #843 : la **bannière « Un brouillon non envoyé a été retrouvé » (Restaurer / Ignorer) est de retour sur les ouvertures à froid** de l'éditeur plein écran (PR #845) — FAB en preset plein écran, « Citer » routé vers l'éditeur, appui long #823, « Citer N » 3+. `resumeSharedDraft` avait dérivé de son contrat #790 : ces chemins ré-appliquaient silencieusement un vieux brouillon, sans choix d'ignorer. L'escalade feuille → éditeur garde l'append silencieux (#790 inchangé).

## `0.26.0` — `internal` (dev) — 2026-07-07

**Vague 5 Vue Topic (#604)** : interactions image, lot citations, rendu média parité web, gestes d'appui long, recherche smileys, fix Drapeaux.

### Lecture (vue Topic)
- #831 (partiel) : **appui long sur une image de post → menu contextuel** (PR #837) — Copier l'URL, Ouvrir dans le navigateur, Enregistrer (octets originaux via le cache disque Coil, GIF préservés ; « Taille réelle » arrive avec le viewer #182). Le tap court sur une image liée ouvre toujours le navigateur (#257). Limite connue : le menu n'est pas accessible sur les images `[url=][img]` restées inline dans un paragraphe mixte — l'issue #831 reste ouverte pour ce cas.
- #610 : le dimensionnement des `[img]` s'aligne sur HFR web (max-width 90 %, max-height ~200 dp, PR #836) — parité visuelle avec le site, ni upscale ni débordement.
- #256 : fast-path de rendu pour le marqueur `hfr-cc-image` (PR #835) — matching strict sur la query (garde anti-fragment), règle « un intrus = pas de marqueur ».

### Citations
- #785 : la black-list masque aussi le **contenu des citations** d'un auteur bloqué (PR #838) — bandeau « Citation de X masquée », tap pour révéler.
- #782 : après un saut vers un post cité, **le retour ramène à la position de lecture précédente** (PR #839) — pile de retour par onglet, vidée à la sortie du topic.
- #784 : les **citations longues sont repliées** avec un aperçu (PR #840) — tap sur le corps pour déplier, l'en-tête continue de sauter au post cité.

### Gestes
- #822/#823 : appui long sur les **FAB de pagination → première/dernière page**, appui long sur **Citer → éditeur plein écran** (PR #833) — haptique + libellés TalkBack.

### Éditeur
- #441/#824 : recherche de smileys unifiée derrière `SmileyPickerController` (un seul chemin feuille/plein écran) et **recherche restaurée à la réouverture** du picker, onglet inclus (PR #834).

### Drapeaux
- #825 : le filtre « masquer les catégories vides » ne s'applique plus à l'**onglet lus** (PR #832).

## `0.25.2` — `internal` (dev) — 2026-07-05

**Presets de surface d'écriture (#806)** + lot d'hygiène d'état (audit rf2-10) + deux fixes de veille.

### Éditeur & réponse rapide
- #806 : réglage « **Surface d'écriture** » (Réglages > Édition et publication, PR #829) — « Toujours la feuille » (défaut, comportement actuel), « Feuille sauf citations » (toute citation ouvre l'éditeur plein écran — la demande du fil DEV), « Toujours plein écran ». L'escalade feuille → plein écran reste disponible partout ; réglage orthogonal à « Citations en cartes ».
- #808 : dans la feuille de réponse rapide, le bloc de cartes de citation est plafonné (~2 cartes, scroll interne, PR #827) — le champ et « Envoyer » restent toujours visibles clavier levé.
- #794 : la recherche du wiki smileys applique un **ET implicite** entre les termes (PR #828) — « chat noir » cherche l'intersection, plus l'union ; les opérateurs saisis (`+`/`-`) sont préservés.

### Corrections d'état (audit 05/07, PR #826)
- Réglages : les valeurs ne sont plus jamais périmées au retour sur l'écran (re-synchronisation continue, gate #788).
- Éditeurs (sujet, MP compose/réponse) : la dernière frappe n'est plus perdue à la fermeture (flush du brouillon avant fermeture, pattern #803) ; une fermeture ne peut plus rester bloquée par un stockage défaillant.
- Lecture : les couleurs `[color]` illisibles sont éclaircies/assombries a minima selon le thème (teinte préservée) — un `[#000080]` redevient lisible en sombre/AMOLED.

## `0.25.1` — `internal` (dev) — 2026-07-05

**Citation multiple : action « Tout vider »** (dernier volet de #436, PR #820).

### Éditeur & réponse rapide
- #436 : un **appui long sur le FAB « ❝N »** vide toute la sélection de citation multiple d'un coup (haptique + libellé TalkBack « Vider la sélection de citations »). Le tap court reste inchangé (ouvre l'éditeur / la feuille). Rendu en FAB « maison » (`Surface` + `combinedClickable`) pour que le geste long soit reconnu là où le compteur est visible. Clôt #436 (les volets marquage des posts et panier survivant au back étaient déjà livrés).

## `0.25.0` — `internal` (dev) — 2026-07-05

**Citations : retour du BBCode inline par défaut** (arbitrage XaTriX sur #805, PR #818) + remise en phase des docs (PR #817).

### Éditeur & réponse rapide
- #805 : les **cartes de citation deviennent une option, désactivée par défaut**. Par défaut, « Citer » et « Citer N » insèrent le BBCode `[quotemsg]` directement dans le champ — modifiable, réponses intercalées possibles, parité avec le site. Les cartes compactes (#604 lots 2-3) restent disponibles via Réglages > Édition et publication > « Citations en cartes ».
- La citation s'insère **à la fin du texte en cours, sans jamais perdre la frappe** (matérialisation à l'ouverture, annulée si la feuille est fermée) ; « Citer N » ≥ 3 ouvre toujours l'éditeur plein écran, désormais pré-rempli des blocs `[quotemsg]` fusionnés ; l'escalade feuille → plein écran et les brouillons (#405) suivent sans changement.

### Docs
- PR #817 : vitrine et specs réalignées sur le code (bêta 0.18.0, gestes Drapeaux post-#603, couverture Roborazzi réelle, ADR-001 amendé, specs v0.11.0).

## `0.24.1` — `internal` (dev) — 2026-07-03

**Fix express dogfood v220** (PR #810).

### Vue Topic
- #807 (nicko, Dintr-un lemn) : **capitalisation automatique en début de phrase dans la réponse rapide** — régression de surface du fix #237 (le champ de la feuille ne passait pas la consigne autoCap à l'IME).

## `0.24.0` — `internal` (dev) — 2026-07-03

**Phase « Vue Topic » (#604) — vague 4 « Postage », lot 4a polish** (PR #803 — cadrage + gate Codex NO-GO→fixes→GO, dogfood émulateur).

### Vue Topic
- **Réponse rapide** : le contenu de la feuille défile — plus de bouton « Envoyer » hors d'atteinte clavier ouvert sur petit écran ou en paysage.
- **Éditeur plein écran** : quitter l'éditeur (retour système) enregistre d'abord le brouillon — les dernières frappes ne sont plus perdues si on sort dans la foulée ; le retour est inerte pendant un envoi en cours (impossible d'interrompre un POST en quittant).
- **Accessibilité des cartes de citation** : TalkBack annonce le résultat des actions (« Citation de X retirée », « déplacée en position N ») et le focus est rendu à la carte voisine après un retrait.

## `0.23.0` — `internal` (dev) — 2026-07-03

**Phase « Vue Topic » (#604) — vague 4 « Postage », lot 3** (PRs #800 #801 — cadrage Codex 8 forks, gates GO-avec-réserves/GO, dogfood émulateur).

### Vue Topic
- **Citations en cartes dans l'éditeur plein écran** (mockup P3) : fini le pavé de BBCode `[quotemsg]` dans le champ — les citations s'affichent en cartes compactes au-dessus (réordonnables ↑/↓, supprimables ✕, « Tout vider » #436), le champ ne contient que votre texte, le BBCode est assemblé à l'envoi (un échec ne perd rien). La bascule réponse rapide → plein écran transporte les cartes.
- **Le panier multi-citations (« Citer N ») choisit sa surface** : 1 ou 2 citations ouvrent la réponse rapide avec les cartes pré-armées ; 3 et plus filent directement en plein écran.

## `0.22.0` — `internal` (dev) — 2026-07-03

**Phase « Vue Topic » (#604) — vague 4 « Postage », lot 2** (PRs #797 #798 — cadrage 9 forks + gates Codex gpt-5.5, dogfood émulateur).

### Vue Topic
- **Citations-cartes dans la réponse rapide** : « Citer » ouvre désormais la feuille de réponse rapide avec une carte compacte « ❝ auteur — extrait » (citer un autre message ajoute une carte) ; suppression et réordonnancement ↑/↓ par carte ; l'envoi matérialise les `[quotemsg]` dans l'ordre des cartes, le texte à la suite ; la bascule plein écran emporte les citations. Un échec d'envoi ne perd ni le texte ni les cartes.
- #790 (styx42, Dintr-un lemn) : **la bascule réponse rapide → plein écran reprend le texte automatiquement** — plus d'étape « Restaurer » sur ce chemin (la bannière reste pour les brouillons de sessions antérieures).

## `0.21.0` — `internal` (dev) — 2026-07-03

**Phase « Vue Topic » (#604) — vague 4 « Postage », lot 1** (PR #788 — cadrage + gate Codex gpt-5.5 NO-GO→fixes→GO, dogfood IME émulateur).

### Vue Topic
- **Réponse rapide en feuille** : le bouton ✎ ouvre une bottom sheet (champ texte, Envoyer, bouton plein écran) au lieu de l'éditeur complet. Le brouillon est partagé avec l'éditeur plein écran (#405) : l'escalade transfère le texte, la fermeture ne perd jamais la saisie (autosave), la réouverture reprend où on en était. Erreurs typées (anti-flood, sujet fermé, session) et « Confirmation avant publication » (#312) respectées. Citations, upload et smileys restent en plein écran (lots 2-4 à venir).

## `0.20.2` — `internal` (dev) — 2026-07-03

**Retours bêta gestes + top bar Topic** (PRs #781, #786 — gates Codex gpt-5.5, dogfoods émulateur).

### Gestes (Drapeaux & Vue Topic)
- #752 : **zone morte au départ des swipes sur les bandes de gestes système** — un swipe horizontal qui démarre dans la bande latérale (navigation gestuelle) est laissé au geste back système au lieu d'entrer en compétition avec le changement d'onglet (Drapeaux) ou de page (Topic, #282) ; fini la frontière imprévisible au ras du bord. Navigation 3 boutons : comportement strictement inchangé (insets nuls). Bornes clampées contre les insets aberrants (split-screen/foldable).

### Vue Topic
- #772 (tinc) : **titre dépliable au tap** — le titre tronqué de la top bar se déplie sur 2 lignes au tap (la barre grandit d'une ligne), re-tap ou changement de page le replie ; la pilule « page X / Y » garde sa propre cible (sélecteur de page). Annonces TalkBack dédiées (afficher/réduire + état).

## `0.20.1` — `internal` (dev) — 2026-07-03

**Quick wins vue Drapeaux — retours bêta 0.18.0** (PRs #776, #777 — cadrage + gate Codex gpt-5.5).

### Drapeaux
- #751 (thibw) : le raccourci **« +lus »** (tap sur la zone type de la pilule) fonctionne désormais sur **tous les onglets** — Lu et Favoris rejoignent Cyan et DT (même chemin persisté, même anti-double-tap ; l'indicateur œil/anneau et le suffixe du picker suivent l'état sur chaque onglet).
- #753 (Dintr-un lemn) : le texte de l'état vide « aucune catégorie avec un message non lu » pointe la bonne action — la bascule « +lus » pour revoir les sujets lus (l'ancien texte prescrivait « Masquer les catégories sans non-lu », qui ne réaffiche que les catégories vides).

## `0.20.0` — `internal` (dev) — 2026-07-03

**Phase « Vue Topic » (#604) — vague 3 : redesign de la lecture** (PRs #770, #771, #773, #774 — cadrage + gates Codex gpt-5.5, dogfoods émulateur par lot).

### Vue Topic
- #599 : **slots FAB figés** — ‹ › ✎ ❝N occupent des emplacements réservés (40 dp) dès le squelette ; plus aucun décalage quand une action apparaît/disparaît (retour antiseptiqueIncolore). Le slot multi-citation vit à l'extrême gauche du cluster.
- **Header dissous** (mockup « Lecture A ») : la carte d'en-tête du sujet disparaît — le titre et « page X / Y » vivent dans la top bar ; la **pilule « page X / Y » devient cliquable** et ouvre un sélecteur de page en feuille (préc./suiv., saisie, grille) ; « Modifier le premier message » migre dans le menu « … » du premier post (gates #148/#213 inchangées) ; le sondage devient une carte autonome en tête de liste (invariants d'index préservés). L'indicateur scrollTo disparaît (la surbrillance d'arrivée suffit).
- **Frontières de page lisibles** (retours thibw & styx42) : en fin de page intermédiaire, carte primaire « Page N terminée » + « Continuer vers la page N+1 » (tap = même navigation que le FAB ›, arrivée en haut) ; en fin de sujet, carte outline calme « Fin du sujet » — les deux états ne se confondent plus.
- #600 : **repère « Dernier message lu » traversant** (retour Colonel MythO) — règle primaire + pilule centrée sous le dernier message lu, à l'ouverture depuis un drapeau uniquement (gate sémantique testée) ; couche distincte de la surbrillance d'arrivée (#200) et de la teinte d'ancre (#104).

## `0.19.2` — `internal` (dev) — 2026-07-03

**Phase « Vue Topic » (#604) — fin de la vague 2 : #459 complet** (PR #768, gate Codex gpt-5.5).

### Éditeurs
- #459 (2/2) : **upload d'images dans les deux composeurs MP** (réponse et nouvelle conversation) — bouton Uploader, sélection multiple (max 10), un `[img]` par image dans l'ordre, compteur n/N, erreurs typées ; le vocabulaire d'upload (erreurs, progression) est promu dans `:core:ui`, partagé par toutes les surfaces d'édition.

## `0.19.1` — `internal` (dev) — 2026-07-02

**Phase « Vue Topic » (#604) — vague 2 : quick wins navigation & éditeurs** (PRs #763, #764, #765, #766 — cadrage + gates Codex gpt-5.5).

### Vue Topic
- #699 : l'en-tête d'une citation sourcée (« Citation de X ») devient cliquable (teinté couleur primaire) — tap = saut vers le message cité, avec scroll et surbrillance à l'arrivée, même s'il est sur une autre page. Chaînable de citation en citation.
- #750 : un lien de notification **email** ouvre enfin le sujet au bon message — HFR met toujours `page=1` dans ces liens ; la vraie page est résolue via le redirect serveur (mécanisme #277 de la recherche) pendant que le squelette s'affiche. Échec réseau = comportement d'avant, jamais pire.
- #762 : le titre du sujet s'affiche désormais réellement dès la première frame quand on ouvre depuis la liste Drapeaux ou un listing de forum (le cache de titres n'était alimenté qu'après un premier chargement — l'annonce 0.19.0 est maintenant vraie).

### Éditeurs
- #555 : ouvrir un éditeur (répondre, citer, **éditer un long message**) lève le clavier immédiatement, champ déjà focus — plus besoin de taper dans le champ pour commencer.
- #250 : l'onglet Wiki du sélecteur de smileys donne le focus à la recherche dès l'ouverture — on tape directement.
- #459 (1/2) : **upload d'images dans le composeur « nouveau sujet »** — bouton Uploader, sélection multiple (max 10), un `[img]` par image dans l'ordre, compteur n/N, erreurs typées ; même moteur que l'éditeur de réponse. (Reste : le composeur MP.)

## `0.19.0` — `internal` (dev) — 2026-07-02

**Phase « Vue Topic » (#604) — vague 1 : écran de chargement** (mockup « Chargement A » arbitré sur le fil DEV, cadrage + gate Codex gpt-5.5).

### Vue Topic
- Chargement d'une page : loader centré + « Chargement de la page demandée » + cartes squelettes animées (fini le spinner nu en haut à gauche). Nouvelle primitive partagée `SkeletonBox` dans `:core:ui` (le shimmer d'images #249 y délègue) ; l'animation respecte le réglage système « réduire les animations ».
- #622 : le compteur de la barre du haut affiche « Chargement… » tant que la page n'est pas parsée — plus jamais un total périmé d'une navigation précédente (« 3 / 10 » corrigé en « 3 / 20 » à l'arrivée). Le contexte du chemin d'erreur (grille des pages connues) est conservé.

## `0.18.0` — `open` (beta) — 2026-06-29

**Promotion bêta — clôture de la phase « refonte de la vue Drapeaux » (#603)** (cumul des dev 0.17.0 → 0.17.30 + audit de clôture multi-agent Claude Opus + Codex gpt-5.5).

### Vue Drapeaux — refonte
- Nouvelle top bar : conteneur gauche (drapeau du type + nom court + indicateur « +lus ») et conteneur droit (loupe rétractable + avatar rond), recherche à hauteur constante.
- Barre translucide : la liste glisse sous la barre avec un dégradé au défilement (#665).
- Loader « redface » au tirer-pour-rafraîchir, repositionné sur la rangée des pastilles, pastille ronde (#728).
- Indicateur « +lus » configurable (œil / anneau coloré), option d'avatar (bordure), glyphe drapeau/pastille (#661/#717/#718).
- Appui-long : actions rapides distinctes de la liste ; aller à une page ; poster un message (#676/#729) ; recherche sur l'onglet DT.
- Cyan sticky récupéré (#251), états vides homogénéisés (#662), couleur favori ambre (#690), scroll indépendant par onglet (#695), swipe directionnel (#660), bandes catégorie, barre du bas compacte (#666/#671).

### Corrections d'audit (clôture)
- Les réglages d'affichage GLOBAUX (glyphe, « +lus », barre de chargement) sont conservés sur les onglets DT/Super.
- Recherche : le retour système referme la loupe ; champ avec libellé et action clavier ; cible tactile et icône conformes.
- Préservation du défilement par onglet ; accessibilité (TalkBack) renforcée sur la barre, le loader, les pastilles et l'avatar ; libellés au pluriel corrects.

## `0.17.30` — `internal` (dev) — 2026-06-29

> Vue Drapeaux (#603) — **correctif du loader pull-to-refresh** : au tirer lent, la pastille du redface
> se rend de nouveau en cercle (et non en carré à coins arrondis). versionName 0.17.29 → 0.17.30.

**Drapeaux — vue (#603)**

- **Pastille du loader ronde au tirer lent (#603)** : au tirer-pour-rafraîchir LENT, le fond du redface
  s'affichait comme un carré à coins arrondis au lieu d'un cercle. Cause : le fondu d'apparition
  (`alpha < 1`) forçait une couche offscreen RECTANGULAIRE (bornes 48 dp) qui rognait l'ombre non-clippée
  de la pastille ; réduite à petite échelle, elle se lisait comme un squircle. Corrigé via
  `CompositingStrategy.ModulateAlpha` (module l'alpha par opération de dessin au lieu d'un buffer
  offscreen) — le cercle ET l'ombre douce sont préservés (un clip dur aurait coupé l'ombre). Signalé par
  thibw au dogfood ; gaté Codex (cause + fix + diff) et vérifié émulateur (pull + refreshing).

---

## `0.17.29` — `internal` (dev) — 2026-06-28

> Vue Drapeaux (#603) — **quatre correctifs de finition** : le « petit saut » du contenu en fin de
> chargement, le flash de la liste derrière la top bar au basculement « +lus », le menu « Réglages
> d'affichage » fantôme sur DT/Super, et le fond blanc derrière un avatar transparent.
> versionName 0.17.28 → 0.17.29.

**Drapeaux — vue (#603 / #728)**

- **Fin du « petit saut » en fin de chargement (#728)** : le contenu ne descend plus puis remonte
  juste après l'animation redface, ni en tirer-pour-rafraîchir manuel ni en rechargement automatique. Le
  « content-push » reste désormais relâché pendant TOUTE la rétraction post-refresh (le facteur de
  relâche est tenu à zéro tant que la distance de pull n'est pas revenue au repos), au lieu de remonter
  vers 1 pendant que la distance redescend — c'est leur produit qui produisait le rebond. Le guard de
  rétraction est mutualisé entre le puck et le content-push (une seule source de vérité).
- **Fin du sursaut « +lus » derrière la top bar (#603)** : en basculant « +lus » (re-tap de la pill
  Cyan/DT), les sujets lus réapparaissant au-dessus de l'ancre ne flashent plus brièvement derrière la
  barre du haut translucide avant de se replacer. Le recentrage en haut utilise désormais le même
  mécanisme robuste que le rappel au top du changement d'onglet (`requestScrollToItem` réasséné sur
  quelques frames, au lieu d'un `scrollToItem` unique exécuté une frame trop tard).
- **« Réglages d'affichage » sur DT/Super (#603)** : l'entrée n'est plus proposée sur les onglets DT et
  Super (qui n'ont pas de réglages d'affichage propres). Avant, l'y taper ne faisait rien sur le moment
  puis ouvrait le panneau au prochain changement d'onglet (à la place de la liste). L'entrée reste sur
  les onglets de drapeaux (Mes sujets / Lu / Favoris).

**Compte — avatar (#718)**

- **Plus de fond blanc derrière un avatar transparent (#718)** : le badge du compte suit désormais
  TOUJOURS la couleur du container de la barre du haut (`surfaceContainerHigh`). Un avatar PNG à fond
  transparent ne laisse plus apparaître le fond `surface` quasi-blanc du thème clair.
- **Retrait de l'option « Fond transparent » (#718)** : sans effet réel dans la barre du haut (le badge
  est imbriqué dans un container, transparent == container), elle est supprimée. L'option **bordure**
  est conservée.

---

## `0.17.28` — `internal` (dev) — 2026-06-28

> Vue Drapeaux (#603) — **loader « redface » repositionné** au niveau des pastilles du top bar, plus deux
> nouveaux réglages (barre de chargement, options avatar). versionName 0.17.27 → 0.17.28.

**Drapeaux — vue (#603 / #728 / #718)**

- **Loader repositionné (#728)** : le puck redface n'apparaît plus sous toute la barre mais sur la
  **rangée des deux containers du top bar** (centré entre eux). Au tirer-pour-rafraîchir, le contenu
  descend avec le geste ; pendant le rafraîchissement il **revient à ras** et le puck reste en place
  (anneau de progression). Correction du **gap fantôme** qui réservait un espace vide au rechargement
  automatique (un état d'animation résiduel fuyait au changement d'onglet). Vrai redface (asset vectoriel).
- **Réglage « Barre de chargement » (#728)** : option GLOBALE pour afficher ou masquer la fine barre de
  progression des rechargements automatiques. Le tirer-pour-rafraîchir reste signalé par le redface quoi
  qu'il arrive. Dans « Réglages d'affichage ».
- **Options avatar du compte (#718)** : **bordure** (liseré fin optionnel) et **fond transparent**,
  configurables dans « Réglages d'affichage ». Appliquées au badge « PP » de la barre du haut sur tous
  les écrans (préférence globale dédiée, lue par le menu compte).

---

## `0.17.27` — `internal` (dev) — 2026-06-28

> Vue Drapeaux (#603) — **le loader « redface »**. L'amorce de rafraîchissement (tirer vers le bas)
> n'est plus l'indicateur Material standard : c'est une petite tête « redface » qui émerge sous la barre
> et **roule sur elle-même** au fil du tirage. versionName 0.17.26 → 0.17.27.

**Drapeaux — vue (#603)**

- **Loader « redface » à l'amorce du pull** : en tirant vers le bas pour rafraîchir, une tête ronde
  souriante (dessinée, pas le GIF HFR) apparaît dans une pastille sous la barre et tourne sur elle-même
  selon la distance de tirage. « Amorce seule » : dès que le rafraîchissement démarre, elle disparaît et
  la fine barre du haut reste le seul repère de chargement (pas de double indicateur). La rotation
  respecte le réglage système « réduire les animations ». S'applique aux deux listes (drapeaux + DT).

---

## `0.17.26` — `internal` (dev) — 2026-06-28

> Vue Drapeaux (#603) — **la loupe de recherche revient sur l'onglet DT**. La barre du haut harmonisée
> avait laissé la loupe réservée aux onglets de drapeaux ; elle filtre désormais aussi la liste des
> discussions à interlocuteurs multiples (DT). versionName 0.17.25 → 0.17.26.

**Drapeaux — vue (#603)**

- **Recherche sur l'onglet DT** : la loupe « rechercher dans les drapeaux » est désormais offerte sur
  l'onglet DT (comme sur les onglets de drapeaux) et filtre les conversations par sujet. L'onglet Super
  (sans liste) reste sans loupe. Filtre client-side (sujet, insensible à la casse) avec un état « aucun
  résultat » dédié.

---

## `0.17.25` — `internal` (dev) — 2026-06-28

> Vue Drapeaux (#603/#665) — **top bar « overlay translucide »** : la barre du haut ne pousse plus la
> liste vers le bas, elle la **survole**. Au scroll, le contenu **glisse sous la barre** avec un voile
> dégradé (opaque derrière la status bar pour garder l'horloge lisible, transparent au bas pour laisser
> le contenu apparaître en fondu sous le centre vide). versionName 0.17.24 → 0.17.25.

**Drapeaux — vue (#603/#665)**

- **Top bar en surimpression (#665)** : la liste remplit désormais tout l'espace et passe **sous** la
  barre du haut au lieu d'être poussée dessous. Le premier élément reste calé juste sous la barre (la
  hauteur de la barre est mesurée et réservée), mais au défilement le contenu glisse dessous.
- **Voile translucide au scroll (#665)** : quand le contenu est défilé sous la barre, un **dégradé**
  (couleur du fond de page, donc cohérent dans tous les thèmes y compris AMOLED) apparaît — opaque
  derrière la barre d'état (horloge lisible) et **transparent au bas** pour que le contenu apparaisse en
  fondu sous le centre vide. La barre reste transparente en haut de liste (rien à masquer).

---

## `0.17.24` — `internal` (dev) — 2026-06-28

> Vue Drapeaux (#603) — suite de la review dogfood : **repère « +lus » = anneau autour du drapeau**
> (variante A choisie par XaTriX, défaut ; œil en option), **avatar du compte à la taille standard**
> (32 dp, validé Codex), et **sheet d'appui-long enrichi** (« Aller à une page » + « Poster un
> message »). versionName 0.17.23 → 0.17.24.

**Drapeaux — vue (#603)**

- **Repère « +lus » sur l'icône (#661/#603)** : quand les sujets lus sont visibles, le glyphe de type
  (drapeau ou pastille) est entouré d'un **anneau** coloré (nouveau défaut). L'**œil** à droite du nom
  reste disponible en option dans les réglages d'affichage. Plus de double repère.
- **Avatar du compte — taille standard (32 dp)** : l'avatar de la barre du haut passe de 40 dp (taille
  d'avatar de *liste*) à 32 dp, la taille usuelle d'un avatar de *barre du haut* (validé Codex). Cible
  tactile 48 dp inchangée.
- **Sheet d'appui-long — « Aller à une page » (#15)** : nouvelle action qui ouvre un champ de saisie
  (validé 1…N) pour ouvrir le sujet directement à une page précise. Masquée pour les sujets d'une page.
- **Sheet d'appui-long — « Poster un message » (#15)** : nouvelle action qui ouvre directement
  l'éditeur de réponse du sujet (sur la dernière page, là où HFR ajoute le message).

---

## `0.17.23` — `internal` (dev) — 2026-06-28

> Vue Drapeaux (#603) — passe de review top bar dogfood : **noms d'onglets courts** (Cyan/Lurk/Fav/DT/
> Super), **option drapeau/pastille** du glyphe de type (#717), **avatar du compte** qui épouse le
> container (fond du container, **sans bordure**), **« Réglages d'affichage » disponible sur tous les
> onglets** (dont DT/Super), et **tap propre** des deux zones du container gauche. versionName
> 0.17.22 → 0.17.23.

**Drapeaux — vue (#603)**

- **Option drapeau / pastille (#603/#665, #717)** : nouveau réglage « Repère du type actif » — le glyphe
  du type dans la barre du haut est l'icône drapeau colorée (défaut) ou une pastille colorée.
- **Noms d'onglets courts** : le container gauche affiche Cyan / Lurk / Fav / DT / Super.
- **Avatar du compte** : le fond suit le container (`surfaceContainerHigh`) et la bordure est retirée —
  le PP rond s'intègre proprement ; l'identité reste lisible via l'initiale teintée. Options bordure /
  fond transparent à venir (#718, placeholders grisés dans le sheet).
- **« Réglages d'affichage » sur tous les onglets** : l'entrée est désormais disponible sur DT et Super
  (qui n'ont pas la loupe) — les réglages sont globaux et le menu n'existe que pour un compte connecté.
- **Tap propre du container gauche** : chaque zone (drapeau / type) épouse son extrémité de pilule au
  tap (demi-pilules), fini le rectangle arrondi flottant.

---

## `0.17.22` — `internal` (dev) — 2026-06-28

> Vue Drapeaux (#603) — finitions top bar + correctifs dogfood : **avatar du compte rond**, **ombre
> moche au swipe supprimée**, **container gauche en 2 zones** (drapeau → menu, type + « +lus » → toggle
> direct), **menu rapide restylé** (drapeaux trailing à droite, « Afficher les lus » retiré),
> **recherche sans saut de hauteur**, **indicateur « +lus » configurable** œil/anneau (#661), et
> **sheet d'appui-long v2** (rangée rapide ≠ liste, #676). versionName 0.17.21 → 0.17.22.

**Drapeaux — vue (#603)**

- **Container gauche — 2 zones (#603/#665)** : le sélecteur devient deux zones distinctes — le drapeau
  de la section (drapal-icône coloré) ouvre le menu rapide ; le nom du type + l'indicateur « +lus »
  bascule directement le « +lus » au tap (Cyan/DT). L'indicateur « +lus » vit dans la zone type.
- **Menu rapide restylé (#603)** : libellé à gauche, drapeau coloré du type à droite (trailing) ;
  l'entrée « Afficher les lus » disparaît (le toggle est désormais direct sur la zone type).
- **Recherche — hauteur constante (#603)** : ouvrir la recherche ne décale plus le contenu (le champ
  adopte la hauteur des containers).
- **Avatar du compte rond** : le badge compte (PP) devient circulaire (M3) pour épouser son container ;
  les avatars d'en-tête de posts gardent le carré arrondi.
- **Ombre de swipe supprimée (#660)** : le cadre gris d'élévation parasite autour du panneau pendant le
  balayage entre onglets est retiré (le geste reste signalé par le retour haptique + la transition).
- **Indicateur « +lus » configurable (#661)** : choix œil (défaut) ou anneau coloré, dans les réglages
  d'affichage Drapeaux.
- **Sheet d'appui-long v2 (#676)** : la rangée rapide (Ouvrir · 1er non-lu · Super favori · Partager)
  et la liste (Ouvrir à la dernière page · Copier le lien · Ouvrir dans le navigateur · Retirer) portent
  désormais des actions distinctes (fini le doublon).

---

## `0.17.21` — `internal` (dev) — 2026-06-28

> Vue Drapeaux (#603) — **refonte de la top bar** (nouveau look : deux containers arrondis, loupe
> rétractable, avatar, indicateur « +lus » en forme d'œil) + animation de **swipe entre onglets « slide
> au commit »** (#660) + **sheet d'appui-long** avec liste d'actions complète ET rangée d'accès rapide
> (#676). versionName 0.17.20 → 0.17.21.

**Drapeaux — vue (#603)**

- **Refonte de la top bar — nouveau look (#603)** : la barre plate laisse place à deux « containers »
  arrondis flottant sur un centre transparent. À gauche, le sélecteur d'onglet (drapal de la section +
  nom court + indicateur « +lus » en forme d'œil quand les lus sont affichés). À droite, une loupe
  rétractable (qui s'ouvre en champ de recherche plein largeur) et l'avatar du compte. Les bascules
  existantes (onglets, +lus, réglages d'affichage) restent dans le menu du container gauche. *(Suite à
  venir : défilement du contenu sous la barre #665, loader « redface », option D/C de l'indicateur.)*
- **Swipe entre onglets « slide au commit » (#660)** : le changement d'onglet par balayage glisse
  désormais directionnellement du bon côté (Material Shared Axis X) au lieu d'apparaître brusquement.
- **Sheet d'appui-long (#676)** : la liste verticale d'actions (libellés complets) revient et coexiste
  avec la rangée d'accès rapide en icônes ; « Retirer » reste en dernier, toujours confirmé par dialog.

## `0.17.20` — `internal` (dev) — 2026-06-27

> Vue Drapeaux (#603) — le texte explicatif du balayage de la section DT quitte la vue (où il flottait
> en bas de liste) pour rejoindre la **description du réglage « Section DT »**, au niveau de son
> activation (#662, demande XaTriX). La vue DT reste épurée. versionName 0.17.19 → 0.17.20.

**Drapeaux — vue (#603)**

- **Texte explicatif DT déplacé vers les réglages (#662)** : l'avertissement « seule la première page de
  la boîte de réception est balayée » n'apparaît plus dans la vue DT (ni en pied de liste, ni en
  sous-texte d'état vide). Il est désormais porté par la **description du réglage « Section DT »**
  (Réglages › Drapeaux), là où l'utilisateur active la section — l'explication est lue au bon moment et
  la vue reste épurée.

## `0.17.19` — `internal` (dev) — 2026-06-27

> Vue Drapeaux (#603) — finitions sur retour dogfood : les états vides visuels (#662) couvrent
> maintenant aussi les onglets **DT** et **Super Favoris**, le smiley de l'option humoristique n'est
> plus pixelisé (#662), et le drapeau favori ambre (#690) gagne une **option de contour** (fin liseré
> sombre) pour mieux ressortir sur fond clair. versionName 0.17.18 → 0.17.19.

**Drapeaux — vue (#603)**

- **États vides DT & Super Favoris (#662)** : les onglets DT et Super Favoris affichent désormais le
  même état vide visuel (icône/smiley + titre + sous-texte) que les onglets de drapeaux, au lieu d'un
  simple libellé. L'état DT « aucune non-lue » conserve le caveat de balayage (seules les conversations
  récentes sont listées) en sous-texte.
- **Smiley de l'option humoristique dé-pixelisé (#662)** : le smiley perso `[:eric le looser]` est une
  petite photo (~47×50 px), pas du pixel-art — l'agrandissement « net » précédent le transformait en
  blocs. Filtrage lissé + taille réduite : il reste propre.
- **Option « Contour du marqueur » (#690)** : nouvelle bascule GLOBALE (réglages d'affichage des
  Drapeaux, désactivée par défaut) qui dessine un fin liseré sombre (0,5 dp) autour de l'indicateur de
  couleur, pour mieux détacher l'ambre des favoris sur fond clair. S'applique à toutes les formes de
  marqueur (barre / pastille / point) et à tous les onglets.

## `0.17.18` — `internal` (dev) — 2026-06-27

> Vue Drapeaux (#603) : les onglets vides ont enfin un vrai état visuel (icône + message par onglet,
> avec une option « états vides humoristiques » qui affiche un smiley perso HFR, #662), et les drapeaux
> cyan des sujets épinglés des catégories sans sous-catégorie (ex. « IA ») réapparaissent (#251).
> versionName 0.17.17 → 0.17.18.

**Drapeaux — vue (#603)**

- **États vides visuels (#662)** : un onglet sans élément n'affiche plus un simple libellé mais un état
  vide visuel — icône fine + titre + sous-texte propre à l'onglet (Mes sujets / Lu / Favoris). Une
  nouvelle option **« États vides humoristiques »** (Réglages › Drapeaux, désactivée par défaut)
  remplace l'icône par un smiley perso HFR. Le texte porte tout le sens, donc TalkBack lit le même état
  dans les deux cas. La vue groupée filtrée (« masquer les catégories sans non-lu ») garde un message
  factuel distinct.
- **Drapeaux cyan des sujets épinglés récupérés (#251)** : les endpoints REST des drapeaux excluaient
  les sujets épinglés (sticky) flaggés dans les catégories **sans sous-catégorie** (ex. cat « IA ») —
  un drapeau cyan posé sur le sujet épinglé des règles restait invisible. Un supplément REST-only
  (lecture de la première page de `topics/last`, sans repli HTML) les récupère et les fusionne dans la
  liste. Best-effort : un échec de cette lecture ne fait pas échouer tout l'écran.

## `0.17.17` — `internal` (dev) — 2026-06-27

> Vue Drapeaux (#603) : la couleur du drapeau favori passe à un jaune-ambre lisible sur clair comme sur
> sombre (#690, choix « D » des testeurs), et le défilement de chaque onglet (Mes sujets / Lu / Favoris)
> est désormais indépendant — il ne « bave » plus d'un onglet à l'autre (#695). versionName 0.17.16 → 0.17.17.

**Drapeaux — vue (#603)**

- **Couleur du favori lisible sur fond clair (#690)** : le jaune Material Yellow 600 (`#FDD835`) se
  noyait sur le thème clair (fond crème, contraste ~1,2:1). Il passe à Material Amber 600 (`#FFB300`),
  un jaune-ambre qui tient sur clair comme sur sombre (choix « D » des testeurs CharLee/thibw/XaTriX),
  sans aller jusqu'à l'ambre `#F9A825` jugé trop loin de l'identité du favori. Cyan et rouge inchangés.
- **Défilement indépendant par onglet (#695)** : les onglets Mes sujets / Lu / Favoris partageaient un
  seul état de liste, donc la position de défilement « bavait » d'un onglet à l'autre. Chaque onglet a
  désormais son propre état de liste (préservé au changement d'onglet et à la rotation).

## `0.17.16` — `internal` (dev) — 2026-06-27

> Vue Drapeaux (#603), correctifs : les sujets cyan d'une catégorie ajoutée récemment sur HFR (ex. « IA »)
> réapparaissent — le fan-out interrogeait une liste de catégories périmée et sautait silencieusement la
> nouvelle catégorie (#251) ; et la couleur du drapeau favori repasse au jaune, elle virait au vert (#690).
> Build dev ; versionCode au dispatch. versionName 0.17.15 → 0.17.16.

**Drapeaux — vue (#603)**

- **Cyan manquant d'une catégorie récente corrigé (#251)** : pour aller chercher les drapeaux, l'app
  énumère les catégories du forum ; elle lisait la liste mise en cache 24 h via son émission « périmée
  d'abord », donc une catégorie créée sur HFR après le dernier rafraîchissement (ex. cat 32 « IA ») n'était
  jamais interrogée et ses sujets cyan restaient invisibles. Le fan-out demande désormais une liste de
  catégories fraîche quand le cache est périmé (`ForumRepository.getCategories(forceRefreshIfStale = true)`,
  une lecture en cache si frais, un appel réseau si périmé/froid).
- **Couleur du drapeau favori repassée au jaune (#690)** : le marqueur favori était en Material Lime 500,
  qui se lit vert à l'écran ; il passe en Material Yellow 600 (`#FDD835`), franchement jaune, sans dériver
  vers l'ambre. Cyan et rouge inchangés.

## `0.17.15` — `internal` (dev) — 2026-06-27

> Refonte de la vue Drapeaux (#603), polish : la barre du bas en mode icônes seules passe à 52 dp avec
> un item dédié (14 dp d'air autour de l'icône, indicateur M3 actif, nom accessible des onglets corrigé),
> et l'espacement des bandes de catégorie passe du preset D au preset C (les bandes paraissaient trop
> serrées) (#671). Build dev ; versionCode au dispatch. versionName 0.17.14 → 0.17.15.

**Drapeaux — vue (#603)**

- **Barre du bas icônes seules à 52 dp (suite #666)** : quand les libellés sont masqués, la barre du bas
  passe de 56 à 52 dp, construite à partir d'un item dédié — l'icône 24 dp est centrée avec 14 dp d'air
  au-dessus et en dessous, l'indicateur actif (pilule M3) revient derrière l'icône sélectionnée. Corrige
  au passage un manque d'accessibilité : en mode icônes seules les onglets n'avaient pas de nom annoncé.
- **Espacement des bandes de catégorie — preset C (#671)** : l'air autour des bandes de catégorie passe
  du preset D (trop serré pour la hauteur des bandes) au preset C ; un réglage utilisateur dédié arrivera
  plus tard.

## `0.17.14` — `internal` (dev) — 2026-06-27

> Refonte de la vue Drapeaux (#603), lot suivant : le menu déroulant du sélecteur d'onglet expose
> maintenant le « +lus » et les réglages d'affichage (#661), le re-tap de l'onglet Drapeaux depuis un
> sous-écran ramène à la racine (#679), et le sheet d'appui-long sur un sujet passe à 5 actions sur une
> ligne (#676). Build dev ; versionCode au dispatch. versionName 0.17.13 → 0.17.14.

**Drapeaux — vue (#603)**

- **Menu du sélecteur d'onglet plus découvrable (#661)** : le menu déroulant (icône drapeau colorée en
  haut à gauche) propose désormais, en plus du changement d'onglet, l'entrée contextuelle « Afficher /
  Masquer les lus » (sur Cyan et DT) et « Réglages d'affichage » — deux actions auparavant atteignables
  seulement par un re-tap d'onglet ou de la barre du bas.
- **Re-tap de l'onglet Drapeaux = retour à la racine (#679)** : re-taper l'onglet Drapeaux alors qu'on
  est dans un sous-écran (un sujet ouvert depuis un drapeau) revient à la liste des drapeaux, au lieu
  d'armer par erreur le menu de configuration rapide.
- **Sheet d'appui-long — 5 actions sur une ligne (#676, mockup F2)** : l'appui long sur un sujet présente
  ses actions (Ouvrir / Super favori / Copier / Navigateur / Retirer) sur une seule rangée de boutons au
  lieu d'une liste verticale ; « Retirer » reste rouge et passe toujours par la confirmation. Le
  sous-titre redondant sous le titre du sujet a été retiré (l'info reste dans le bloc métadonnées).

## `0.17.13` — `internal` (dev) — 2026-06-27

> Suite #666 : la barre du bas raccourcit réellement (icônes seules, 56 dp) quand les libellés sont
> masqués — auparavant elle conservait la hauteur réservée aux libellés. Build dev ; versionCode au
> dispatch. versionName 0.17.12 → 0.17.13.

**Réglages / Navigation (#666)**

- **Barre du bas plus courte sans les libellés** : libellés masqués (*Réglages > Affichage > Barre de
  navigation*), la barre du bas passe à 56 dp en icônes seules au lieu de garder les ~64 dp réservés à la
  rangée de libellés (téléphone uniquement ; rail / tiroir des écrans larges inchangés). Cible tactile
  conservée ≥ 48 dp. Le « short bar » expressif Material 3 étant `internal` dans le BOM courant, la barre
  compacte est bâtie sur le `NavigationBarItem` stable. Signalé par XaTriX.

## `0.17.12` — `internal` (dev) — 2026-06-26

> Fix dogfood : l'amorce du pull-to-refresh ne « repop » plus en fin de chargement. Build dev ;
> versionCode au dispatch. versionName 0.17.11 → 0.17.12.

**Drapeaux (#603)**

- **Amorce pull-to-refresh — plus de re-pop en fin de load** : à la fin d'un rechargement, l'indicateur
  rond réapparaissait brièvement (puis disparaissait) pendant que la liste revenait à sa position de
  repos — `isRefreshing` repassait à `false` alors que la distance de tirage n'était pas encore revenue
  à 0. Une garde « settling » masque l'amorce jusqu'au retour complet au repos (signalé par XaTriX).

## `0.17.11` — `internal` (dev) — 2026-06-26

> Polish dogfood : retour visuel au tirage du swipe-to-refresh. Build dev ; versionCode au dispatch.
> versionName 0.17.10 → 0.17.11.

**Drapeaux (#603)**

- **Amorce au pull-to-refresh** : tirer la liste vers le bas affiche de nouveau un indicateur pendant
  le geste (il avait été retiré), puis il s'efface dès que le rechargement démarre — la fine barre du
  haut prend le relais (plus de double indicateur). Vaut pour les onglets de drapeaux et la liste DT.

## `0.17.10` — `internal` (dev) — 2026-06-26

> Lot 1 dogfood (4 sur 4) : le réglage des libellés de la barre du bas, dernier item du lot. Build dev ;
> versionCode au dispatch. versionName 0.17.9 → 0.17.10.

**Réglages / Navigation (#666)**

- **Afficher / masquer les libellés de la barre du bas** : nouveau réglage dans *Réglages > Affichage >
  Barre de navigation* (activé par défaut). Désactivé, la barre du bas n'affiche que les icônes (plus
  compacte). Réglage global, persistant.

## `0.17.9` — `internal` (dev) — 2026-06-26

> Lot 1 dogfood (3 sur 4) : bugs swipe + navigation et icône de catégorie. Le réglage des libellés de
> la barre du bas (#666) suivra dans une release dédiée. Build dev ; versionCode au dispatch.
> versionName 0.17.8 → 0.17.9.

**Drapeaux (#603)**

- **Swipe entre onglets — animation du bon côté (#660)** : au changement d'onglet validé, le nouvel
  onglet apparaît centré net au lieu de glisser depuis le mauvais côté.
- **Swipe cyclique (#663)** : balayer au-delà du dernier onglet revient au premier (et inversement).
- **Icône Intelligence Artificielle (#664)** : la catégorie IA (nouvelle sur HFR) a enfin son icône au
  lieu du glyphe générique.

**Navigation (#667)**

- **Retour depuis un onglet secondaire** : à la racine des Réglages (ou Forum/Recherche/Messages), le
  bouton retour revient à l'onglet précédent au lieu de fermer l'application.

## `0.17.8` — `internal` (dev) — 2026-06-26

> Polish dogfood : resserrage de l'espacement entre la barre de recherche et les bandes de catégorie
> (preset D « minimal » validé par XaTriX sur l'inspecteur d'espacement). Build dev ; versionCode au
> dispatch. versionName 0.17.7 → 0.17.8.

**Drapeaux (#603)**

- **Espacement resserré (vue groupée)** : l'air au-dessus et autour des bandes de catégorie était jugé
  trop grand. Slot de la barre de chargement 10 → 4 dp, marge basse de la barre de recherche 8 → 2 dp
  (la bande remonte sous la barre), hauteur min des bandes 44 → 34 dp et padding vertical → 4 dp.
  La cible tactile de la bande passe sous la reco Material 48 dp / WCAG AAA 44 dp mais reste au-dessus
  du plancher WCAG 2.2 AA (24 dp) — compromis densité assumé.

## `0.17.7` — `internal` (dev) — 2026-06-26

> Hotfix dogfood : le menu de réglages rapides ne défilait pas, rendant le sélecteur de style de bande
> inaccessible. Build dev ; versionCode au dispatch. versionName 0.17.6 → 0.17.7.

**Drapeaux (#603, #673)**

- **Menu de réglages rapides scrollable** : le bottom sheet a grossi (marqueur, titre 1 ligne, style de
  bande…) et débordait sans défiler — les options du bas (dont le style de bande) étaient injoignables sur
  petits écrans. Le contenu défile désormais ; tout reste accessible.

## `0.17.6` — `internal` (dev) — 2026-06-26

> Suite dogfood : la barre de chargement décalait le contenu, et les états vides étaient hétérogènes.
> Build dev ; versionCode au dispatch. versionName 0.17.5 → 0.17.6.

**Drapeaux (#603)**

- **Barre de chargement** (#671) : un slot de hauteur fixe lui est réservé sous la barre du haut — elle
  n'apparaît/disparaît plus en décalant la liste et les bandes de catégorie. Le slot fait aussi office
  d'espace dédié entre la search bar et le début de la liste.
- **Messages d'état vide homogénéisés** (#662) : forme courte uniforme (« Aucun(e)… », sans point ni
  instruction collée) ; le « Aucune conversation non lue » du DT ne traîne plus son rappel « re-tape ».

## `0.17.5` — `internal` (dev) — 2026-06-26

> Suite dogfood v184 : le rond de chargement persistait sur le pull-to-refresh manuel. Build dev ;
> versionCode au dispatch. versionName 0.17.4 → 0.17.5. Codex GO + CI verte.

**Drapeaux (#603, #659)**

- **Plus aucun rond de chargement** : l'indicateur circulaire du pull-to-refresh est retiré
  (`indicator = {}`) sur les onglets drapeaux ET DT. La fine barre de progression en haut devient
  l'unique repère de chargement (manuel, auto et initial). Le geste swipe-down déclenche toujours le
  refresh. Retrait du flag `isManualRefreshing` introduit en v184 (devenu inutile).

## `0.17.4` — `internal` (dev) — 2026-06-26

> Vue Drapeaux : 4 styles de bande de catégorie au choix (#656) + correction du rond de chargement à
> l'auto-refresh (#657). Build dev ; versionCode au dispatch. versionName 0.17.3 → 0.17.4. Codex GO + CI verte.

**Drapeaux (#603)**

- **Styles de bande de catégorie au choix** (menu d'affichage, vue groupée) : Sobre (défaut, = l'actuel),
  Bloc (bloc tonal), Accent (barre latérale + icône teintée), Puce (nom dans une pastille). Réglage global ;
  les 2 styles d'origine transparents sont opacifiés pour le sticky header.
- **Bug corrigé** : le rond de chargement (pull-to-refresh) ne s'affiche plus pendant l'auto-refresh
  (atterrissage / changement d'onglet / retour) — seule la barre du haut reste. Le geste manuel garde son rond.

## `0.17.3` — `internal` (dev) — 2026-06-25

> Suite du dogfood 0.17.2 (#653 + #654). Build dev ; versionCode au dispatch. versionName 0.17.2 → 0.17.3.

**Finitions (#653, #654)**

- **Option « titre sur une seule ligne »** dans le menu d'affichage des Drapeaux : tronque le titre des
  sujets à une ligne au lieu de deux (réglage global, via CompositionLocal).
- **Bande de catégorie allégée** (vue groupée « par catégorie ») : sous-titre minimal (nom en capitales
  espacées + filet fin) au lieu du bloc plein `surfaceVariant`, moins lourd.

## `0.17.2` — `internal` (dev) — 2026-06-25

> Polish #2 de la vue Drapeaux suite au dogfood 0.17.1 (#651). Build dev ; versionCode au dispatch.
> versionName 0.17.1 → 0.17.2. Bug du menu rapide analysé + corrigé (Codex). CI verte.

**Finitions (#651)**

- **Couleurs retonées** (les valeurs HFR pures étaient criardes) : favori → vert-lime `#CDDC39`, DT →
  fuchsia `#D500F9`, cyan/rouge reviennent aux tons Material.
- **Icône du menu Drapeaux** : retour au glyphe propre (le drapeau pixel-art était trop brut à petite taille).
- **Bug corrigé** : le menu de config rapide s'ouvrait tout seul en changeant de catégorie ou au retour.
- « +lus » : libellé nettoyé (plus de point médian).
- Liseré discret autour de l'avatar du compte.
- Bandes de catégorie un peu moins hautes ; flèche « › » de catégorie à la bonne taille (était un bug).

## `0.17.1` — `internal` (dev) — 2026-06-25

> Polish de la vue Drapeaux suite au dogfood (#648). Build dev ; versionCode alloué au dispatch.
> versionName bumpé 0.17.0 → 0.17.1 (évite le doublon F-Droid). Codex GO + CI verte.

**Finitions (#648)**

- **Couleurs des drapeaux** alignées sur les valeurs exactes des gifs HFR : cyan `#00FFFF`, rouge
  `#FF0000`, favori `#F0F83F` (jaune-lime) ; nouveau **DT en fuchsia** `#FF00FF`.
- **Icône d'ouverture du menu Drapeaux** = le drapeau de Redface 2 (vectorisé, teinté selon l'onglet),
  à la place du glyphe Material générique.
- **Barre de recherche sur une seule ligne** (plus de retour à la ligne du contenu).
- **Suppression du bouton d'affichage en double** dans l'app bar — le menu s'ouvre en re-tapant
  l'onglet Drapeaux de la barre du bas.
- **Suppression du rond de chargement central** : la barre fine du haut couvre désormais aussi le
  chargement initial.
- La **barre de couleur épouse la hauteur de la ligne** (correct sur les titres 2 lignes).

## `0.17.0` — `internal` (dev) — 2026-06-25

> Build dev (Play internal « Redface 2 dev » + F-Droid .dev) ; versionCode alloué au dispatch par le
> registre de tags git. versionName bumpé 0.16.0 → 0.17.0. Chaque PR du payload : review Codex + CI
> verte ; passe de revue à 4 agents (opus) sur le code mergé, corrections appliquées (#643).

Refonte complète de la **vue Drapeaux** (#603, ADR-017) — 8 PRs.

**Nouveautés**

- **Search app bar** « façon Réglages » : icône drapeau de l'onglet courant (sélecteur d'onglet),
  barre de recherche (filtre client des drapeaux), photo de profil. Remplace l'ancien header + tab row.
- **Liste refondue** : marqueur gauche configurable (**barre de couleur** par défaut, pastille à icône,
  ou point), pastille « pages à lire », en-têtes de catégorie à vraies icônes Material Symbols.
- **Appui long** sur un drapeau → **bottom sheet** : métadonnées du sujet (créateur, dernier répondant,
  dates, position, réponses, catégorie), actions (ouvrir, copier le lien, navigateur), **super-favori
  local**, retrait. Plus de choix de couleur.
- **Barre de progression** M3 fine sous l'app bar pendant un chargement (manuel **et** auto-refresh).
- **Menu de config rapide** : re-tap de l'onglet Drapeaux de la barre du bas → réglages d'affichage
  (groupement, masquer lus, non-lus, **forme du marqueur**).

**Interne** : modèle de présentation pur testé en `:core:model` ; ADR-017 + rapport des 4 spikes.

**Différé** : hide-on-scroll, onglets configurables, densités avancées, indicateur « cité » (aucune
source serveur — jamais simulé).

## v179 — `0.16.0` — `open` (beta) — 2026-06-21

> Shippé en bêta (Play open testing « committed » + F-Droid .beta) le 2026-06-21, tag `app-v179`.
> versionName bumpé 0.15.0 → 0.16.0 ; versionCode alloué au dispatch par le registre de tags git.

Bêta **0.16.0** (open testing) — consolide le dev depuis la bêta 0.15.0 (`v174`). Double review
pré-promotion (Codex + workflow multi-flavors, 2 passes, **3 MAJOR corrigés**) ; chaque PR du payload
déjà review Codex + CI verte.

**Nouveautés**

- **DT/MultiMP — gérer les membres** (#606/#612) : le créateur d'un DT peut ajouter ou retirer des
  destinataires (via un post de réponse) ; HFR ajoute un message « Modération ». Correctif décisif :
  le formulaire de gestion est lu depuis `message.php` (le champ `newdest` y vit, pas dans la réponse
  rapide) — sans quoi l'éditeur ne s'affichait jamais.
- **DT — liste des participants** (#612) : bouton « Participants » → feuille déroulante (gère les gros DT).
- **Synchro position de lecture DT** (#597) : remontée auto vers le stockage MPStorage partagé (DTCloud),
  **en option, désactivée par défaut**, et seulement pour les DT déjà suivis (jamais de création/pollution).
- **Emojis qui tronquaient un message** (#594/#114) : caractères non supportés par HFR retirés avant l'envoi.

**Coulisses**

- Réconciliation lu/non-lu des MP avec le serveur (#531, cas re-unread, best-effort, gaté par date).
- Factorisation de la liste de posts topic↔MP (#351 c1/c2/c3 : `PostCardShell`/`PostListScaffold`/
  `PostIdentityHeader` partagés) — aucun changement visible (diff topic strictement nul).

---

## v174 — `0.15.0` — `open` (beta) — 2026-06-19

Bêta **0.15.0** (open testing) — promotion de tout le dev depuis la bêta 0.14.0 (`v156`). Revue 4-flavor
(code-review + review holistique + superpowers + Codex, seuil >60, **0 bloquant** ; 2 MAJOR corrigés avant le cut).

**Nouveautés**
- **Blacklist** #509 : masquer un utilisateur (menu post + fiche profil + sous-page Réglages) ; ses posts se replient derrière un placeholder.
- **Plein écran** #518 : masquer la barre de navigation Android (révélation auto + bouton retour flottant, options).
- **Pseudo créateur en doré** #221.
- **Couleur d'accent « Rouge REDFACE1 »** (option) + retrait du fond de mise en avant (TU 2788511).
- **Onglet DT** : MultiMP + reprise de lecture MPStorage, **non-lus par défaut**, clic sur l'onglet pour « +lus », pull-to-refresh (#6/#509).
- **Recherche dans le sujet** : mot/pseudo + filtre, **saut précédent/suivant** entre résultats, couvre **tout le sujet**, « aucun résultat » distinct d'une erreur (#546).
- Ligne « Suite à la page suivante » (#110), retour en haut au changement d'onglet Drapeaux (#106), option « Afficher l'ascenseur » (#105).

**Correctifs (revue bêta)**
- Blacklist : repli **en direct** désormais sur tous les chemins (refresh / réponse / suppression / recherche) #509.
- Badge MP décrémenté à l'ouverture d'un MultiMP via l'onglet DT.
- Recherche : ne renvoie plus « aucun résultat » à tort sur un gros sujet (#586).

**Coulisses**
- Mécanique d'écriture MPStorage v1 (RMW guardée) ; contrat d'écriture validé en live (activation opt-in à venir, #6/#577).

Consolide les builds dev `v157–v173`. La bêta précédente `0.14.0`/`v156` reste documentée ci-dessous.

## v157–v170 — `0.14.0` — `internal` (dev) — 2026-06-18/19

Builds **dev (internal)** accumulés depuis la bêta 0.14.0 (`v156`), même `versionName 0.14.0`. À consolider en
entrées propres + bump `versionName 0.15.0` avant la prochaine bêta (le `CHANGELOG.md` racine reste à mettre à jour aussi).

- **v157** — Blacklist locale #509 (masquer un utilisateur : menu post + fiche profil + sous-page Réglages).
- **v158** — Plein écran #518 : masquer la barre de navigation Android (+ pseudo créateur doré #221).
- **v159** — Bouton retour flottant en plein écran (#518, option).
- **v160** — Fix régression images postées seules (#568).
- **v161** — Révélation auto de la barre système en plein écran (#518, multi-comportements).
- **v162** — Fix jitter de la barre système à l'arrivée en bas (#518).
- **v163** — Option couleur d'accent « Rouge REDFACE1 » + retrait du fond de mise en avant (TU 2788511).
- **v164** — Liseré post ciblé + pastille « Ajouté à la citation » hors du bandeau d'identité.
- **v165** — Post ciblé : bandeau d'identité teinté `tertiaryContainer` (remplace le liseré).
- **v166** — Onglet « DT » des Drapeaux = liste des MultiMP + reprise de lecture MPStorage (#509/#6).
- **v167** — Recherche intra-topic (`transsearch.php`) : mot/pseudo + filtre serveur (#150 suite ; next/prev différé).
- **v168** — Ligne « Suite à la page suivante » sur les pages intermédiaires d'un sujet (#110).
- **v169** — Changement d'onglet Drapeaux → retour en haut de liste (#106).
- **v170** — Option « Afficher l'ascenseur » (#105).
- *(mergé sans release)* — Mécanique d'écriture MPStorage v1 RMW **guardée** (POST différé, non observé live, #6/#577).

## v156 — `0.14.0` — 2026-06-17

**Statut** : `open` (track open testing — canal beta, Play Edit committed) + F-Droid `.beta`
**Commit** : promotion dev→main #558 (`182c4fb`), tag `app-v156`.
**Contenu depuis la 0.13.0/v145** : dogfoodé sur le canal dev (v146 → v155).

> `0.13.0` ayant déjà été shippé en bêta (v145), le `versionName` est bumpé en `0.14.0` (la garde CI refuse deux bêtas au même `versionName`). Le `versionCode` final a été alloué au dispatch par le registre de tags : **`app-v156`** (le candidat noté ici était `v155`, décalé d'un cran par les builds dev intercalés).

### Added
- **Signatures des posts** (#330) : la signature de l'auteur s'affiche sous le message, derrière un réglage dédié.
- **Avatar du compte connecté** (#479) dans la barre du haut des listes.
- **Repli des longues citations** (#332) : les citations de premier niveau trop longues sont repliées avec un bouton afficher/masquer, désactivable dans les réglages.
- **Barre d'actions des drapeaux** (#411) : masquée au défilement vers le bas, révélée vers le haut, et toujours visible en bas de page.

### Changed
- **Ligne de métadonnées des sujets unifiée** (#376) entre Drapeaux, Catégorie et Recherche.
- **Boutons-icônes harmonisés** (#360) sur des vecteurs en trait, flèche retour plus épaisse.
- **FAB « nouveau sujet »** (#482) réduit en icône seule au défilement.

### Fixed
- **Drapeaux — recalage en haut** (#546) après le rafraîchissement auto à l'atterrissage : les sujets fraîchement remontés sont visibles sans scroller, le retour depuis un topic garde la position.
- **Séparateur de signature** (#550) : la ligne web « --------------- » n'est plus rendue dans les signatures sous les posts.
- **Couleurs de signature** (#553) : les signatures sont rendues dans la couleur neutre du thème ; les couleurs `[color]` de l'auteur (pensées pour le fond blanc web, illisibles sur le thème de l'app) sont ignorées.

### Perf
- **Images de bloc** (#249) : encart réservé + shimmer + crossfade, anti-saut de mise en page (CLS).

### Infra
- **Overlay de debug** (#445, canal dev) : contours des composants Compose pour le diagnostic de layout.

---

## v145 — `0.13.0` — 2026-06-16

**Statut** : `open` (track open testing — canal beta, Play Edit committed) + F-Droid `.beta`
**Commit** : promotion dev→main (cf. PR de promotion)
**Contenu depuis la 0.12.0/v136** : dogfoodé sur le canal dev (v137 → v144).

> `0.12.0` ayant déjà été shippé en bêta (v136), le `versionName` est bumpé en `0.13.0` (la garde CI refuse deux bêtas au même `versionName`).

### Added
- **Refonte complète des Réglages** (#494) : Réglages devient un 5ᵉ onglet dédié de la barre du bas (icônes Material Symbols, #511), racine « catégories d'abord » avec sous-vues par catégorie (#512), recherche dans les réglages avec résultats à plat + fil d'Ariane (#514), catalogue « À venir » et microcopie épurée (#517).
- **Transitions de navigation** (#513) : shared-axis X + fade-through entre onglets, geste de retour prédictif.
- **Search app bar translucide** (#519, #515) : barre de recherche qui se fond au scroll, bottom bar plus compacte (~64 dp), contenu qui passe sous la barre.
- **Marqueur « · édité »** (#483) inline sur la ligne de date d'un post édité.
- **Persistance de l'état des sondages** (#465) : déplié/replié conservé en changeant de page dans un sujet.

### Fixed
- **Drapeaux — rafraîchissement auto** (#501) au changement d'onglet et à la reprise de l'app.
- **Badge MP non-lus** (#452, #453) : l'option de désactivation coupe réellement le réseau ; rafraîchissement à la lecture.
- **Lignes vides parasites** (#466) : paragraphes séparés par des `&nbsp;` orphelins correctement rendus.
- **En-tête de post stable** (#476) quand on coche/décoche pour le multiquote.
- **Upload d'images durci** (#474) : provider Imgur + repository, erreurs réseau mieux typées.
- **Bande noire sous le contenu** au-dessus de la bottom bar (#529) supprimée (inset bottom-only).
- **Écritures de préférences** (#507) déplacées sur un scope applicatif.

### Infra
- CI éclatée par type de tâche (#491), garde-fou de test drapeaux « dernier posteur = last_author » (#331), doc vivante des limitations connues (#419).

---

## v136 — `0.12.0` — 2026-06-14

**Statut** : `open` (track open testing — canal beta, Play Edit committed) + F-Droid `.beta`
**Commit** : promotion dev→main (cf. PR de promotion)
**Contenu depuis la 0.11.0/v132** : dogfoodé sur le canal dev (v133 → v135).

> `0.11.0` ayant déjà été shippé en bêta (v132), le `versionName` est bumpé en `0.12.0` (la garde CI refuse deux bêtas au même `versionName`).

### Added
- **Éditeur — mode d'insertion d'image** (#500) : choix entre image réduite (défaut) et pleine taille dans les Réglages ; saut de ligne automatique entre les images d'un upload multiple ; bouton « Uploader » désormais toujours visible.
- **(DT) Stockage MP cross-app** (#499, #502) : moteur de découverte/lecture du conteneur MPStorage partagé (compatible DTCloud/MultiMP) + écran d'inspection en lecture seule, accessible depuis Réglages → section DT (caché pour les utilisateurs normaux).

### Fixed
- **Pagination des listes MP au-delà de la page 2** (#503) : sur une boîte authentifiée, les numéros de page sont des liens obfusqués (`md_cryptlink`) dès la page 2 ; ils n'étaient pas lus, donc le total de pages retombait à la page courante. Affectait notamment la découverte du conteneur MPStorage (« aucun MP de stockage » à tort sur des comptes qui en possèdent un). Test de régression ajouté.

---

## v132 — `0.11.0` — 2026-06-13

**Statut** : `open` (track open testing — canal beta, Play Edit committed) + F-Droid `.beta`
**Commit** : `4fd2fb02` (promotion #493 dev→main)
**Fichier** : AAB `redface2-beta-v132-4fd2fb0.aab` → track open testing + tag `app-v132` pour F-Droid beta

**Contenu depuis la 0.10.0/v126** : dogfoodé sur le canal dev (v127 → v131).

### Added
- **Upload d'images depuis l'éditeur** (#459) : bouton « Uploader » → sélection galerie, upload chez l'hébergeur, insertion `[img]` au curseur.
- **Upload multi-images** (#490) : sélecteur multi (jusqu'à 10), upload séquentiel dans l'ordre de sélection, compteur « n/N », arrêt à la première erreur (images déjà insérées conservées) ; validé sur S10e.
- **Choix de l'hébergeur d'images** dans les Réglages (#459/#474) : diberie ou imgur (Client-ID Imgur perso) ; message d'erreur d'upload précis (hébergeur + code HTTP).
- **Écran « Mes images uploadées »** avec suppression (#459).
- **Brouillons d'éditeur** (#405) : sauvegarde et restauration automatiques (cache Room).
- **Multi-quote** : bouton « + » par post pour empiler des citations (#436).
- **Sondages** : repliés par défaut + réglage « Déplier les sondages » (#456).
- **Drapeaux** : swipe entre les onglets + suppression par appui long (#457) ; filtre « Mes drapeaux » par (sous-)catégorie (#455) ; bandeau de catégorie cliquable vers le listing (#414).
- **Messages privés** : ouverture d'un MP sur sa dernière page + reprise de lecture locale (#430).
- **Affichage** : préréglages de densité + taille de police de lecture sur 3 crans (#287) ; écran de démarrage configurable — onglet + catégorie Forum au lancement (#458).

### Fixed
- **Upload diberie cassé** (#459/#474) : le `picID` renvoyé par diberie est un nombre JSON (pas une chaîne) — chaque upload échouait au parsing. Corrigé + test de régression sur fixture réelle.
- **Cloisonnement par compte** (#495/#496) : brouillons d'éditeur et positions de lecture MP liés au compte qui les a écrits — un changement de compte ne fuite plus le brouillon ni la position d'un compte vers l'autre.
- **Suppression de brouillon best-effort** (#497) : un post réussi n'est plus jamais bloqué (ni le brouillon laissé restaurable) si le nettoyage local échoue.
- **Garde-fous d'upload** (#496) : « Envoyer » désactivé tant qu'une image est en cours d'upload ; suppression diberie honnête (jamais annoncée « confirmée » côté hôte).

### Changed
- **`versionName` 0.10.0 → 0.11.0**.
- Listes densifiées : gouttière globale du NavHost retirée (#398/#287).

---

## v126 — `0.10.0` — 2026-06-12

**Statut** : `open` (track open testing) + F-Droid `.beta`
**Commit** : merge de promotion `fe6bda5e` (#451), tag `app-v126` (versionCode 126)
**Fichier** : AAB `bundleProdRelease` → track open testing + tag pour F-Droid beta

**Contenu depuis la 0.9.0/v113** : night-run 2026-06-11→12 + arbitrages du 12 + dernier round, dogfoodés sur le canal dev (v114 → v125).

### Added
- **Messages privés — écriture complète** : composer un nouveau MP (#301/#404) ; **picker de smileys** (Standard + recherche wiki, favoris priorisés) dans les deux éditeurs MP (#387) ; **badge de MP non lus** sur l'onglet Messages, cap « 9+ », désactivable (Réglages › Notifications, #313).
- **Messages privés — gestes de lecture** (#351 a+b) : pull-to-refresh, ascenseur, swipe de pages in-place ; chargement keep-content (la page affichée reste visible pendant le rechargement).
- **Citation multiple** (#291) + **marquage visuel** des posts ajoutés au panier — bordure + pastille « Ajouté à la citation » (#436, point 1).
- **Recherche** : filtre par auteur (`pseud=`) + « Derniers messages » depuis le profil (#403) ; **repli du formulaire en bandeau compact** une fois la recherche lancée, résultats pleine hauteur, « Modifier » ré-étend (#433).
- **Lecture topic** : marqueur « Dernier message du sujet » (#379) ; réglage pour masquer les boutons flottants de page (#383) ; pseudo cliquable vers le profil dans le menu de post (#395) ; « Supprimer » dans le menu de post (#418) ; palette smileys complète dans l'éditeur (#415).
- **MPStorage lecture seule v0.1** (#406, ADR-014) — fondation de l'onglet DT.

### Fixed
- **Saisie du nouveau MP sous le clavier** (#434, #275, #410) + curseur visible dans les éditeurs (#422) ; **le champ suit le curseur pendant la frappe** (#447 point 1, retour bêta-dev — le viewport défile pour garder le caret visible sous le clavier).
- **Parser** : lignes vides préservées et interligne naturel (#333, #280) ; citation contenant un spoiler (#393) ; **smiley inexistant rendu en token texte lisible** (#416).
- **Drapeaux** : favoris perdus au retour d'onglet (#384) ; pastille favori jaune dans « Mes sujets » (#432, Room v9) ; auto-refresh au retour d'un sujet (#431, #378, #331) ; snackbar invisible (#417) ; « +lus » masqués (#385) ; onglet « Mes sujets » sans retour à la ligne (ellipse, #446).
- Flash de thème clair au lancement (#407) ; un résultat de recherche atterrit sur le bon post via la redirection HFR (#277) ; « page précédente » atterrit en bas (#412) ; fuite inter-session du compteur de MP non lus (review PR #439).

### Changed
- **`versionName` 0.9.0 → 0.10.0**.
- **Le flavor dev ajoute `-dev.<build>` au versionName** (ex. `0.10.0-dev.124`) : les builds du canal dev sont enfin distinguables dans F-Droid et dans le footer (avant : dix entrées « 0.9.0 » identiques v114→v123).

---

## v113 — `0.9.0` — 2026-06-11

**Statut** : `open` (track open testing) + F-Droid `.beta`
**Commit** : merge de promotion `0313e8f4` (#400, candidat dev `bb3ee57b` + review Codex SHIP), tag `app-v113` (versionCode 113, ledger 112→113)
**Fichier** : AAB `bundleProdRelease` (`fr.forumhfr.redface2`) → track open testing + tag pour F-Droid beta

**Lot dogfooding du 2026-06-10 soir** : 7 PR mergées sur dev (#388–#392, #397, #399), dogfoodées en continu sur le canal dev (v106 → v112).

### Added
- **Barre d'actions de l'éditeur** — « Options | Smileys | Envoyer » épinglée au-dessus du clavier sur les trois éditeurs (post, sujet, MP) ; les toggles HFR (signature/smileys/notification) passent dans un bottom sheet ouvert par « Options » ; boutons secondaires en pilules tonales (#390).
- **Confirmation par double-bouton** (#312 v2) — le dialog modal disparaît : « Envoyer » s'arme (« Confirmer », couleurs tertiary), le fond se vide pendant les 4 s du compte à rebours (désarmement auto), le 2ᵉ appui envoie.
- **Champ de rédaction extensible** — le champ BBCode s'étire jusqu'à la barre d'actions (éditeur de post et réponse MP) ; aperçu ouvert = partage 50/50 avec scroll interne.
- **Double-tap pour rafraîchir** (#382) — double-tap n'importe où dans une page de sujet = re-fetch réseau (même retour visuel que le pull-to-refresh, tic haptique).
- **Section DT (opt-in)** — toggle Réglages › Drapeaux faisant apparaître un onglet « DT » placeholder ; le contenu (drapeaux synchronisés via MPStorage, #6) arrivera plus tard.

### Fixed
- **Pastilles lu/non-lu de l'onglet Forum** (#329) — la pastille de drapeau d'une ligne lue est atténuée (même grammaire que l'onglet Drapeaux) ; l'état visuel n'avait jamais été implémenté.
- **Libellé « Confirmer » cassé sur deux lignes** — les déclencheurs secondaires s'effacent pendant l'armement.
- **Gouttières réelles des posts** — le NavHost ajoutait déjà 8 dp par côté (hérité du bootstrap) : la liste n'ajoute plus rien, les posts ont enfin 8 dp réels par côté (dette du padding global tracée en #398).

### Changed
- **Lecture des posts** — bande d'identité teintée (avatar/pseudo/date) sur toute la largeur de la carte ; ~24 dp de largeur de lecture en plus ; grille uniforme 8 dp (rythme vertical aligné sur les côtés).
- **`versionName` 0.8.0 → 0.9.0**.

---

## v104 — `0.8.0` — 2026-06-10

**Statut** : `open` (track open testing) + F-Droid `.beta`
**Commit** : merge de promotion `918bb619` (#373), tag `app-v104` (versionCode 104, ledger 103→104)
**Fichier** : AAB `bundleProdRelease` (`fr.forumhfr.redface2`) → **track open testing** + tag pour F-Droid beta

**Troisième batch** : night-run 2026-06-10 (8 items, dont 7 features/fixes code) + lot dogfooding même journée, dogfoodé sur le canal dev (v102 → v103).

### Added
- **Menu contextuel de post** (#362) — icône « ⋯ » dans la barre du post : pseudo + avatar, numéro du post (déplacé ici), « Copier le lien de ce post », « Ouvrir dans le navigateur », date d'édition, nombre de citations sur la page ; « Alerter (à venir) » grisé.
- **Horodatage du dernier message** (#325) — dans les listes catégorie, recherche et drapeaux ; sur les drapeaux il est aligné à droite et jamais tronqué (le compteur de réponses, redondant avec p.X/Y, disparaît).
- **Vider le cache des images** (#314) — Réglages › carte Maintenance (mémoire + disque Coil).
- **Confirmation avant publication** (#312) — toggle Réglages (désactivé par défaut) ; couvre réponse, création de topic, édition de post et réponse MP, avec wording dédié MP.
- **Panne HFR vs coupure réseau** (#324) — les écrans de lecture distinguent « HFR est en panne » (5xx serveur) de « pas de connexion » ; la session expirée garde son bouton de reconnexion.

### Fixed
- **Résultats de recherche** (#277) — ouvrir un résultat atterrit sur la bonne page et le bon post (résolution par redirection HFR côté serveur ; budget réseau 3 s appliqué par OkHttp avec repli page 1 — durci post-review Codex de promotion).
- **Position de lecture par page** (#307) — revenir sur une page déjà visitée d'un sujet (swipe, pager, retour) reprend la position quittée au lieu du haut de page (cache session borné, priorité aux atterrissages deep-link/post-publication).
- **En-tête Recherche** réaligné sur le gabarit des autres onglets (titre et avatar n'étaient pas aux mêmes marges).

### Changed
- **`versionName` 0.7.0 → 0.8.0**.
- **En-tête Drapeaux** : icône engrenage à la place du libellé « Affichage » (libellé conservé pour TalkBack).
- ADR-013 « Lecture MP : partage topic↔MP, cache 3 étages, prefetch borné » ajoutée (statut Proposé).

---

## v101 — `0.7.0` — 2026-06-09

**Statut** : `open` (track open testing) + F-Droid `.beta`
**Commit** : tag `app-v101` (versionCode alloué par le registre de tags, plancher 72)
**Fichier** : AAB `bundleProdRelease` (`fr.forumhfr.redface2`) → **track open testing** + tag pour F-Droid beta

**Deuxième batch de fonctionnalités** dogfoodé sur le canal dev (v93 → v100) : écriture MP, ascenseur fast-scroll, pull-to-refresh, accès rapide poster, écran Réglages. Promotion `dev → main` puis ship beta.

### Added
- **Répondre à une conversation privée** (#301) — éditeur BBCode complet (barre d'outils, aperçu, options signature/smiley/notification e-mail), bouton « Envoyer » épinglé au-dessus du clavier ; calqué sur l'éditeur de post. La composition d'un nouveau MP depuis zéro reste à venir.
- **Ascenseur (scrollbar) de sujet** (#300) — indicateur de position + fast-scroll par glisser. Modèle de pouce à taille fixe avec ancrage intra-post fluide (pas d'à-coups, pas de « respiration » de la hauteur).
- **Pull-to-refresh d'une page de sujet** (#335) — tirer vers le bas recharge la page courante.
- **Accès rapide « poster » + changement de page en bas de sujet** (#283).
- **Écran Réglages « menu vitrine »** (#288) — catalogue des réglages présents et à venir (grisés, étiquetés par issue ou phase).

### Fixed
- **Flèche retour incohérente** (#355/#356/#357) — remplacement du glyphe texte « ← » (taille dépendante de la police et de la baseline système) par une icône vectorielle 24 dp rendue via material3 `Icon`, sur les écrans sujet, profil et messages privés.

### Changed
- **`versionName` 0.6.0 → 0.7.0**.
- Post-review Codex : le refetch silencieux après `hash_check` expiré en réponse MP **ne réécrase plus** les options choisies par l'utilisateur (#301, garde `optionsHydratedFromForm` alignée sur l'éditeur de post) ; le catalogue Réglages n'annonce plus l'écriture MP comme « à venir » (reformulé vers la composition d'un nouveau MP).

---

## v92 — `0.6.0` — 2026-06-08

**Statut** : `open` (track open testing) + F-Droid `.beta`
**Commit** : tag `app-v92` (versionCode alloué par le registre de tags, plancher 72)
**Fichier** : AAB `bundleProdRelease` (`fr.forumhfr.redface2`) → **track open testing** + tag pour F-Droid beta

**Première bêta du batch Phase 5** dogfoodé sur le canal dev (v87 → v91) : thème, lecture topic, suppression de post, bouton Envoyer, correctifs. Promotion `dev → main` (#342) puis ship beta.

### Added
- **Thème clair / sombre / système + AMOLED** (#286) — sélecteur dans les réglages, barres système synchronisées au thème effectif.
- **Suppression de ses propres posts** (#292) — bouton « Supprimer » (même gate que « Modifier »), dialog de confirmation, refresh in-place. Posts normaux uniquement (le 1er post = suppression du sujet entier, différée).
- **Barre de titre du topic** (#285) — rappel du titre + bouton retour vers la liste.
- **Compteur de page** (#284) — « page X/Y » visible en lecture.
- **Option « masquer la barre de titre en défilant »** (#338) — top bar repliable au scroll (réglage).
- **Badge « cité N fois »** (#239) sur les posts.
- **Bouton « Envoyer » épinglé au-dessus du clavier** — éditeurs de réponse et de nouveau topic en plein écran.

### Fixed
- **Sélection de texte impossible** en lecture d'un topic (#281).
- **Page bloquée après un post qui déborde** sur une nouvelle page (#226) — atterrissage force-refreshé sur la dernière page + scroll vers le post (contrat de nav `postSubmitOverflowLanding`).
- **Pseudo à espace mal décodé** (« Dintr-un+lemn ») (#260).
- **Titre du top bar qui devenait « Sujet »** au changement de page (#338).
- **Bouton « Envoyer » coupé** en plein écran (nav masquée sur les routes éditeur).
- **Barres système** incohérentes avec le thème.

### Changed
- **`versionName` 0.5.1 → 0.6.0**.
- Polish post-review (#341) : cache de titres (court-circuit recompose), couverture de tests `withTitle` / gates suppression.
- Dépendances : navigation androidx, kotlin runtime, mockk, github-actions, compose-bom 2026.05.01 ; routage CI Dependabot → dev.

---

## v86 — `0.5.1` — 2026-06-07

**Statut** : `open` (track open testing) + F-Droid `.beta`
**Commit** : tag `app-v86` (versionCode alloué par le registre de tags, plancher 72)
**Fichier** : AAB `bundleProdRelease` (`fr.forumhfr.redface2`) → **track open testing** + tag pour F-Droid beta

**Bump `versionName` 0.5.0 → 0.5.1.** Aucun changement fonctionnel vs v85 : même code (MP lecture, swipe, drapeaux par catégorie/type/non-lus, fix vie privée). Le bump corrige l'historique de version : v84 et v85 avaient été shippés tous deux sous `0.5.0`, créant un doublon « 0.5.0 » sur F-Droid (qui affiche par `versionName`). L'APK v84 a été retiré du dépôt F-Droid (workflow `prune.yml` de redface2-fdroid) et la v86 repart proprement en `0.5.1`.

### Changed
- **`versionName` 0.5.0 → 0.5.1** (re-label, pas de changement de code).
- **Guard CI anti-doublon** : `release.yml` refuse désormais un ship `channel=beta` dont le `versionName` n'a pas été bumpé vs la release beta précédente. Doc (guide release, instruction CHANGELOG) : bump `versionName` obligatoire avant un ship public.

---

## v85 — `0.5.0` — 2026-06-07

**Statut** : `open` (track open testing) + F-Droid `.beta`
**Commit** : tag `app-v85` (versionCode alloué par le registre de tags, plancher 72)
**Fichier** : AAB `bundleProdRelease` (`fr.forumhfr.redface2`) → **track open testing** + tag pour F-Droid beta

**Affichage des drapeaux dans la bêta 0.5.0** — les trois fonctionnalités drapeaux, déjà éprouvées sur le canal dev (v81/v82/v83), rejoignent la bêta ouverte ; la v84 livrait 0.5.0 sans elles.

### Added
- **#179 — Drapeaux/favoris regroupés par catégorie** dans les 4 onglets (Cyan/Lu/Favoris/Super), vue groupée par défaut (parité web), en-têtes de catégorie collants. Toggle vue plate/groupée + masquage des catégories sans non-lu dans les Réglages.
- **#309 — Affichage configurable par type de drapeau** : un menu « Affichage » (bottom sheet sur l'en-tête Drapeaux + miroir Réglages) permet à chaque onglet de résoudre son propre regroupement / masquage (master switch `flagsPerTabOverride`, fallback global).
- **#317 — Filtre « non-lus uniquement » par type de drapeau** : défaut adapté au type (Cyan = non-lus, Lu/Favoris = tout afficher), toggle persistant par onglet ; le re-tap cyan « +lus » bascule désormais un réglage persistant.

---

## v84 — `0.5.0` — 2026-06-07

**Statut** : `open` (track open testing) + F-Droid `.beta`
**Commit** : tag `app-v84` (versionCode alloué par le registre de tags, plancher 72)
**Fichier** : AAB `bundleProdRelease` (`fr.forumhfr.redface2`) → **track open testing** + tag pour F-Droid beta

**Deuxième bêta — premières vraies fonctionnalités utilisateur depuis l'ouverture du canal** (la 0.4.0/v72 n'apportait que l'industrialisation de la livraison) : lecture des messages privés et navigation par swipe dans les topics.

### Added
- **#298 — Messages privés classiques en lecture.** L'onglet Messages affiche
  maintenant l'inbox MP (`forum1.php?cat=prive`) et ouvre une conversation
  (`forum2.php?cat=prive&post=...`) en lecture seule. Les états MP se purgent au
  logout / changement de session et l'ouverture d'une conversation marque la ligne
  comme lue côté UI pour éviter un indicateur stale au retour.
- **#282 — Swipe gauche/droite pour changer de page dans un topic.** Geste horizontal
  « drag-follow » (la page suit le doigt, résistance amortie aux bords, retour haptique
  à l'armement et au commit, edge-glow discret), transition Topic→Topic instantanée pour
  supprimer la fenêtre morte. Le swipe ne déclenche jamais d'action destructive.

### Fixed
- **#316 — Fuite potentielle d'identifiant de conversation privée.** Les écrans MP
  n'affichent plus le message d'erreur brut : un throwable réseau/auth pouvait contenir
  l'URL `forum2.php?cat=prive&post=<id>`. Désormais message générique + « réessayer »
  uniquement, et le détail brut ne transite plus par l'état UI ni par le journal de
  diagnostics exportable.
- **Robustesse compteur de MP non lus** (relevé pendant la revue beta) : le fetch du
  compteur « MPs non lus » n'avale plus `CancellationException` via `runCatching` —
  l'annulation (changement de session, arrêt du collecteur) se propage désormais au lieu
  d'être journalisée comme un échec réseau, préservant la concurrence structurée.

### Changed
- **CD rev. 4 (#304)** : le `versionCode` n'est plus bumpé à la main — il est alloué au
  dispatch par le **registre de tags git** (`max(app-v<N>, plancher) + 1`), partagé entre
  les canaux beta et dev. Le dispatch se fait par canal (`workflow_dispatch -f channel=beta|dev`).
- **Durcissement CD beta (#316)** : `release.yml` échoue désormais **avant tout effet de
  bord** (création de tag/Release, notification F-Droid) si le secret Play est absent sur
  un canal qui publie sur Play, pour ne pas « brûler » un versionCode sans publication ; et
  un dispatch `channel=beta` exige `ref=main`.
- **Build** : `versionName` `0.4.0 → 0.5.0`.

---

## v72 — `0.4.0` — 2026-06-02

**Statut** : `open`
**Commit** : tag `app-v72` (Release GitHub cochée *pre-release* → track open testing)
**Fichier** : AAB `bundleProdRelease` (`fr.forumhfr.redface2`) uploadé sur le **track open testing** de l'app unique par la CD + tag pour F-Droid beta

**Passage en bêta.** Première release distribuée par la nouvelle CD routée par release-event (#233) : une Release GitHub *pre-release* déclenche le build prod + l'upload sur le **track open testing** de l'app `fr.forumhfr.redface2` + la notification F-Droid. Le bump mineur `0.3.x → 0.4.0` matérialise la sortie d'alpha. Pas de nouvelle fonctionnalité utilisateur depuis v71 (le rendu `[quote]`/`[img]` de v70/v71 est inclus) — la valeur de cette version est l'ouverture du canal bêta public et l'industrialisation de la livraison.

### Changed
- **Canal de distribution** : alpha (closed testing) → **bêta (open testing)**, **tracks de la même app `fr.forumhfr.redface2`** (modèle Play standard, pas une app par canal — un seul applicationId, plusieurs tracks).
- **Libellés in-app neutres** : « Paramètres bêta / Diagnostics bêta / Maintenance bêta » → « Paramètres / Diagnostics / Maintenance ». Le binaire est identique sur tous les tracks (promouvable open testing → production sans re-build), donc aucun marqueur de canal n'y est gravé ; l'indication « test » vient de la bannière testeur Play. (Le marqueur de phase éventuel reviendra/partira avec la 1.0.)
- **CD** : `release.yml` route par déclencheur vers le **track Play** — prerelease→open testing (beta), stable→production (draft, après approbation via l'Environment GitHub `production`), `workflow_dispatch`→internal (dev). Tous buildent et uploadent le **package prod** ; seul le track diffère. Durci par 5 passes de review Codex gpt-5.5 xhigh.
- **Build** : `app/build.gradle.kts` passe à `versionCode = 72`, `versionName = "0.4.0"`. Les 3 product flavors `channel` (prod/beta/dev, applicationId distincts) servent au **sideload dogfood local uniquement** — la CD n'uploade que `prod` sur Play.

---

## v71 — `0.3.31` — 2026-06-02

**Statut** : `closed`
**Commit** : tag `app-v71` après merge de la PR #258
**Fichier** : AAB uploadé sur le canal Play closed alpha + tag pour F-Droid

Hotfix rendu des images (régression #224 remontée en dogfood).

### Fixed
- **#257 — grandes images lentes/pixelisées + images-liens rendues petites.** Trois causes corrigées : (1) une image dans un `[url=…][img]` (« cliquable pour agrandir ») est désormais promue en **bloc pleine largeur cliquable** (ouvre le lien) au lieu de rester une petite vignette inline ; (2) le décode des `[img]` inline se fait à une **taille stable** (cap inline en px, `FIT`+`INEXACT`, mémoïsé) → plus de bitmap upscalé pixelisé pendant la croissance cold→mesuré ; (3) `measureIntrinsicMediaSize` utilise une **sonde bornée 1024 + `Precision.INEXACT`** au lieu de `Size.ORIGINAL` → plus de décode pleine résolution juste pour mesurer (ni d'upscale des petits médias). Gate : Codex gpt-5.5 xhigh + review 4-flavor opus (re-review Codex a attrapé un P1 de précision, corrigé).

### Changed
- **Build / release** : `app/build.gradle.kts` passe à `versionCode = 71`, `versionName = "0.3.31"`.

---

## v70 — `0.3.30` — 2026-06-02

**Statut** : `closed`
**Commit** : tag `app-v70` après merge des PR #248 / #254 / #246
**Fichier** : AAB uploadé sur le canal Play closed alpha + tag pour F-Droid

Phase 2 finish — rendu des `[quote]` / `[img]` (dogfood S25 + double review Claude/Codex).

### Fixed
- **#247 — `[quote]` nu non rendu en mode connecté.** Le parser reconnaît `table.oldquote` (variante servie au profil « classique » connecté, symétrique d'`oldcitation`) aux 3 sélecteurs de citation → le bloc est encadré au lieu de tomber en texte brut.

### Added
- **#252 — distinction visuelle du `[quote]` nu manuel.** Accent gris neutre `outline` + header « Citation » pour un `[quote]` tapé à la main (sans source), distinct de la citation sourcée (`[quotemsg=]`, accent rouge/or alterné par profondeur). `isBareQuote` dérive de l'absence de **toute** métadonnée source (author / numreponse / page) pour ne pas misclassifier un `[quotemsg]` de l'aperçu éditeur.
- **#224 — dimensionnement intrinsèque des `[img]` inline + promotion en bloc.** Mesure native (no-upscale + caps absolus, cap relatif converti en sp donc fontScale-safe) au lieu de la box fixe 240×180 ; un paragraphe « galerie » (images seules) dont une image dépasse les caps inline est promu en blocs full-width centrés (les images dans un `[url=]` restent inline pour garder le tap-through). Cold-fallback réduit à un carré d'une ligne (#253, plus de flash d'emoji géant avant mesure). Alignement vertical `TextBottom` pour les `[img]` et les smileys.

### Changed
- **Build / release** : `app/build.gradle.kts` passe à `versionCode = 70`, `versionName = "0.3.30"`.

---

## v69 — `0.3.29` — 2026-06-01

**Statut** : `closed`
**Commit** : tag `app-v69` après merge de la PR #245
**Fichier** : AAB uploadé sur le canal Play closed alpha + tag pour F-Droid

Lecture topic — rendu des blocs `[code]` (suite du dogfood #244).

### Fixed
- **#244 — Blocs `[code]` illisibles sur mobile.** `[code]` wrappe désormais dans la largeur de la carte au lieu de scroller horizontalement (une ligne longue ne montrait que son début). `[fixed]` conserve le no-wrap + scroll horizontal pour l'ASCII art / tableaux alignés en colonnes.

### Added
- **Gouttière de numéros de ligne sur `[code]`** (parité avec le rendu web HFR). Un numéro par ligne logique, peint en `drawBehind` via `TextLayoutResult` ; une continuation de soft-wrap n'est pas numérotée, ce qui lève l'ambiguïté wrap ↔ nouvelle ligne. Bloc forcé en LTR (review Codex). Couvert par `PostRendererCodeBlockRoborazziTest` (ligne qui wrappe + cas >9 lignes).

### Changed
- **Build / release** : `app/build.gradle.kts` passe à `versionCode = 69`, `versionName = "0.3.29"`.

---

## v68 — `0.3.28` — 2026-05-31

**Statut** : `closed`
**Commit** : tag `app-v68` après merge de la PR #230
**Fichier** : AAB uploadé sur le canal Play closed alpha + tag pour F-Droid

Phase 2 finish — corrections de fin de dogfood sur les actions d'écriture et l'écran Drapeaux.

### Fixed
- **#220 — Actions d'écriture masquées hors connexion.** Répondre, Citer, Modifier et Modifier-FP sont maintenant gated sur `canReply && isAuthenticated`, afin d'éviter d'ouvrir un éditeur qui ne peut échouer qu'au submit après logout ou cache topic périmé.
- **#225 — Drapeaux : suppression du double loader au swipe-to-refresh.** La liste reste affichée sous l'indicateur Material 3 au lieu de disparaître derrière un spinner central.
- **#229 — Drapeaux : swipe-to-refresh sur état vide ou erreur.** Les états vides/erreur remplissent maintenant l'écran et restent scrollables pour que le geste de refresh soit capté.

### Changed
- **Build / release** : `app/build.gradle.kts` passe à `versionCode = 68`, `versionName = "0.3.28"`.

---

## v67 — `0.3.27` — 2026-05-31

**Statut** : `closed`
**Commit** : tag `app-v67` après merge de la PR #228
**Fichier** : AAB uploadé sur le canal Play closed alpha + tag pour F-Droid

Phase 2 finish — correction du flux écrire/citer sur les catégories HFR sans sous-catégorie, notamment Intelligence Artificielle (`subcat=0` réel). La version durcit aussi le cache topic pour éviter qu'une ancienne base Room masque les boutons Reply/Citer/Edit après mise à jour.

### Fixed
- **#213 — Répondre sur une catégorie sans sous-catégorie.** Les formulaires HFR dont `force_subcat=false` et `subcat=0` sont maintenant considérés comme valides : le topic expose `canReply`, l'éditeur accepte `subcat=0`, et les guards réseau n'assimilent plus cette valeur à une sous-catégorie inconnue.
- **Citer sans `quoteRef` extrait du HTML topic.** L'action Citer dépend maintenant de `Topic.canReply`, pas de la présence d'un lien de citation dans chaque post. Le repository retombe sur le `numreponse` du post quand HFR ne fournit pas de `quoteRef` explicite.
- **Migration cache topic v6→v7.** Les pages topic migrées sont marquées stale (`fetchedAt=0`) pour forcer un refresh post-upgrade et éviter que `canReply=false` injecté par défaut ne cache les actions d'écriture jusqu'à expiration TTL.

### Changed
- **Tests / docs** : les fixtures browser-save ne sont plus utilisées pour prétendre valider `quoteRef` brut ; elles restent utiles pour `canReply` et `subcat=0`. Les specs et KDocs documentent `quoteRef` comme une optimisation optionnelle, pas comme une condition d'affichage de Citer.
- **Build / release** : `app/build.gradle.kts` passe à `versionCode = 67`, `versionName = "0.3.27"`.

---

## v66 — `0.3.26` — 2026-05-30

**Statut** : `closed`
**Commit** : tag `app-v66` après merge de la PR #222
**Fichier** : AAB uploadé sur le canal Play closed alpha + tag pour F-Droid

Phase 2 finish — dogfood du rendu adaptatif des smileys inline (#175) après les retours sur les buckets fixes. Cette version garde les smileys builtin sur leur petite taille connue et mesure les smileys perso à leur taille intrinsèque pour éviter à la fois les micro-smileys agrandis et les gros smileys qui chevauchent le texte.

### Changed
- **#175 — Smileys inline à taille intrinsèque.** Les smileys perso ne passent plus par un bucket fixe unique `70×50` : l'app mesure leur taille native via Coil, applique un no-upscale, un cap absolu et un cap relatif de largeur façon RF1/HFR web. Les micro-smileys restent petits, les `70×50` dominants restent lisibles, et les très gros sprites sont réduits au lieu de déborder.
- **Ligne de texte adaptative pour les smileys hauts.** Les paragraphes contenant des smileys inline retirent le `lineHeight` fixe pour laisser la ligne grandir autour du placeholder baseline-aligned. Objectif : zéro chevauchement avec les lignes voisines.
- **Build / release** : `app/build.gradle.kts` passe à `versionCode = 66`, `versionName = "0.3.26"`.

### Known issues
- **#175 / #131 — Gate dogfood encore ouvert.** Les specs canoniques documentent encore la stratégie bucket fixe tant que ce rendu adaptatif n'est pas validé en alpha. Si le dogfood confirme le choix, `protocol-hfr.md`, `roadmap.md` et l'ADR de rendu smileys seront actés dans une PR dédiée.
- **Cap relatif sous `fontScale > 1`.** Le cap de largeur relatif est exact au fontScale standard et légèrement permissif avec les grandes tailles de police. À calibrer si le dogfood accessibilité montre un débordement réel.

---

## v65 — `0.3.25` — 2026-05-30

**Statut** : `closed`
**Commit** : tag `app-v65` après merge des PR #215, #216 et #217
**Fichier** : AAB uploadé sur le canal Play closed alpha + tag pour F-Droid

Phase 2 finish — polish lecture topic après retours alpha : baseline smileys, stabilité du scroll deep-link pendant le chargement des images et régression de header après liens profil. Embarque aussi les corrections #206/#214 restées en *Unreleased* depuis v64.

### Added
- **#206 — Highlight du topic fraîchement créé dans la liste (workaround).** La navigation directe vers le sujet créé étant impossible — HFR redirige vers la **liste de la catégorie** sans jamais renvoyer l'id du topic (confirmé live, cf. #214) — l'app **met en évidence le sujet fraîchement créé dans la liste sur laquelle elle atterrit**, par **correspondance exacte du titre** posté (titre trimé, insensible à la casse). Match exact (un `contains` highlighterait à tort un ancien sujet dont le titre est un préfixe) ; seul cas de sur-match résiduel : deux sujets au titre strictement identique seraient mis en évidence ensemble. La mise en évidence reste affichée uniquement sur la page/sous-catégorie d'arrivée ; elle disparaît dès que l'utilisateur change de page ou de sous-catégorie. Ligne accessible (`stateDescription` « Sujet que vous venez de créer ») et texte en `onSecondaryContainer` pour le contraste M3. Plumbing : l'effet `NewTopicCreated` porte désormais le `subject` saisi → propagé jusqu'à `CategoryRoute.highlightTitle` sur le path fallback (toujours le cas pour un create) → descendu jusqu'à la ligne de liste. Surbrillance sobre réutilisant le rôle M3 `secondaryContainer` (même style que le highlight d'un post cible dans `TopicScreen`, aucune couleur en dur). Dégrade proprement : `highlightTitle == null` sur tous les chemins de navigation normaux (forum, deep link, switch de sous-catégorie) → aucun highlight. C'est la version réalisable de #206.

### Fixed
- **#214 — Création de topic : succès ne s'affiche plus en erreur.** Le submit create-topic réussit côté HFR mais l'app affichait « HFR a renvoyé une réponse inattendue » (le topic était pourtant créé → risque de doublons). Cause confirmée par capture live (`write_create_topic_success_response.html`) : HFR renvoie une phrase de succès propre au create — **« Votre message a été posté avec succès ! »** — que `ReplySubmitResponseParser` ne connaissait pas (il ne matchait que reply « réponse postée » et edit « message édité »). Fix : ajout du marker create. Validé contre la vraie fixture.
- **#203 — Smileys inline alignés sur la baseline.** Le rendu Compose aligne désormais les smileys inline sur la baseline du texte, pour se rapprocher du rendu web HFR et limiter les sauts visuels entre texte et smileys.
- **#197 — Re-ancrage du scroll deep-link pendant le chargement des images-blocs.** Quand un lien pointe vers un post précis, `TopicScreen` continue de surveiller la position pendant une fenêtre de décodage initiale afin de compenser les images qui gonflent au-dessus de la cible après le premier scroll. Le watcher reste annulable dès que l'utilisateur scrolle manuellement.
- **Régression #208 — Header de post compact après liens profil.** Le pseudo cliquable n'étire plus le header du post : la zone tappable reste limitée à l'avatar/pseudo et le layout garde une hauteur stable.

### Changed
- **Build debug** : le libellé du lanceur de la variante `debug` (installée côté-à-côté via `applicationIdSuffix=.debug`) devient **« Redface 2 ADB »** (au lieu de « Redface 2 ») pour distinguer l'install dogfood adb. La release garde `@string/app_name`.
- `app/build.gradle.kts` : `versionCode = 65`, `versionName = "0.3.25"`.

### Known issues
- **#206 — « Navigation directe vers le sujet créé » impossible (remplacée par le highlight, cf. *Added*).** La capture live montre qu'après un create réussi, HFR redirige vers la **liste de la catégorie** (`…/liste_sujet-1.htm`), **sans jamais renvoyer l'id du sujet créé** : `newTopicId`/`newNumreponse` sont toujours `null`. La fonctionnalité d'origine de #206 (ouvrir directement le topic) n'est donc pas réalisable. **Solution livrée** (voir *Added* ci-dessus) : l'app met en évidence le sujet fraîchement créé dans la liste par correspondance exacte du titre — le workaround validé « Exact post-création ». La branche `newTopicId != null` (jump direct) reste dans le code mais est morte pour le create ; conservée par sécurité si HFR se mettait un jour à ancrer un segment `sujet_`.
- **#213 — Catégorie sans sous-catégorie (ex. « Intelligence Artificielle », `force_subcat=false`)** : création ET réponse cassées (le formulaire create exige un `<select subcat>` absent ; le bouton Répondre est désactivé faute de `subcat` valide). Fix non livré ici : changement multi-couches (modéliser `force_subcat`, relâcher `canSubmit`/guard/buildBody, distinguer subcat réel 0 vs sentinelle `SUBCAT_UNKNOWN`) + vérification d'un POST 0-sous-cat. Tracé dans #213.

---

## v64 — `0.3.24` — 2026-05-28

**Statut** : `closed`
**Commit** : head de `feature/phase2-finish-create-topic-206` (#206 ; profil #208 déjà mergé via PR #211), dispatch `release.yml` `play_track=alpha`
**Fichier** : AAB uploadé sur le canal Play closed alpha

Phase 2 finish — profil utilisateur (#208) + première tentative #206 de navigation create-topic, invalidée ensuite par la capture live #214 (voir Unreleased). Bump versionCode 63→64.

### Added
- **#206 — Create topic : tentative initiale de navigation directe** : cette build a tenté d'extraire un `topicId` depuis les refresh URLs `sujet_{topicId}_{page}` connues sur reply/quote/edit. Le dogfood suivant a prouvé que le succès create-topic réel est différent (`liste_sujet-1.htm`, aucun topic id) ; cette entrée est conservée comme historique, le correctif livré est documenté en *Unreleased* (#214 + highlight).
- **#208 — Profil utilisateur** : tap sur l'avatar ou le pseudo d'un post ouvre une `ModalBottomSheet` résumé (avatar carré/arrondi, pseudo, localisation, date d'inscription, nombre de posts, bouton « Voir le profil complet »). Naviguer vers la page complète affiche en plus la signature. Le bouton « Derniers messages » est désactivé (marqué « à venir ») faute de route stable.
- **Parser profil** : `ProfileParser` extrait `UserProfile` depuis `/hfr/profil-{userId}.htm` (tolérant aux champs absents).
- **`Post.profileId`** : champ nullable extrait par `TopicPageParser` depuis le lien `<a href="/hfr/profil-{N}.htm">` du toolbar. Persisté en Room (migration v5→v6).
- **`:feature:profile`** : nouveau module Gradle (`ProfileViewModel` AssistedInject, `ProfileScreen`, `ProfilePreviewSheet`).

### Fixed (review Opus 4-flavor sur PR #208)
- **Signature en clair** : `UserProfile.signatureHtml` (HTML brut) devient `UserProfile.signatureText` (texte plat extrait par `Jsoup.text()` côté parser). L'écran ne rend plus les balises `<br>` / `<div>` comme caractères littéraux.
- **A11y bouton retour** : le bouton retour du `TopAppBar` profil garde le glyphe `←` mais porte maintenant `contentDescription = stringResource(R.string.profile_back)` sur l'`IconButton` (audible TalkBack).
- **Sheet vs onglets** : `ProfileSheetRequest` capture l'onglet d'origine ; tap « Voir le profil complet » route la page complète vers le back stack de cet onglet (et revient dessus) au lieu de le pousser sur l'onglet courant.
- **Sheet dismiss animé** : « Voir le profil complet » joue `sheetState.hide()` avant la navigation au lieu de couper la sheet abruptement.
- **Cancellation propagée** : `DefaultProfileRepository` n'utilise plus `runCatching` (avale `CancellationException`) ; try/catch manuel qui rethrow `CancellationException` pour préserver la concurrence structurée.
- **Zone tappable** : dans `TopicScreen`, la zone d'ouverture profil est restreinte à l'avatar et au pseudo (la date n'ouvre plus le profil par erreur).
- **i18n** : strings UI de `:feature:profile` externalisées dans `feature/profile/src/main/res/values/strings.xml` ; `ProfileViewModel` expose `ErrorKind` + `cause` (plus de string `"Erreur inconnue"` côté VM).
- **Retry race** : `ProfileViewModel` cancelle le `loadJob` précédent avant chaque retry pour empêcher les coroutines concurrentes de race sur `_state`.
- **Konsist** : nouveau test qui vérifie qu'aucun fichier de `:feature:topic` n'importe `fr.forumhfr.redface2.feature.profile.*`.

### Changed
- `app/build.gradle.kts` : `versionCode = 64`, `versionName = "0.3.24"`.

---

## v63 — `0.3.23` — 2026-05-28

**Statut** : `closed`
**Commit** : head de `feature/phase2-finish-delflag-99` (PR #99), dispatch `release.yml` `play_track=alpha`
**Fichier** : AAB uploadé sur le canal Play closed alpha

Phase 2 finish — refonte de la page Drapeaux + retrait d'un drapeau (#99). Premier AAB distribué à embarquer aussi le correctif citations connecté de v62 (resté `local`).

### Added
- **Retirer un drapeau (#99, Phase 2 finish)** : **swipe-to-remove** sur chaque ligne de la liste des drapeaux (`SwipeToDismissBox` Material 3, swipe vers la gauche / end-to-start) qui ouvre un **dialog de confirmation Material 3 obligatoire** (titre du topic + type de drapeau) avant tout appel réseau, puis snackbar de succès/échec. Le swipe ne supprime jamais la ligne seul : elle revient en place (`reset()` vers `Settled`, déclenché depuis `onDismiss` pour éviter une race d'annulation de la coroutine) tant que l'utilisateur n'a pas confirmé — la suppression réelle n'a lieu qu'à la confirmation, quand le repo évince l'item du cache. Fond destructif `errorContainer` + libellé « Retirer » (pas de couleur en dur). Suppression unitaire via `GET /user/delflag.php` authentifié (mapping `FlagType`→`owntopic` : CYAN=1, RED=2, FAVORITE=3), classée sur le texte « Drapeau effacé avec succès ». En cas de succès, le drapeau est retiré des caches mémoire et Room et la liste se met à jour immédiatement ; en cas d'échec, aucun cache n'est touché. Pas d'undo optimiste. Geste désactivé pendant l'appel (anti double-tap). Le swipe étant la seule affordance de retrait, une action d'accessibilité (`customActions` « Retirer ») est exposée à TalkBack / switch-access. Suppression en masse hors scope.
- **Onglet « Super » (placeholder)** : 4e onglet sur la page Drapeaux, à droite de Favoris, pour les futurs « super favoris ». Pour l'instant un écran placeholder M3 sobre (« Super favoris — à venir » + explication), sans liste ni appel réseau. Modélisé via un type UI local `FlagTab` (Cyan / Red / Favorite / Super) qui mappe vers `FlagType` pour les 3 onglets réels ; l'enum domaine `FlagType` n'est pas touchée.

### Changed
- **Toggle « cyans lus » intégré à l'onglet Cyan** : le `FilterChip` « Cyans lus » séparé est retiré. Re-cliquer sur l'onglet **Cyan déjà sélectionné** bascule l'affichage des cyans déjà lus (premier clic depuis un autre onglet : sélection simple, sans bascule). Indicateur discret « · +lus » ajouté au libellé de l'onglet Cyan quand les cyans lus sont affichés. Le filtre reste sans effet sur les onglets Lu / Favoris.
- **Onglet « Lus uniquement » renommé « Lu »** sur la page Drapeaux (gain de place sur le tab row).
- **Pull-to-refresh sur la liste des drapeaux** : le bouton « Actualiser » du header est remplacé par un `PullToRefreshBox` Material 3 (swipe vers le bas) autour de la liste, branché sur un état `isRefreshing` exposé par le ViewModel — même pattern que la page Forum. Sans effet sur l'onglet Super (no-op).
- `app/build.gradle.kts` : `versionCode = 63`, `versionName = "0.3.23"`.

---

## v62 — `0.3.22` — 2026-05-27

**Statut** : `local`
**Commit** : `156a858` sur `feature/phase2-finish-ui-polish-198-199-201-202` avant merge PR #207
**Fichier** : à produire via `workflow_dispatch` du job `release.yml` (ou push d'un tag `app-v62`)

Correctif du bug de citations invisibles en mode connecté — la vraie cause, trouvée via la boucle de feedback émulateur.

### Fixed
- Citations (`PostBlock.Quote`) cassées en mode **authentifié** : HFR sert `<table class="oldcitation">` pour un compte connecté utilisant le style de citation classique, vs `<table class="citation">` en anonyme. Le parser ne connaissait que `citation`/`quote` → la citation était avalée et rendue en texte brut côté connecté uniquement (rendu OK en anonyme). `PostContentParser` reconnaît désormais `oldcitation` aux 3 points de classification + le sélecteur d'auteur. Test de régression avec fragment HTML réel capturé en mode connecté. Limitation connue tracée (TODO Phase 2) : le href de citation loggé `forum2.php?...#tM` n'est pas matché par `CITATION_HREF_REGEX`, donc le « aller au message cité » reste inactif en connecté (la citation s'affiche correctement).

### Changed
- `app/build.gradle.kts` : `versionCode = 62`, `versionName = "0.3.22"`.

---

## v61 — `0.3.21` — 2026-05-25

**Statut** : `closed`
**Commit** : `workflow_dispatch` sur `feature/phase2-finish-ui-polish-198-199-201-202` (run #26388655525, success)
**Fichier** : AAB uploadé sur le canal Play closed alpha

Slice maintenance alpha sur la PR #207 — réponse à la régression bordure invisible AMOLED v60 et bug quote stale persisté.

### Added
- Paramètres alpha : carte « Maintenance alpha » avec une action « Vider le cache des topics » (dialogue de confirmation Material 3, feedback inline succès / échec, indicateur de progression M3 pendant le wipe). Wipe les tables Room `posts` + `topic_pages` au sein d'une `@Transaction` ; **ne touche pas** aux drapeaux, à la session HFR, aux préférences proxy ni à la base de données globale (pas de `clearAllTables()`). Escape hatch pour forcer un reparse au prochain affichage quand le `PostContent` AST persisté est devenu obsolète.
- Paramètres alpha : switch « Ignorer le cache topic » dans la carte « Maintenance alpha ». Quand actif, `TopicRepositoryImpl.observeTopicPage` saute la lecture Room et part directement sur le réseau (le résultat est toujours persisté pour rester cohérent avec le parser courant), et `prefetch()` devient no-op. Outil de dogfood alpha uniquement — les drapeaux, l'authentification, le proxy et les préférences non liées sont intacts. Préférence persistée dans DataStore (`ignore_topic_cache`, default `false`).

### Fixed
- Settings : race d'hydratation du toggle « Ignorer le cache topic ». Quand l'utilisateur flippait le switch avant que la coroutine d'init n'ait fini de lire la valeur DataStore initiale, l'hydration tardive écrasait le flip optimiste avec la valeur stale (le toggle pouvait afficher `false` alors que DataStore était à `true`). Guard ajouté : `ignoreTopicCacheTouchedLocally` empêche l'hydratation d'écraser une modification locale, et `onSuccess` ré-affirme `ignoreTopicCache = desired` pour une cohérence finale quel que soit l'interleaving.

### Changed
- `app/build.gradle.kts` : `versionCode = 61`, `versionName = "0.3.21"`.

---

## v60 — `0.3.20` — 2026-05-24

**Statut** : `closed`
**Commit** : workflow_dispatch sur `feature/phase2-finish-ui-polish-198-199-201-202` avant merge PR #207
**Fichier** : artefact CD `dispatch-v60`

Codex rereview corrections appliquées au polish v59 — pas de nouvelle feature, uniquement des fixes ciblés.

### Fixed
- QuoteFrame : la bordure verticale d'accent est désormais dessinée via `Modifier.drawBehind` sur la Column (largeur hard-codée en pixels), au lieu d'un `Box.matchParentSize().width(4.dp)` qui risquait de peindre l'accent sur toute la largeur du card selon l'ordre de résolution des contraintes Compose. Aucune mesure intrinsèque ni enfant match-parent — sans danger pour les quotes contenant `[img]` (SubcomposeLayout).
- A11y avatar : la branche image chargée annonce maintenant « Avatar de <pseudo> » comme la branche placeholder standalone (avant : pseudo brut sans préfixe « Avatar de »). Une seule string localisée `R.string.avatar_content_description` utilisée pour les 2 modes.
- KDoc `BADGE_SIZE` : retiré la mention erronée que `Surface(onClick = ...)` injecte automatiquement le 48dp interactif. C'est `Modifier.minimumInteractiveComponentSize()` appliqué explicitement qui fait le travail.

### Changed
- `app/build.gradle.kts` : `versionCode = 60`, `versionName = "0.3.20"`.

---

## v59 — `0.3.19` — 2026-05-24

**Statut** : `closed`
**Commit** : tag `app-v59` après merge PR #207
**Fichier** : artefact CD `app-v59`

Phase 2 finish UI polish (#198 / #199 / #201 / #202).

### Added
- Menu compte global accessible depuis Drapeaux, Forum, Recherche et Messages : avatar / login-logout / paramètres alpha / diagnostics / signalement / version. Sortie unique de l'onglet `Messages` qui devient un placeholder Phase 3 sobre (#198).
- Avatars des auteurs HFR dans chaque post du topic (carré à coins arrondis, placeholder initiale quand l'URL est nulle / erreur, partagé via `:core:ui/RedfaceUserAvatar`) (#201).

### Changed
- Drapeaux : refresh manuel déplacé dans le header compact (`TextButton` à côté du menu compte) au lieu d'un bouton pleine largeur en fin de liste. Toggle « cyans déjà lus » passé en `FilterChip` Material 3 sous le tab row CYAN (#199).
- Citations : `QuoteBlock` et `CollapsedQuoteBlock` gagnent une bordure verticale d'accent (4dp, `primary`/`tertiary` alterné par profondeur) sur le `surfaceContainerHighest` existant — la régression d'invisibilité AMOLED est résolue, les quotes restent identifiables sur les 3 thèmes (clair/sombre/AMOLED). La règle `MAX_VISIBLE_QUOTE_DEPTH = 3` et le collapse au-delà sont préservés (#202).
- `app/build.gradle.kts` : `versionCode = 59`, `versionName = "0.3.19"`.

### Fixed
- A11y : badge compte expose `Role.Button` + `Modifier.minimumInteractiveComponentSize()` (48dp touch target sur 40dp visuel), `semantics(mergeDescendants=true)` empêche la double annonce TalkBack (review round 2 PR #207).
- A11y : avatar utilisateur announce « Avatar de <pseudo> » dans les deux modes (image chargée et placeholder initiale standalone), au lieu de rester muet.
- QuoteFrame : la bordure verticale d'accent est dessinée directement via `Modifier.drawBehind` (sans mesure intrinsèque ni enfant `matchParentSize`), ce qui évite le crash `IllegalStateException` "Asking for intrinsic measurements of SubcomposeLayout" qui touchait les citations contenant un `[img]` et garantit une bordure 4dp exacte indépendamment de l'ordre de résolution des contraintes Compose.

### Removed
- `MessagesViewModel` + son test (logique compte/logout déplacée dans `AppAccountViewModel` côté `:app`).
- Strings devenues mortes dans `:feature:messages` : 13 strings `messages_section_account`, `messages_auth_loading`, `messages_anonymous_intro`, `messages_login_cta`, `messages_logged_in_as`, `messages_logout_cta`, `messages_section_alpha_tools`, `messages_app_version_footer`, `messages_diagnostics_cta`, `messages_settings_cta`, `messages_report_content_cta`, `messages_report_email_subject`, `messages_report_no_email_client`. Les versions globales équivalentes vivent dans `:core:ui/account_menu_*`.
- String `flags_show_read_participated_toggle` (remplacée par `flags_show_read_participated_chip` pour le FilterChip).

---

## v58 — `0.3.18` — 2026-05-24

**Statut** : `closed`
**Commit** : tag `app-v58` après merge PR #204
**Fichier** : artefact CD `app-v58`

Phase 2 finish — rechargement du topic après publication.

### Fixed
- Reply / quote / edit / edit FP : après une soumission acceptée par HFR, l'écran topic force maintenant le rafraîchissement de la page cible au lieu de réafficher un cache stale.
- Reply simple : retour en bas de la page fraîchement rechargée quand HFR renvoie l'ancre `#bas`.
- Quote / edit / edit FP : extraction de `#t{numreponse}` depuis l'URL de succès HFR pour revenir directement au post créé ou modifié.
- Échec de rafraîchissement post-submit : feedback utilisateur explicite via Toast, avec fallback sur le cache existant plutôt qu'un écran cassé.

### Changed
- `app/build.gradle.kts` : `versionCode = 58`, `versionName = "0.3.18"`.

---

## v57 — `0.3.17` — 2026-05-24

**Statut** : `closed`
**Commit** : à venir (workflow_dispatch sur branche PR #194 avant merge / tag)
**Fichier** : artefact CD `dispatch-v57`

Hardening review PR #194 : proxy HFR-only, `isSaving` non-zombie, dropdown EditFP M3, charset UTF-8 credentials proxy.

### Fixed
- Paramètres proxy : un échec DataStore ne laisse plus le bouton Enregistrer bloqué en chargement.
- Edit FP : le dropdown sous-catégorie utilise le composant Material 3 `ExposedDropdownMenuBox` pour fiabiliser le tap sur champ read-only.
- Proxy : retrait du champ `scheme` non livré pour éviter de promettre un proxy HTTPS natif alors que le MVP supporte le proxy HTTP classique avec `CONNECT`.
- Proxy : le proxy utilisateur est désormais limité aux domaines HFR (`hardware.fr` / `*.hardware.fr`) pour éviter de casser les images externes lorsque le proxy ne route que HFR.
- Proxy : credentials Basic encodées en UTF-8 (plutôt que ISO-8859-1) pour éviter une boucle 407 silencieuse sur mots de passe proxy accentués.

### Docs
- ADR-012 ajoutée pour cadrer le stockage local des credentials proxy.
- Specs architecture réalignées : `:feature:settings` contient maintenant le `SettingsScreen` alpha.

### Changed
- `app/build.gradle.kts` : `versionCode = 57`, `versionName = "0.3.17"`.

---

## v56 — `0.3.16` — 2026-05-23

**Statut** : `closed`
**Commit** : build de test avant merge PR #194
**Fichier** : artefact CD `dispatch-v56`

Phase 2 close-out — réglage proxy alpha, polish recherche / Edit FP et helper image URL éditeur.

### Added
- Paramètres alpha accessibles depuis l’onglet Messages, avec proxy HTTP utilisateur : hôte, port, auth Basic optionnelle, persistance DataStore et application au réseau OkHttp + images Coil après redémarrage.
- Guide utilisateur `docs/guides/proxy.md` pour configurer et dépanner le proxy.
- Dialog d’insertion d’image par URL dans la toolbar BBCode partagée : génère `[img]https://...[/img]` depuis Reply / Quote / Edit / Edit FP / New topic.

### Fixed
- Recherche : les pivots de catégories restent sur une seule ligne horizontale avec ellipsis, évitant les libellés verticaux sur mobile.
- Edit FP : la sous-catégorie est modifiable via le même dropdown que la création de topic.

### Changed
- `app/build.gradle.kts` : `versionCode = 56`, `versionName = "0.3.16"`.

---

## v55 — `0.3.15` — 2026-05-23

**Statut** : `closed`
**Commit** : `8691c69`
**Fichier** : artefact CD `app-v55`

Phase 2G-B — release finale recherche après rebase sur `main`, hotfix release workflow et publication `app-v55`.

### Fixed
- Le changement de mode Titres + messages / Titres / Messages conserve maintenant la catégorie HFR déjà sélectionnée via le pivot au lieu de repartir silencieusement sur toutes les catégories.
- KDoc restante `SearchUiState` alignée sur Phase 2G-A/B.

### Changed
- `app/build.gradle.kts` : `versionCode = 55`, `versionName = "0.3.15"`.
- Release publiée via tag `app-v55` depuis `main`, pour éviter de réutiliser le `versionCode=54` déjà consommé par la build Alpha de test.

---

## v54 — `0.3.14` — 2026-05-23

**Statut** : `closed`
**Commit** : `04d8944` (build de test avant rebase/sync PR #183)
**Fichier** : artefact CD `dispatch-v54`

Phase 2G-B — polish final recherche avant test Alpha.

### Fixed
- Le texte d'accueil de la recherche reflète maintenant le comportement réel : ouverture du message correspondant quand HFR fournit un `numreponse`, sinon ouverture du topic.
- Les libellés Phase 2G-A/B et la roadmap sont réalignés après l'ajout des modes Titres + messages / Titres / Messages.

### Changed
- `app/build.gradle.kts` : `versionCode = 54`, `versionName = "0.3.14"`.
- Notes Play Console conservées sur le périmètre recherche 2G-B.

---

## v53 — `0.3.13` — 2026-05-23

**Statut** : `closed`
**Commit** : `0ae8d75` (build de test avant merge PR #183)
**Fichier** : artefact CD `dispatch-v53`

Phase 2G-B — polish recherche avant nouvelle alpha.

### Added
- Recherche par défaut en mode « Titres + messages » (`titre=3`), avec choix explicite Titres + messages / Titres seuls / Messages seuls.
- Affichage de l'extrait « Dernier message correspondant » quand HFR le fournit pour une recherche dans le contenu.
- Navigation vers le post exact depuis un résultat de recherche contenu quand le lien HFR porte `numreponse`.
- Indication sobre des filtres auteur/date/pagination à venir.

### Fixed
- Le pivot catégories HFR est affiché comme un sélecteur horizontal de périmètre, pas comme une liste de résultats à ouvrir.
- Les cartes de résultats affichent leur catégorie/sous-catégorie pour clarifier le contexte.

### Changed
- `app/build.gradle.kts` : `versionCode = 53`, `versionName = "0.3.13"`.
- Notes Play Console mises à jour pour le track alpha.

---

## v52 — `0.3.12` — 2026-05-22

**Statut** : `closed`
**Commit** : à venir (tag `app-v52` après merge de la PR de release)
**Fichier** : artefact CD `app-v52`

Phase 2G-A — recherche réelle de topics HFR par titre.

### Added
- Onglet Recherche branché sur l'endpoint HFR réel `forum1.php?recherches=1`.
- Recherche par titre en mode toutes catégories, avec pivots de catégories quand HFR renvoie plusieurs familles de résultats.
- Recherche scoped par catégorie depuis les pivots HFR.
- Fixtures réelles et tests parser / repository / ViewModel pour les quatre formes observées : aucun résultat, pivot unique, pivot multiple, catégorie explicite.

### Fixed
- Les résultats d'une recherche en vol ne peuvent plus remplacer l'état après saisie d'une nouvelle query.
- Les lignes de résultats malformées échouent explicitement au parser au lieu d'être silencieusement ignorées.
- La construction de l'URL `searchTopics()` est maintenant couverte par MockWebServer, y compris le mode anonyme.

### Changed
- `app/build.gradle.kts` : `versionCode = 52`, `versionName = "0.3.12"`.
- Notes Play Console mises à jour pour le track alpha.

---

## v51 — `0.3.11` — 2026-05-22

**Statut** : `closed`
**Commit** : à venir (build de test avant merge PR #174)
**Fichier** : artefact CD `app-v51`

Phase 2F-B — premier picker de smileys dans l'éditeur BBCode.

### Added
- Bouton « Smileys » dans l'éditeur Reply / Quote / Edit.
- Bottom sheet Material 3 avec onglet Standard (25 smileys HFR intégrés) et onglet Wiki.
- Recherche live des smileys perso via l'endpoint HFR `message-smi-mp-aj.php`, avec debounce 300 ms et seuil de 3 caractères comme le composer web HFR.
- Insertion du token BBCode brut dans le texte (`:jap:`, `;)`, `[:haha jap]`, variantes `[:name:N]`) en conservant la convention HFR d'espaces autour.

### Fixed
- Les diagnostics du picker ne loggent plus la query complète ni l'identifiant numérique HFR.
- La recherche wiki en vol est annulée quand un smiley est sélectionné ou quand le picker est fermé.

### Changed
- `app/build.gradle.kts` : `versionCode = 51`, `versionName = "0.3.11"`.
- Notes Play Console mises à jour pour le track alpha.

---

## v50 — `0.3.10` — 2026-05-22

**Statut** : `closed`
**Commit** : à venir (tag `app-v50` après merge de la PR de release)
**Fichier** : `redface2-v50-<sha>.aab`

Hotfix alpha — amélioration du remplissage automatique sur l'écran de connexion.

### Fixed
- `LoginScreen` expose les hints Android Autofill corrects : pseudo en `ContentType.Username`, mot de passe en `ContentType.Password`.
- Proton Pass, Bitwarden, Google Password Manager et les autres services Autofill ont maintenant un contrat explicite pour distinguer les deux champs.

### Changed
- `app/build.gradle.kts` : `versionCode = 50`, `versionName = "0.3.10"`.
- Notes Play Console mises à jour pour le track alpha.

---

## v49 — `0.3.9` — 2026-05-21

**Statut** : `closed`
**Commit** : `c79789b`
**Fichier** : artefact CD `app-v49`

Phase 2E — création de topic depuis l'app. Un compte authentifié peut ouvrir le composer depuis une liste de catégorie, saisir un titre + contenu BBCode, choisir la sous-catégorie et poster via `bddpost.php` sans navigateur.

### Added
- FAB « Nouveau topic » dans `ForumCategoryScreen`, visible uniquement quand `AuthState.Authenticated`.
- `TopicFormMode.New` fonctionnel dans `TopicFormScreen` : titre, dropdown sous-catégorie obligatoire, toolbar BBCode, preview locale et options HFR.
- `NewTopicContext` / `NewTopicSubmitResult`, `TopicFormParser.parseNewTopic`, `HfrClient.getNewTopicForm()` / `submitNewTopic()`, et `TopicFormRepository.fetchNewTopicForm()` / `submitNewTopic()`.
- Fallback honnête après succès : navigation directe si un futur parser extrait `newTopicId`; sinon retour sur la sous-catégorie cible avec Toast.

### Changed
- `app/build.gradle.kts` : `versionCode = 49`, `versionName = "0.3.9"`.
- Notes Play Console mises à jour pour le track alpha.

### Fixed
- Documentation/KDoc nettoyées : `TopicFormMode.New` n'est plus décrit comme placeholder ou futur.
- `protocol-hfr.md` aligne la limite restante : le POST création est livré, seule la fixture de réponse succès dédiée manque encore pour extraire les ids du nouveau topic.

---

## v48 — `0.3.8` — 2026-05-21

**Statut** : `closed`
**Commit** : `265877c`
**Fichier** : artefact CD `app-v48`

Stabilisation post-review de l'édition du premier post avant d'attaquer la création de topic.

### Changed
- Hydratation `subject` et `draft` indépendante dans `TopicFormViewModel`.
- Parser FP durci : aucun fallback silencieux quand le `<select name=subcat>` n'a pas de sélection valide.
- Champs sondage sortis de `hiddenFields`; `TopicPollForm.fields` devient la source unique de passthrough.

---

## v47 — `0.3.7` — 2026-05-21

**Statut** : `closed`
**Commit** : `9256298`
**Fichier** : artefact CD `app-v47`

Phase 2D-B — édition du premier post d'un topic owned.

### Added
- `TopicFormScreen` réel pour `TopicFormMode.EditFirstPost` : sujet, contenu BBCode, options HFR et sous-catégorie.
- Parser topic-level `TopicFormParser` avec préservation des champs sondage et filtrage `password` / `delete`.
- Bouton « Modifier le premier message » quand HFR expose l'action sur le premier post.

---

## v46 — `0.3.6` — 2026-05-20

**Statut** : `closed`
**Commit** : `11ae858`
**Fichier** : artefact CD `app-v46`

Phase 2D-A — édition d'un post existant appartenant au compte authentifié.

### Added
- `PostEditorMode.Edit` fonctionnel via `EditPostRepository`.
- Détection `Post.isEditable` / `Post.isOwnPost` depuis la toolbar HFR.
- Submit edit via `bdd.php`, avec refresh topic + scroll vers le post édité.

---

## v45 — `0.3.5` — 2026-05-19

**Statut** : `closed`
**Commit** : `3e2a350`
**Fichier** : artefact CD `app-v45`

Correctif options HFR et radios/checkboxes du formulaire d'écriture.

### Fixed
- `ReplyFormParser` respecte la sémantique browser : radio/checkbox non cochée absente du POST.
- `MsgIcon` ne dérive plus vers la dernière radio du formulaire.

### Added
- Toggles signature, smilies et notification email dans `PostEditorScreen`.

---

## v44 — `0.3.4` — 2026-05-18

**Statut** : `closed`
**Commit** : `577c6b6`
**Fichier** : artefact CD `app-v44`

Phase 2C complète — reply + quote MVP.

### Added
- Bouton « Citer » par post quand HFR expose `numrep` + `ref`.
- Hydratation du draft avec le `[quotemsg=…]` prérempli par HFR.
- POST quote via le même `ReplyRepository` que la réponse simple.

---

## v43 — `0.3.3` — 2026-05-18

**Statut** : `closed`
**Commit** : `59667a3`
**Fichier** : artefact CD `app-v43`

Hotfix `NetworkOnMainThreadException` sur le flow reply.

### Fixed
- `DefaultReplyRepository.fetchReplyForm()` et `submitReply()` passent par le dispatcher IO injecté avant les appels OkHttp bloquants.

---

## v42 — `0.3.2` — 2026-05-18

**Statut** : `closed`
**Commit** : `7929ff8`
**Fichier** : artefact CD `app-v42`

Instrumentation alpha du flow reply.

### Added
- Diagnostics transport et mapping ViewModel autour du GET/POST reply.
- Logs sans `hash_check`, utiles pour qualifier les échecs alpha sans `adb`.

---

## v41 — `0.3.1` — 2026-05-18

**Statut** : `closed`
**Commit** : `9edfc21`
**Fichier** : artefact CD `app-v41`

Première instrumentation diagnostics du flow reply.

### Added
- `DefaultReplyRepository` écrit dans `DiagnosticsLog` sur GET, parse, POST et erreurs classifiées.
- Extraits HTML redacted sur échec parser.

---

## v40 — `0.3.0` — 2026-05-18

**Statut** : `closed`
**Commit** : `9679a51`
**Fichier** : artefact CD `app-v40`

Premier flux de mutation HFR réelle : réponse à un topic depuis l'app.

### Added
- `PostEditorMode.Reply` branché sur HFR : GET `message.php`, POST `bddpost.php`.
- `ReplyRepository`, `ReplyFormParser`, `ReplySubmitResponseParser` et erreurs HFR typées.
- Anti-double-submit et refresh de la page topic après succès.

### Changed
- `versionName` passe à `0.3.0` pour marquer la première mutation réelle.

---

## v39 — `0.2.0` — 2026-05-18

**Statut** : `closed`
**Commit** : `2ffdc39`
**Fichier** : artefact CD `app-v39`

Passage Phase 2 : protocole d'écriture HFR cartographié et socle éditeur local livré.

### Added
- Fixtures Phase 2A pour reply, quote, edit, création topic, anonyme, topic fermé, succès et erreurs HFR.
- `PostEditorScreen` / `PostEditorViewModel` local-only avec toolbar BBCode, preview locale et sélection préservée.
- `BbcodeContentParser` + `BbcodePreviewParser` pour la preview BBCode locale.

### Changed
- Convention app : `versionName` passe au semver pur (`0.2.0`), distinct de la version des specs/site.

---

## v38 — `0.1.0-phase1.7` — 2026-05-11

**Statut** : `closed`
**Commit** : `b5ef0b8`
**Fichier** : `redface2-v38-b5ef0b8.aab`

Build de polish pré-Phase 2 pour le track alpha Play. L'objectif est de présenter une app de lecture cohérente pendant la revue manuelle Play, sans faux boutons laissant croire que Recherche ou Messages sont déjà livrés.

### Changed
- Écran Drapeaux recentré sur la lecture : footer alpha retiré, liste + refresh + login/reconnect gardés.
- Les sujets CYAN déjà lus (`hasUnread = false`) sont masqués par défaut, avec un toggle « Afficher les sujets participés déjà lus ».
- Écran Messages transformé en surface temporaire « Compte + Outils alpha » : login/logout, version, diagnostics et signalement.
- Écran Recherche remplacé par une annonce sobre de la future recherche HFR Phase 2, sans bouton de topic démo.

### Docs
- Specs `architecture.md`, `mvi.md`, `navigation.md` et `roadmap.md` alignées avec le polish #154.

---

## v37 — `0.1.0-phase1.6` — 2026-05-10

**Statut** : `closed`
**Commit** : `1832ed1`
**Fichier** : `redface2-v37-1832ed1.aab`

Build de finalisation Phase 1. Pas de changement fonctionnel visible utilisateur — uniquement de l'instrumentation perf et des tests qui figent les invariants du `PostRenderer` pour Phase 2.

### Added
- `androidx.tracing` 1.3.0 (#143, closes #117) : 7 sections `rf2.topic.*` couvrent le parcours « ouvrir un topic et commencer à lire ». 4 sections sync (`network`, `body_read`, `parse_html`, `map_domain`) + 3 async (`room_read`, `room_write`, `first_content`). Catalogue stable dans [`docs/guides/profiling.md`](https://github.com/ForumHFR/redface2/blob/main/docs/guides/profiling.md), prêt à être consommé par un `TraceSectionMetric` macrobenchmark futur (#142).
- Test `core/ui` qui fige le contrat de profondeur de quote ≥ 3 collapsable (#138, closes #83).
- Test `core/ui` qui fige la symétrie d'ensemble du `MediaCounter` sur un AST non-trivial (#140, closes #139).

### Closed-out
- Phase 1 marquée ✅ livrée dans [`docs/specs/roadmap.md`](https://github.com/ForumHFR/redface2/blob/main/docs/specs/roadmap.md).
- Issues finalisation Phase 1 fermées : #28 (référence behaviors HFR — repris dans #81), #51 (primitives UI — `FlagItem` livré, `TopicRow`/`PostCard` reportés au 2e usage réel), #117 (tracing).
- Follow-ups Phase 2 ouverts : #141 (microbench parser), #142 (macrobench parcours topic), #131 (validation visuelle smileys dogfood), #130 (test Robolectric `fillMaxSize`).

---

## v36 — `0.1.0-phase1.5` — 2026-05-10

**Statut** : `closed`
**Commit** : `100038d`
**Fichier** : `redface2-v36-<date>-<sha>.aab`

Premier build CD avec auto-publish sur le track alpha. Pas de changement fonctionnel de l'app — c'est l'AAB qui valide bout-en-bout le nouveau pipeline avec `status: completed` (par défaut sur les tracks de test), pour ne plus avoir à activer le draft manuellement dans la Play Console après chaque upload.

### Changed
- `.github/workflows/release.yml` : ajout d'un input `play_release_status` au `workflow_dispatch` et d'un défaut intelligent (`completed` pour testing tracks, `draft` pour production).
- `app/build.gradle.kts` bump `versionCode = 36`, `versionName = "0.1.0-phase1.5"`. Le slot `v35` est marqué `closed` (uploadé manuellement sur le track alpha avant la mise en place du push API).

---

## v35 — `0.1.0-phase1.4` — 2026-05-08

**Statut** : `closed`
**Commit** : `4bc6210`
**Fichier** : `redface2-v35-4bc6210.aab`

Patch dogfood après extraction exhaustive du wikismilies HFR : le bucket carré `56sp × 56sp` de v34 rendait les petits smileys lisibles, mais ne respectait pas la forme dominante réelle du corpus. Sur 34 139 smileys perso, la première taille est `70×50` (8047 occurrences), suivie de `50×50` (2811), `67×50` (1142), puis de nombreuses variantes `W×50`.

### Changed
- `PostMediaDisplayPolicy.persoSmiley` : `56sp × 56sp` → `70sp × 50sp`.
- `ContentScale.Fit` reste la règle des smileys, mais le bucket cible devient corpus-first :
  - `15×15` devient `50×50`, lisible sans réserver une ligne carrée de 56sp.
  - `39×15` devient `70×27`, ratio préservé.
  - `50×50` reste `50×50`, taille native dominante.
  - `70×50` reste `70×50`, taille la plus fréquente du wikismilies.
  - `200×150` devient `67×50`, borne haute conservée.
- Les images inline `[img]` restent en `ContentScale.Inside` dans le bucket `240×180`.
- Invariant typographique resserré : `persoSmiley.placeholderHeight ≤ 2.5 × bodyMedium.lineHeight`.

### Tests
- `PostMediaDisplayPolicyTest` : dimensions 70×50sp, corpus `Fit` aligné sur wikismilies, séparation `smileyContentScale` / `inlineImageContentScale`, ratios extrêmes `1×100` / `100×1`, invariant `2.5×`.
- `PostRendererInlineTest` : bucket perso 70×50sp explicitement distinct du builtin 18sp.

---

## v34 — `0.1.0-phase1.3` — 2026-05-05

**Statut** : `burnt`
**Commit** : `21e04d6`
**Fichier** : `redface2-v34-20260505-21e04d6.aab`

Patch dogfood après retour visuel sur v32/v33 : les smileys perso en bucket `40sp` corrigent le chevauchement, mais sont trop petits sur smartphone. v34 garde le correctif clé de #129 (`fillMaxSize()` dans le placeholder `sp`), remonte le bucket perso à `56sp`, et repasse les smileys en `ContentScale.Fit` pour restaurer leur lisibilité.

Slot remplacé par v35 après analyse du crawl exhaustif wikismilies : `56×56` est lisible, mais la distribution réelle justifie un bucket `70×50`.

### Changed
- `PostMediaDisplayPolicy.persoSmiley` : `40sp × 40sp` → `56sp × 56sp`.
- Corpus attendu à density 1 avec `ContentScale.Fit` côté smileys :
  - `15×15` devient `56×56`, lisible sur smartphone.
  - `39×15` devient `56×22`, ratio préservé.
  - `50×50` devient `56×56`, léger upscale assumé.
  - `70×50` devient `56×40`, ratio préservé.
  - `200×150` devient `56×42`, borne haute conservée.
- Les images inline `[img]` restent en `ContentScale.Inside` pour ne pas agrandir une petite image arbitraire dans le bucket `240×180`.
- Invariant typographique assoupli de `2.5×` à `2.8× bodyMedium.lineHeight` : on privilégie la lisibilité des perso HFR sans revenir au bucket cassé `64sp`.

### Tests
- `PostMediaDisplayPolicyTest` : dimensions 56sp, corpus `Fit`, séparation `smileyContentScale` / `inlineImageContentScale`, ratios extrêmes `1×100` / `100×1`, invariant `2.8×`.
- `PostRendererInlineTest` : bucket perso 56sp explicitement distinct du builtin 18sp.

---

## v33 — `0.1.0-phase1.2` — 2026-05-05

**Statut** : `burnt`
**Commit** : `a55453a` puis `535b839`
**Fichier** : `redface2-v33-20260505-a55453a.aab`, `redface2-v33-20260505-535b839.aab`

Slot brûlé pendant le dogfood du correctif smileys perso. La trajectoire finale passe par v35 avec un nouveau `versionCode` pour éviter tout conflit Play Console / distribution interne.

---

## v32 — `0.1.0-phase1.1` — 2026-05-05

**Statut** : `local`
**Commit** : à venir
**Fichier** : `redface2-v32-<date>-<sha>.aab`

Release Phase 1 close-out après merge de [#126](https://github.com/ForumHFR/redface2/pull/126) (rendu Compose des images et smileys HFR avec Coil 3) **et** [#129](https://github.com/ForumHFR/redface2/pull/129) (correctif visuel sur les perso smileys inline). Ferme [#109](https://github.com/ForumHFR/redface2/issues/109) et donc l'umbrella Phase 1 [#87](https://github.com/ForumHFR/redface2/issues/87).

Le `versionName` perd le suffixe `-phase1d` parce que toutes les sous-phases 1A → 1D sont désormais sur `main` ; on entre dans la stabilisation Phase 1 avant ouverture du canal Play Console internal testing ([#72](https://github.com/ForumHFR/redface2/issues/72)). Note sur la trajectoire : `versionCode 31` (`0.1.0-phase1.0`) a été buildé localement avec le bucket perso 64×64 + `ContentScale.Fit` issu de #126 ; un bug visuel a été reproduit en dogfood sur le post HFR #74625731 (perso smileys oversize, lignes de texte intrudées). Pas de v31 distribuée — on saute directement à v32 avec le fix.

### Added
- **`PostMediaDisplayPolicy`** (`:core:ui`) : politique de buckets pure JVM-testable pour les médias inline. Builtin smiley `18×18`, perso smiley `40×40`, inline image `240×180`, block image `min 160dp / max 480dp`. `ContentScale.Inside` (downscale only, **jamais d'upscale**) pour les médias inline — un perso 70×50 est ramené à un ratio préservé (≈ 40×29 à density 1), un perso 15×15 reste à 15×15 centré avec padding visible (pas de pixelisation par 4× upscale).
- **`SingletonImageLoader.Factory`** sur `RedfaceApplication` avec `AnimatedImageDecoder.Factory()` (`coil-gif`) : autoplay GIFs builtin (`:bounce:`, `:pt1cable:`) ET perso sans configuration par-call-site. minSdk 29 → pas de fallback `GifDecoder` legacy.
- **`SubcomposeAsyncImage`** sur `PostRenderer.ImageBlock` : slots loading / error visibles pendant le fetch ou si l'host (rehost.diberie.com, super-h.fr…) est offline. `defaultMinSize(160dp)` réserve une hauteur de placeholder pour éviter un layout jump quand la bitmap résout (cf. review Codex sur PR #126).
- **3 strings FR** pour les états image : `post_image_loading`, `post_image_error`, `post_image_error_with_alt`.
- **Aliases libs** `coil-core`, `coil-gif`, `coil-network-okhttp` exposés au module `:app` pour mettre le décodeur GIF + le fetcher OkHttp sur le classpath du `SingletonImageLoader`.
- **Fonction pure `insideScaledMediaSize(source, bucket)`** miroir de `ContentScale.Inside`, exposée pour tester le corpus HFR réel sans Compose runtime. `coerceAtLeast(1)` sur les sorties pour éviter qu'un ratio extrême (1×100) ne collapse une dimension à 0.

### Fixed
- **Smileys perso inline oversize** ([#129](https://github.com/ForumHFR/redface2/pull/129)) : trois facteurs cumulés diagnostiqués via arbitrage Codex et corrigés ensemble.
  1. Bucket perso `64sp × 64sp` dans un paragraphe `bodyMedium` avec `lineHeight = 20.sp` explicite : le placeholder faisait 3.2× la hauteur de ligne, le `LineHeightStyleSpan` figé contraignait l'expansion automatique du `PlaceholderSpan` → débordement vertical sur les lignes adjacentes. Bucket réduit à `40sp × 40sp` (`≤ 2.5 × bodyMedium.lineHeight`, invariant pinned dans les tests).
  2. `ContentScale.Fit` upscalait les petits sprites (`tinostar` 15×15 → 64×64 = 4× upscale pixelisé). Remplacé par `ContentScale.Inside` (downscale only) pour les trois call-sites inline.
  3. `Modifier.size(64.dp)` côté `AsyncImage` figé en `dp` pendant que le placeholder est en `sp` → divergence sous `fontScale ≠ 1`. Remplacé par `Modifier.fillMaxSize()` : l'image suit le placeholder en `sp`, robuste sous `fontScale ≠ 1` (accessibility).

### Tests
- `PostMediaDisplayPolicyTest` (pure JVM) : pin les dimensions des 4 buckets, invariant typographique `persoSmiley.placeholderHeight ≤ 2.5 × bodyMedium.lineHeight` (lecture dynamique via `RedfaceTypography`), invariant `inlineMediaContentScale === ContentScale.Inside`. Test corpus HFR réel `[(15,15), (39,15), (40,40), (50,50), (70,50), (200,150)]` via `insideScaledMediaSize`. Test ratios extrêmes `1×100` / `100×1` (garde anti-collapse via `coerceAtLeast(1)`).
- `PostRendererInlineTest` (pure JVM) : assert `PlaceholderVerticalAlign.Center` sur les trois chemins (builtin, perso, inline image). Vérifie que le bucket perso est bien `40sp` et **pas** le builtin (garde anti-collapse).

---

## v30 — `0.1.0-phase1d.2` — 2026-05-04

**Statut** : `local`
**Commit** : à venir
**Fichier** : `redface2-v30-<date>-<sha>.aab`

Release Phase 1D après merge de [#123](https://github.com/ForumHFR/redface2/pull/123) : support natif des blocs monospace HFR `[fixed]` / `[code]`.

### Added
- **Parser PostContent** : `PostBlock.Fixed(text)` et `PostBlock.CodeBlock(text, language?)` sont produits depuis `<table class="fixed">` / `<table class="code">`, y compris quand les blocs sont imbriqués dans une citation.
- **Hints langue `[code lang]`** : la classe `<pre class="<lang>">` est exposée via `CodeBlock.language` (`cpp`, `java`, etc.). La coloration syntaxique HFR est volontairement aplatie en texte brut en Phase 1.
- **PostRenderer** : rendu Compose natif en `Card` monospace avec scroll horizontal et `softWrap = false`.

### Fixed
- **Indentation monospace** : le parser ne fait plus de `trim()` global sur les blocs `[fixed]` / `[code]`; seules les lignes vides structurelles en bordure sont retirées.
- **Scroll horizontal** : le conteneur monospace ne clamp plus sa largeur interne avant `horizontalScroll`.

### Tests
- Tests parser sur les fixtures réelles `topic_page_multipage.html` et `topic_redface2_p16.html`.
- Test de sérialisation JSON pour les nouveaux variants `Fixed` / `CodeBlock`.

---

## v24 — `0.1.0-phase1b.10` — 2026-05-01

**Statut** : `local`
**Commit** : à venir
**Fichier** : `redface2-v24-<date>-<sha>.aab`

Durcissement final Phase 1B avant 1C : login failure, cookies, session expirée et spec HFR.

### Changed
- **Login HFR** : le POST `login_validation.php` utilise maintenant un cookie jar de staging avec redirects désactivés. Les `Set-Cookie` reçus sur une réponse 200 ou une redirection 302 ne sont commités dans le `PersistentCookieJar` qu'après classification `Authenticated`, donc `InvalidCredentials`, `RateLimited` ou `Unknown` ne peuvent plus installer une session par effet de bord.
- **Cookies persistants** : `PersistentCookieJar` sérialise les écritures avec une version de mutation ; un `clear()` plus récent gagne contre un `saveFromResponse()` plus ancien qui n'aurait pas encore atteint le store. `DataStoreCookieStore.observe()` fail-close sur payload corrompu sans terminer le flow, afin qu'une future écriture valide soit observée.
- **Session expirée** : `HfrClient.getFlagsPage()`, `getPrivateMessageListPage()` et `getTopicPage(useAuth = true)` lèvent maintenant `SessionExpiredException` si HFR redirige vers `/login.php` ou renvoie un formulaire login en HTTP 200. `getTopicPage(useAuth = false)` garde le passthrough anonyme pour le prefetch. L'écran Drapeaux affiche un message dédié avec action de reconnexion au lieu d'une liste vide trompeuse.
- **`protocol-hfr.md`** : documente le cookie `md_user` form-url-encoded (`Colonel MythO` -> `Colonel+MythO`), distingue absence de cookie et mismatch après décodage, et acte le staging cookie du login.

### Tests
- Tests MockWebServer sur login failure + `Set-Cookie` non persisté, login success + commit explicite, session expirée flags/MP/topic authentifié, passthrough topic anonyme, vraie page vide non confondue avec login.
- Tests cookie store sur `clear()` vs save stale et recovery après payload DataStore corrompu.

---

## v23 — `0.1.0-phase1b.9` — 2026-04-29

**Statut** : `local`
**Commit** : à venir
**Fichier** : `redface2-v23-<date>-<sha>.aab`

Hotfix login pour les pseudos avec espace ou caractères spéciaux.

### Fixed
- **`AuthRemoteDataSource.classify`** décode maintenant la valeur du cookie `md_user` via `URLDecoder` avant comparaison avec le pseudo soumis. HFR pose le pseudo URL-form-encodé dans le cookie (espace → `+`, accents → `%XX`), donc un pseudo comme `Colonel MythO` matchait `Colonel+MythO` octet-à-octet → `LoginError.Unknown` alors que la session était en réalité valide. Confirmé sur l'alpha grâce au trail diagnostics. URLDecoder est wrappé dans `runCatching` pour fall-back sur la valeur brute si l'encodage est malformé. Test ajouté : `pseudo with space matches md_user cookie URL-form-encoded`.

### Notes
- v22 est restée locale (jamais distribuée) — bumpée à v23 directement pour livrer ce hotfix avec les diagnostics login + bouton « Copier ».

---

## v22 — `0.1.0-phase1b.8` — 2026-04-29

**Statut** : `local`
**Commit** : à venir
**Fichier** : `redface2-v22-<date>-<sha>.aab`

Diagnostics login plus utiles : trace de la requête HTTP envoyée + bouton « Copier ».

### Added
- **`AuthRemoteDataSource`** logue maintenant le wire-form body envoyé à HFR (`Log.d login request: POST <url> body=pseudo=...&password=<redacted>`). Permet au testeur alpha de voir comment son pseudo est URL-encodé (espace → `+`, `@` → `%40`, accents → `%XX%XX`) avant qu'il n'arrive au PHP HFR — utile quand un pseudo « spécial » est rejeté et qu'on suspecte un désaccord d'encoding entre `FormBody` et le décodeur côté serveur. Le password est masqué via regex sur le buffer dumpé avant tout `Log.d` ou `diagnostics.record`.
- **Bouton « Copier »** dans `DiagnosticsScreen` : copie tout le ring buffer dans le presse-papiers en plain text (`HH:mm:ss.SSS  L  TAG  message` par ligne). Désactivé buffer vide. Toast de confirmation sur Android < 13 (Android 13+ affiche déjà l'overlay système « copié dans le presse-papiers »).

### Notes
- v21 buildée localement mais non distribuée — bumpée à v22 directement.

---

## v21 — `0.1.0-phase1b.7` — 2026-04-29

**Statut** : `local`
**Commit** : à venir
**Fichier** : `redface2-v21-<date>-<sha>.aab`

Diagnostics in-app + corrections post-review round 2.

### Added
- **`DiagnosticsLog`** dans `:core:domain` — ring buffer 200 entrées en mémoire, exposé via `StateFlow<List<Entry>>`. In-memory only par design, pas de persistance disque.
- **`DiagnosticsScreen`** dans `:feature:flags` — viewer in-app accessible via le bouton « Diagnostics (alpha) » dans le footer. Auto-scroll vers la dernière entrée, code couleur par niveau (I vert, D bleu, W orange), boutons « Vider » / « Fermer ».
- **`DiagnosticsRoute`** dans la navigation `:app`.
- **Trail logcat + in-app** sur `AuthRemoteDataSource` : `Log.i` à chaque tentative (pseudo + length + codepoints, jamais le password), `Log.d` après réponse (HTTP code, body length, cookie names, présence de md_user en length seulement), `Log.w` sur chaque échec classifié.

### Changed
- **`LoginError.Unknown` mismatch cookie/pseudo** : embed maintenant un diagnostic factuel (`submitted len=X vs cookie len=Y, sameLength=true/false, caseInsensitiveMatch=true/false`) sans jamais embed la valeur du cookie.
- **`LoginUiState.Mode.Error`** gagne un champ `detail: String?` propagé depuis `LoginError.Unknown.detail` et `LoginError.Network.cause`.
- **`LoginScreen.ErrorBanner`** rend le détail en monospace sous le message localisé — un testeur diagnostique sans `adb logcat`.
- **`FlagsListParser`** : `replyCount` et `views` strippent maintenant tout char non-numérique via `digitsOnly()` au lieu de juste l'espace ASCII (robust contre NBSP `U+00A0` que HFR utilise pour grouper les milliers).
- **`FlagsListParser.totalPages`** : `coerceAtLeast(1)` au niveau parser, élimine "p.X/0" sur topic neuf.
- **`FlagsListParser.lastReadPage`** : fallback `totalPages` quand le row est lu et n'a pas d'anchor (drapeau lu sur favorisn).
- **`FlagRepository` cache mémoire** : le cache par onglet est maintenant explicitement borné à la session HFR courante (`clearSessionCache()` au logout / retour anonyme). Un nouvel accès avec un autre compte ne peut plus réémettre les drapeaux du compte précédent.
- **`FlagRepository.refresh()`** : émet `Loading` puis le résultat réseau frais, met à jour le cache session, et alimente le bouton « Actualiser » affiché sur les listes en succès.
- **`FlagItem`** dans `:core:ui` reçoit maintenant `metadata: String` pré-formaté par le caller — i18n boundary clean (plus de littéral français hardcodé dans le module partagé).
- **`FlagsRoute` `LazyColumn`** ajoute `Modifier.weight(1f)` pour que `FooterSlot` reste visible même avec 127 drapeaux (cyan tab) — `AuthenticatedBody` devient extension `ColumnScope`.
- **`FlagsRoute` `LazyColumn` `key`** passe de `flag.topicId` à `"${cat}-${topicId}"` — élimine le crash latent `IllegalArgumentException` si HFR retourne le même topicId dans deux cats.
- **Onglets HFR mapping** corrigé via fixtures réelles : `FlagType.CYAN` = `owntopic=1` = sujets participés (« Mes sujets »), `FlagType.RED` = `owntopic=2` = lus uniquement, `FlagType.FAVORITE` = `owntopic=3`.
- **`DefaultFlagRepository`** : cache mémoire par onglet après le premier succès — changer d'onglet puis revenir ne refetch pas et ne fait pas bouger l'état lu/non-lu.

### Fixed
- Tests `:core:network` activent `testOptions.unitTests.isReturnDefaultValues = true` pour mocker `android.util.Log` en JVM unit tests.
- **`DiagnosticsScreen`** : clés `LazyColumn` basées sur un `Entry.id` monotone au lieu de `timestampMillis + hash(message)`, supprimant le crash théorique sur deux logs identiques dans la même milliseconde.

### Notes
- v20 a été uploadée Play Console — versionCode 21 obligatoire pour cette release. CHANGELOG v20 existant conservé pour historique.

---

## v20 — `0.1.0-phase1b.6` — 2026-04-28

**Statut** : `internal`
**Commit** : à venir
**Fichier** : `redface2-v20-<date>-<sha>.aab`

Phase 1B.2-1B.5 livrée d'un trait : liste réelle des drapeaux HFR (parser + repository + UI + module feature).

### Added
- **`FlagsListParser`** dans `:core:parser` — parse `forum1f.php?owntopic={1,2,3}` (mes sujets cyan / lus uniquement rouges / favoris). Détection unread canonique sur `td.sujetCase1` (`closedb*` vs `closed`), classification via icône `td.sujetCase5` (`flag1` → cyan, `flag0` → rouge, `favoris` → favori) avec fallback sur le `defaultType` du listing. 6 tests, 3 fixtures HTML capturées sur HFR réel avec données sensibles nettoyées.
- **`Flag` data class** dans `:core:model` (remplace l'ancien placeholder `FlaggedTopic`) + `FlagType { CYAN, RED, FAVORITE }`. Champs `totalPages` (`td.sujetCase4`), `replyCount` (`td.sujetCase7`), `views` (`td.sujetCase8`) — colonnes alignées sur les headers HFR « Dern. page » / « Rép. » / « Lues ».
- **`FlagRepository`** dans `:core:domain` (`observe(type)` / `refresh(type)`) + `DefaultFlagRepository` dans `:core:data` (network-only, broadcast refresh via `MutableSharedFlow` par `FlagType`). 4 tests Robolectric+MockK.
- `DefaultFlagRepository` garde un cache mémoire par onglet après le premier succès : changer d'onglet puis revenir sur Favoris ne refetch pas implicitement et ne fait pas bouger l'état lu/non-lu sans action utilisateur.
- **`HfrClient.getFlagsPage(owntopic: Int)`** sur `@AuthenticatedClient` (les drapeaux sont une vue par utilisateur, owntopic ∈ 1..3 enforced par `require`).
- **`FlagItem` composable** dans `:core:ui` — pastille couleur (cyan/rouge/jaune, dimmed à 35% si lu), titre semi-bold si unread, footer `metadata: String` reçu pré-formaté par le caller (i18n boundary clean : `:core:ui` n'a pas de `strings.xml`).
- **Module `:feature:flags`** avec `FlagsRoute` + `FlagsViewModel` :
  - `flatMapLatest(authState)` pour ne montrer la liste que quand authentifié, retour anti-flicker en attendant `authState ≠ null`.
  - 3 onglets `PrimaryTabRow` (« Mes sujets » = `owntopic=1` cyan / « Lus uniquement » = `owntopic=2` rouge / « Favoris » = `owntopic=3`), source flow change avec `selectTab`.
  - Footer auth (pseudo, MP unread, version, bouton CSAE, bouton logout).
  - Bouton « Réessayer » sur état d'erreur (pas de `PullToRefreshBox` en 1B — viendra en 1D quand un cas d'usage le justifie).
  - Footer `FlagItem` formaté côté `:feature:flags` via `stringResource` (`flags_item_metadata_with_author` / `_no_author`).
  - 5 tests Turbine couvrant `flatMapLatest` + `selectTab` + `refresh` + `logout`.
- Navigation `:app` migre `entry<FlagsListRoute>` du placeholder `FlagsScreen` (supprimé) vers `FlagsRoute`. Lambda `onOpenFlag` pousse la vraie `TopicRoute(flag.cat, flag.topicId, flag.lastReadPage, scrollTo = flag.firstUnreadPostId.takeIf { it in 1L..Int.MAX_VALUE.toLong() }?.toInt())` au lieu du `DEMO_TOPIC` hardcodé.

### Changed
- `docs/specs/architecture.md` documente `:feature:flags` (mermaid + tableau des modules).
- `docs/specs/models.md` remplace le placeholder `FlaggedTopic` par le vrai `Flag` + drift `lastReplyAt: String` justifiée (HFR renvoie une chaîne FR pré-formatée).
- `docs/specs/navigation.md` réécrit le snippet `entry<FlagsListRoute>` autour de `FlagsRoute(...)`.
- `docs/specs/roadmap.md` coche l'item « Écran Drapeaux ».

### Removed
- `app/src/main/kotlin/.../FlagsScreen.kt` (placeholder Phase 0).
- `app/src/main/kotlin/.../FlagsHomeViewModel.kt` (placeholder ViewModel à 1 string).
- Strings du placeholder dans `app/src/main/res/values/strings.xml` (déplacées dans `:feature:flags`).

### Notes
- L'API HFR `forum1f.php?owntopic=N` est **par utilisateur** : chaque rafraîchissement marque les topics vus côté HFR. Pas d'`@AnonymousClient` ici, c'est intentionnel — le prefetch non-authentifié est réservé à la pagination des topics.
- `Flag.firstUnreadPostId` est un `Long` côté domain mais `TopicRoute.scrollTo` un `Int` (limite Compose Navigation 3) ; le narrowing `takeIf { it in 1L..Int.MAX_VALUE.toLong() }?.toInt()` est sûr en pratique (HFR `numreponse` plafonne ~10M).
- Konsist : architecture rules toujours vertes après ajout de `:feature:flags`.

---

## v19 — `0.1.0-phase1b.5` — 2026-04-28

**Statut** : `local`
**Commit** : à venir
**Fichier** : `redface2-v19-<date>-<sha>.aab`

In-app reporting channel pour la conformité Google Play CSAE.

### Added
- **Bouton "Signaler un contenu"** sur `FlagsScreen` — `Intent.ACTION_SENDTO` avec `mailto:xat@azora.fr` + sujet pré-rempli `Redface 2 — Signalement`. Catch `ActivityNotFoundException` → Toast français quand aucun client mail n'est dispo.
- 3 strings : `report_content_cta`, `report_email_subject`, `report_no_email_client`.

### Notes
- La page CSAE (`docs/legal/csae/index.html`, déployée Phase 1B.1 sur GitHub Pages) **claim** explicitement ce mécanisme de signalement in-app — sans cette livraison, la déclaration au Play Console serait factuellement incohérente avec l'app.
- Reste sur `FlagsScreen` (point d'entrée toujours visible) en attendant un écran `:feature:settings` réel.

---

## v18 — `0.1.0-phase1b.4` — 2026-04-28

**Statut** : `local`
**Commit** : à venir
**Fichier** : `redface2-v18-<date>-<sha>.aab`

Polish post-review : on traite la liste des findings encore ouverts (non-bloquants flaggés par superpowers + Codex + nouveaux surgis avec le feature MP).

### Added
- 5 tests `:core:data.messages.DefaultMessagesRepositoryTest` (Anonymous→null, Authenticated→count, network error→null, logout→null, refetch on re-Authenticated)
- 1 test `:core:network.cookie.PersistentCookieJarTest` `saveFromResponse with expired non-empty cookie removes the entry` (defensive complément à la deletion-marker)

### Changed
- **`PersistentCookieJar.loadForRequest`** — guard JVM-safe : refuse de bloquer le Main thread si un Looper est dispo. La Mutex `storeMutex` sérialise les écritures `save()` et `clear()` côté DataStore pour éliminer la race logout-vs-save sur disque
- **`PersistentCookieJarTest.loadForRequest before first store emission blocks until cookies arrive`** — `Thread.sleep(100ms)` fragile remplacé par `CountDownLatch` (supplier started) + boucle de poll (isDone stays false). Déterministe même sur runner lent
- **`DefaultMessagesRepository`** — log `Log.w` sur échec de fetch au lieu de swallow silencieux. Une ligne "MPs non lus" manquante dans FlagsScreen est maintenant diagnostiquable
- **`DefaultAuthRepository.observeAuthState`** — `distinctUntilChanged()` final, plus d'émissions Anonymous→Anonymous redondantes
- **Konsist anti-leak `@AnonymousClient`** — scope étendu à `/auth/` + `/messages/` (toutes deux authenticated-by-construction). Hardened contre star-import et FQN annotation usage
- **`docs/specs/protocol-hfr.md:40`** — URL canonique "Liste des MPs" corrigée : `forum1.php?cat=prive&...` (pas `message.php` qui ouvre le composer). Note ajoutée
- **`docs/specs/architecture.md`** — `MessagesRepository` documentée dans le bloc des interfaces `:core:domain`, paragraphe sur le pipeline 1B.1
- **`docs/guides/contributing.md`** — section "Dogfood : installer en parallèle d'une release Play" décrit l'overlay `.gradle-user/dogfood.init.gradle` (gitignored)

### Notes
- Aucun changement de comportement utilisateur observable vs v17
- L'overlay dogfood reste gitignored — pas de scénario `:app:bundleRelease` qui expose `applicationIdSuffix=.dogfood` à Play Console

---

## v17 — `0.1.0-phase1b.3` — 2026-04-28

**Statut** : `local`
**Commit** : à venir
**Fichier** : `redface2-v17-<date>-<sha>.aab`

Bonus Phase 1B.1 : compteur de MPs non lus sur l'écran d'accueil, comme preuve « réellement loggé HFR » au-delà de la simple présence du cookie `md_user`.

### Added
- **`MessagesRepository.observeUnreadMpCount(): Flow<Int?>`** dans `:core:domain` — `null` quand anonyme ou avant la première résolution, non-null Int sinon. Sur logout, retourne à `null` à l'émission `Anonymous` suivante.
- **`PrivateMessageListParser`** dans `:core:parser/messages/` — Jsoup parse `tr.sujet img[src]`, compte les filenames `closedbp` (icône HFR « MP non lu »). Convention extraite du legacy v1 `HTMLToPrivateMessageList.java:31-32`, prouvée en prod sur ~10 ans.
- **`HfrClient.getPrivateMessageListPage(page = 1)`** — fetch authentifié `forum1.php?config=hfr.inc&cat=prive&page=1&...` (URL canonique du legacy v1, pas `message.php` que la spec citait par erreur — `protocol-hfr.md:40` à corriger plus tard).
- **`DefaultMessagesRepository`** dans `:core:data/messages/` — combine `AuthState` avec le fetch via `transformLatest` : seul un état `Authenticated` déclenche un fetch ; un échec réseau emit `null` (pas d'affichage spéculatif).
- **`FlagsHomeViewModel.unreadMpCount: StateFlow<Int?>`** + ligne `MPs non lus : N` rendue dans `FlagsScreen` sous le pseudo connecté.

### Tests
- 4 tests `:core:parser.messages.PrivateMessageListParserTest`
  - fixture HFR réelle (50 MPs, tous lus → 0 non lus)
  - HTML synthétique mixed read/unread (validation positive)
  - inbox vide
  - rows non-`tr.sujet` ignorés (anti-faux-positif)
- Fixture `private_messages_list_all_read.html` (122 KB) reprise du legacy `ForumHFR/Redface` (origine HFR prod, 2015 — DOM identique aujourd'hui).

### Notes
- Pas de pagination des MPs : seule la page 1 est fetchée (50 MPs/page côté HFR ; les non-lus sont triés en tête, donc cette page suffit pour l'UX « est-ce qu'il y a du nouveau ? »). La pagination sera traitée si une vraie liste UI atterrit (Phase 1C ou plus tard).
- Pas de pull-to-refresh : la valeur est rafraîchie au prochain login / kill+relance d'app. Suffisant pour preuve d'auth ; un refresh manuel viendra avec l'écran Messages dédié.

---

## v16 — `0.1.0-phase1b.2` — 2026-04-28

**Statut** : `local`
**Commit** : `15c6c34`
**Fichier** : `redface2-v16-20260427-15c6c34.aab` *(le stamp date utilise l'UTC du runner Docker — la build a été lancée le 28 avril ~00:12 Paris, soit encore le 27 en UTC)*

Rebuild administratif de Phase 1B.1 — `versionCode` 15 brûlé côté Play Console, nouveau code `16` requis. Aucun changement code vs v15.

### Notes
- Voir entrées v15 et v14 ci-dessous pour le contenu Phase 1B.1.

---

## v15 — `0.1.0-phase1b.1` — 2026-04-27

**Statut** : `local`
**Commit** : à venir (rebuild Phase 1B.1)
**Fichier** : `redface2-v15-20260427-<sha>.aab`

Rebuild administratif de Phase 1B.1 — `versionCode` 14 déjà uploadé sur Play Console, nouveau code `15` requis pour pouvoir réuploader. Aucun changement fonctionnel vs v14 ; le seul écart code est un polish post-review superpowers.

### Changed
- `AuthRemoteDataSource.classify()` — `LoginError.Unknown` distingue maintenant `"expected md_user cookie not set"` (cookie absent) de `"md_user cookie value mismatched the submitted pseudo"` (cookie présent mais valeur ≠ pseudo soumis). Auparavant les deux cas retournaient le même message « not set » menteur. Diagnostic logs côté dev plus précis ; comportement utilisateur identique (bandeau `LoginError.Unknown` localisé).

### Notes
- Voir entrée v14 ci-dessous pour le contenu Phase 1B.1 complet (login HFR + cookies persistants + AuthState global + Konsist anti-leak).

---

## v14 — `0.1.0-phase1b.0` — 2026-04-27

**Statut** : `local`
**Commit** : à venir (PR feature/1b-1-auth)
**Fichier** : `redface2-v14-20260427-<sha>.aab`

Phase 1B.1 livrée : login HFR utilisable de bout en bout.

### Added
- **Login HFR fonctionnel** — `LoginScreen` (`:feature:auth`) appelle `AuthRepository.login()`, qui POSTe `login_validation.php?config=hfr.inc` via le `@AuthenticatedClient`. Le cookie `md_user` retourné est persisté par `PersistentCookieJar` ↔ `DataStoreCookieStore`, donc la session survit kill/restart de l'app.
- **`AuthState` global** — `FlagsScreen` affiche maintenant `Connecté en tant que <pseudo> · Se déconnecter` ou un CTA `Se connecter à HFR`, alimenté par `FlagsHomeViewModel.authState`.
- **Erreurs typées** — `LoginError.{InvalidCredentials, RateLimited, Network, Unknown}` mappées en bandeaux français localisés dans `LoginScreen`.
- **`:core:auth` non créé** — l'architecture spec place le backbone auth dans `:core:network` (login + cookies) et `:core:data` (repository impl). Le module `:feature:auth` (déjà bootstrap Phase 0) ajoute juste l'UI.
- **Sécurité au repos** — `android:allowBackup="false"` + `fullBackupContent="false"` dans `AndroidManifest.xml` pour exclure les cookies des backups Google Drive (cf. ADR-002 amendé).
- **Konsist @AnonymousClient** (Refs #42, auth-side seulement) — règle architecturale qui interdit aux fichiers sous `/auth/` d'importer le qualifier `@AnonymousClient`. Catch le mismatch silencieux (cookies pas envoyés → session vue comme déconnectée) au build. Le pendant prefetch-side (assertion que `HfrClient.prefetch*` utilise `@AnonymousClient`) reste à activer quand le code prefetch atterrira — `#42` doit donc rester ouvert.
- **DataStore Preferences 1.2.1** — ajouté au version catalog. Persiste les cookies non chiffrés (cf. ADR-002 amendé : password en plaintext POST → chiffrement local redondant face à un attaquant runtime).

### Changed
- **ADR-002 amendé** — alignement avec la décision originale issue [#24 thème 13](https://github.com/ForumHFR/redface2/issues/24#issuecomment-3526003625) : DataStore non chiffré + FBE plateforme, sans clé Keystore custom (la rédaction initiale avait dérivé en réintroduisant AES/GCM Keystore).
- `InMemoryCookieJar` supprimé (aucun consumer prod ni test). Si un futur test a besoin d'un CookieJar isolé en mémoire, il sera réintroduit sous `src/test/`.

### Tests
- 6 tests `:core:data.auth.DataStoreCookieStore` (Robolectric, persist + filter expired + payload corrompu fail-closed)
- 10 tests `:core:network.cookie.PersistentCookieJar` (cache snapshot + merge + deletion-marker + init cold-start)
- 6 tests `:core:network.auth.AuthRemoteDataSource` (MockWebServer, success + 4 erreurs typées + identity mismatch)
- 7 tests `:core:data.auth.DefaultAuthRepository` (MockK + vrai `PersistentCookieJar` + fake CookieStore)
- 3 tests `:core:data.auth.AuthChainIntegrationTest` (MockWebServer + chaîne auth complète)
- 11 tests `:feature:auth.LoginViewModel` (Idle → Submitting → Authenticated/Error, debounce, error mapping)
- 1 test Konsist nouveau (anti-leak `@AnonymousClient` sur les paquets `/auth/`)

### Notes
- Drapeaux réels (parseFlags + `:feature:flags`) attendus en 1B.2 + 1B.3
- Détection session expirée (Interceptor sur 302 → `/login.php`) reportée — Phase 1B.3 ou plus tard
- Pas de biométrie / pas de relogin transparent (Option A actée dans ADR-002)

---

## v13 — `0.1.0-phase1a.1` — 2026-04-27

**Statut** : `local`
**Commit** : `7e42d89` (avant merge PR [#89](https://github.com/ForumHFR/redface2/pull/89))
**Fichier** : `redface2-v13-20260427-7e42d89.aab`

Premier AAB qui affiche sa propre version dans l'UI.

### Added
- `BuildConfig.VERSION_NAME` / `VERSION_CODE` exposés à Kotlin via `buildFeatures.buildConfig = true` ([4d469b8](https://github.com/ForumHFR/redface2/commit/4d469b8))
- `FlagsScreen` rend un footer `Redface 2 — v0.1.0-phase1a.1 (build 13)` (style `labelSmall`, `onSurfaceVariant`) — temporaire jusqu'à ce que `:feature:settings` exporte un About screen

### Changed
- `versionCode` / `versionName` migrent de l'init-script de signing (gitignored) vers `app/build.gradle.kts` (tracké), pour qu'ils soient lisibles, diffables, et accessibles à `BuildConfig`

---

## v12 — `0.1.0-phase1a` — 2026-04-26

**Statut** : `local`
**Commit** : `e749dbf` (avant footer version)
**Fichier** : `redface2-v12-20260427-e749dbf.aab`

Premier AAB Phase 1A complète : la lecture topic passe par le vrai pipeline réseau au lieu d'une fixture embarquée.

### Added
- `:core:network` complet : `HfrClient.getTopicPage(cat, post, page, useAuth)`, `InMemoryCookieJar` host-keyed, qualifiers `@AuthenticatedClient` / `@AnonymousClient` / `@HfrBaseUrl` (PR [#88](https://github.com/ForumHFR/redface2/pull/88))
- `:core:database` v1 : `TopicEntity` (PK `cat,post,page`) + `PostEntity` (PK `cat,numreponse`) + `TopicDao` transactionnel + `PostContent` JSON converter via kotlinx.serialization (PR [#88](https://github.com/ForumHFR/redface2/pull/88))
- `:core:domain.TopicRepository` interface (`Flow<Topic>` cache-aside) + impl `:core:data.TopicRepositoryImpl` (PR [#88](https://github.com/ForumHFR/redface2/pull/88))
- `TopicScreen` lit le vrai topic HFR via `TopicRepository.observeTopicPage(...)` au lieu de `TopicFixtureRepository` (PR [#89](https://github.com/ForumHFR/redface2/pull/89))
- 3 tests d'intégration `:core:data` (`MockWebServer` + Robolectric, fixture `topic_page_single.html`)
- 10 tests `:core:ui` (`parseColor`, `buildInlineText`, `collectInlineMedia` — invariant `MediaCounter` + récursion sur les 6 containers)
- 5 tests `:feature:topic` (cache+fresh, fail-no-cache, fail-after-cache → cache préservé, retry)

### Changed
- `Mode.Placeholder` retiré de `TopicUiState` — toute paire `(cat, post)` est légitime
- `availablePages` dérivé de `topic.totalPages` à chaque émission
- UX cache-first : un échec réseau **après** un cache hit garde le contenu visible

### Removed
- `TopicFixtureRepository`, `FixedTopicFixtures`, `AssetTopicFixtureRepository`, `provideTopicFixtureRepository` (mort code après le rebind)
- 3 fixtures HTML embarquées dans `app/src/main/assets/topic_khakha/` (~415 KB)

### Notes
- Pull-to-refresh, Snackbar pour le silent fail réseau, snapshot test quote depth ≥ 3 sont déférés à Phase 1D Polish
- Konsist `@AnonymousClient` rule (issue [#42](https://github.com/ForumHFR/redface2/issues/42)) déférée à Phase 1B (besoin du vrai code prefetch à scanner)

---

## v11 — `0.1.0-conventions` — 2026-04-26

**Statut** : `local`
**Commit** : `2f86051` (avant les 1A backbone + bind)
**Fichier** : `redface2-v11-20260426-2f86051.aab`

Premier AAB signé reproduit-iblement via `--init-script` Gradle. Phase 0 finie + slice topic fixe.

### Added
- Slice topic fixe : `TopicScreen` rend une fixture HFR réelle (`topic_khakha_page_146.html`) via `:core:parser` → AST `PostContent` → `:core:ui` `PostRenderer` (PRs [#78](https://github.com/ForumHFR/redface2/pull/78), [#80](https://github.com/ForumHFR/redface2/pull/80))
- Bottom-nav 4 onglets, navigation Compose Navigation 3, thème Material 3 clair / sombre / AMOLED
- Pipeline build signed AAB stamping `redface2-v<N>-<YYYYMMDD>-<sha>.aab`

### Notes
- Pas de réseau réel — `TopicFixtureRepository` charge un asset embarqué
- Login HFR / Drapeaux réels / Forum réel arrivent en Phase 1B / 1C
