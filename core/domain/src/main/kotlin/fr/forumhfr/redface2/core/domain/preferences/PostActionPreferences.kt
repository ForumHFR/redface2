package fr.forumhfr.redface2.core.domain.preferences

enum class PostActionPlacement {
    TOP,
    BOTTOM,
    BOTH,
    ;

    val showsTop: Boolean get() = this != BOTTOM
    val showsBottom: Boolean get() = this != TOP
}

enum class PostActionFormat {
    TEXT,
    ICONS,
}

data class PostActionPreferences(
    val placement: PostActionPlacement = PostActionPlacement.BOTTOM,
    val format: PostActionFormat = PostActionFormat.TEXT,
    /** While posts are selected, « ❝N » takes the reply button's place. Off, both buttons stay. */
    val quotesReplaceReply: Boolean = true,
)
