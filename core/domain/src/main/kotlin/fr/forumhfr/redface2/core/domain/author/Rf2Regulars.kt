package fr.forumhfr.redface2.core.domain.author

import fr.forumhfr.redface2.core.domain.blacklist.canonicalizePseudo
import java.time.LocalDate

/** Stored canonicalised, like the creators' list. */
private val RF2_REGULAR_CANONICALS: Set<String> = setOf(
    "AnthonyD",
    "antiseptiqueIncolore",
    "Ayuget",
    "Batman-Fr",
    "bitubo",
    "CharLee",
    "Colonel MythO",
    "Dintr-un lemn",
    "garath_",
    "jungledede",
    "Lt Ripley",
    "MisterDams",
    "muzah",
    "nicko",
    "qwazer",
    "styx42",
    "thibw",
    "thom@s",
    "tinc",
).mapTo(mutableSetOf(), ::canonicalizePseudo)

private val LAST_SILVER_DAY: LocalDate = LocalDate.of(2026, 12, 27)

/** `true` when [pseudo] is a regular of the DEV topic (case / format-char / NBSP insensitive). */
fun isRf2Regular(pseudo: String): Boolean = canonicalizePseudo(pseudo) in RF2_REGULAR_CANONICALS

/** The regulars' silver pseudos are temporary: December 27th, 2026 is their last day. */
fun areSilverPseudosOn(today: LocalDate): Boolean = !today.isAfter(LAST_SILVER_DAY)
