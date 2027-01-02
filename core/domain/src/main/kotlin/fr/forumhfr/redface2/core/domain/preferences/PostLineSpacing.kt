package fr.forumhfr.redface2.core.domain.preferences

/** Multiplies the line height of post prose after the reading font preset has been applied. */
enum class PostLineSpacing(val factor: Float) {
    TIGHT(0.9f),
    NORMAL(1f),
    AIRY(1.15f),
}
