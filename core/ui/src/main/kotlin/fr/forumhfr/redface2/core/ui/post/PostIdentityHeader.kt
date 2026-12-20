package fr.forumhfr.redface2.core.ui.post

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.PostActionFormat
import fr.forumhfr.redface2.core.ui.avatar.DEFAULT_AVATAR_SIZE
import fr.forumhfr.redface2.core.ui.avatar.RedfaceUserAvatar

/**
 * #351 — the poster-identity line shared by the topic post card and the private-message thread card:
 * an avatar, an author pseudo and a date, optionally with a contextual-menu trigger and an extra
 * sub-line. The neutral half of the identity; the tinted strip behind it is [PostIdentityBand], a
 * separate primitive so each reading host can own its colour independently from this layout.
 *
 * Layout: `Row[ avatar, Column(weight 1f){ pseudo ; date + subline }, trailing ]`, centred so the
 * avatar reads against the name+date block as one tidy unit. Slots, so each feature supplies its own
 * labels/icons without `:core:ui` reaching a feature string or a material-icon:
 *  - [pseudo] (optional) — overrides the default pseudo text; the topic and MP pass the gold-sheen
 *    [CreatorPseudoText] for an RF2 creator, and can use the slot to juxtapose a staff-role pill
 *    (#221). When `null`, a plain ellipsised [Text] of [author] is drawn. Note:
 *    [onAuthorClick] is applied to that fallback text only — a supplied [pseudo] owns its own
 *    interaction. CONTRACT (#884): the provided slot also OWNS the post heading semantics — exactly
 *    one node inside it must set `semantics { heading() }`, on the real pseudo text node (the best
 *    TalkBack target). The header deliberately adds NO heading around a supplied slot: wrapping it
 *    would DOUBLE the per-post heading for every caller that marks its own node. The flip side is
 *    that a slot which forgets the marker silently loses heading navigation — guards:
 *    `PostIdentityHeaderTest` (contract, both directions) plus one exactly-one-heading assert per
 *    production variant (`TopicPostCardFullWidthTest`, `MessageCardShellSmokeTest`).
 *  - [dateTrailing] (optional) — the topic's and MP's data-driven `· édité` marker (#483/#1051).
 *  - [dateIcon] (optional) — the topic's mood icon (#340). With header actions, the date and icon
 *    can wrap as a group ahead of the time and edit marker. [dateText] uses a space before its time.
 *  - [supportingContentColorOverride] — lets a structural two-tone band make the date explicit
 *    (white for moderation); `null` preserves the historical `onSurfaceVariant` role.
 *  - [subline] (optional) — extra line under the date; unused by the topic now, available for MP.
 *  - [actions] (optional) — direct post actions, laid out inline or below the identity row.
 *  - [trailing] (optional) — the `⋯` per-post menu glyph supplied by topic and MP cards; `null` for
 *    hosts without a contextual menu.
 *
 * Clicks: [RedfaceUserAvatar] carries no `onClick` of its own, so the avatar tap is a
 * `Modifier.clickable` this header wraps around it (with `role = Role.Button` and a
 * `minimumInteractiveComponentSize()` so the 40.dp avatar still meets the Material 48.dp target). The
 * pseudo fallback gets a clickable WITHOUT the min-size box (it would inflate the line and float the
 * text — same trade-off the topic card made: the avatar beside it is the 48.dp-compliant target for
 * the same action). On-click labels come from the call-site ([onAvatarClickLabel]/[onAuthorClickLabel])
 * since the labels are feature strings. [avatarContentDescription] overrides the avatar's TalkBack
 * announcement for a non-personal avatar (e.g. a multi-recipient MP labelled « Interlocuteurs
 * multiples »).
 *
 * A11y (#884) : the pseudo line is a TalkBack heading — heading navigation jumps from post to post
 * on the identity line, on the topic AND the MP. The fallback [Text] carries `heading()` on its own
 * node; a supplied [pseudo] slot OWNS its heading instead (vague 3, cf. the [pseudo] contract
 * above): exactly one node inside the slot sets `semantics { heading() }` and the header adds no
 * wrapper around it (a generic wrapper heading would DOUBLE the per-post heading, cf.
 * `TopicPostCardFullWidthTest`). No synthetic contentDescription — nothing is announced twice.
 */
@Composable
@Suppress("LongParameterList") // Shared identity slot: avatar/pseudo/date data + 2 clicks + 3 slots.
fun PostIdentityHeader(
    author: String,
    avatarUrl: String?,
    dateText: String,
    modifier: Modifier = Modifier,
    onAvatarClick: (() -> Unit)? = null,
    onAvatarClickLabel: String? = null,
    onAuthorClick: (() -> Unit)? = null,
    onAuthorClickLabel: String? = null,
    avatarContentDescription: String? = null,
    avatarSpacing: Dp = DEFAULT_AVATAR_SPACING,
    lineSpacing: Dp = DEFAULT_LINE_SPACING,
    supportingContentColorOverride: Color? = null,
    pseudo: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    dateTrailing: (@Composable () -> Unit)? = null,
    subline: (@Composable () -> Unit)? = null,
    actions: PostHeaderActions? = null,
    dateIcon: (@Composable () -> Unit)? = null,
) {
    val supportingContentColor =
        supportingContentColorOverride ?: MaterialTheme.colorScheme.onSurfaceVariant
    val identity: @Composable (Boolean) -> Unit = { inlineActions ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (!inlineActions) Arrangement.spacedBy(avatarSpacing) else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val avatarModifier = if (onAvatarClick != null) {
                Modifier
                    .clickable(
                        onClick = onAvatarClick,
                        role = Role.Button,
                        onClickLabel = onAvatarClickLabel,
                    )
                    // Keep the clickable semantics outside the 40.dp avatar so its own bounds expose
                    // the complete Material 48.dp target, not only touch-target expansion around it.
                    .minimumInteractiveComponentSize()
            } else {
                Modifier
            }
            RedfaceUserAvatar(
                avatarUrl = avatarUrl,
                author = author,
                modifier = avatarModifier,
                contentDescriptionOverride = avatarContentDescription,
            )
            if (inlineActions) {
                // The quote buttons already include space around their glyphs; keep that width for the date.
                Spacer(Modifier.width(avatarSpacing))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(lineSpacing),
            ) {
                if (pseudo != null) {
                    // #884 a11y — a caller-supplied pseudo owns its heading semantics (the topic and
                    // feature branches mark their real pseudo text node); wrapping the slot here
                    // would double the heading.
                    pseudo()
                } else {
                    val pseudoModifier = if (onAuthorClick != null) {
                        Modifier.clickable(
                            onClick = onAuthorClick,
                            role = Role.Button,
                            onClickLabel = onAuthorClickLabel,
                        )
                    } else {
                        Modifier
                    }
                    Text(
                        text = author,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        // #884 a11y — heading() rides on the pseudo node itself (best TalkBack target).
                        modifier = pseudoModifier.semantics { heading() },
                    )
                }
                PostIdentityMetadata(
                    dateText = dateText,
                    color = supportingContentColor,
                    wrapGroups = actions != null,
                    dateIcon = dateIcon,
                    dateTrailing = dateTrailing,
                )
                subline?.invoke()
            }
            if (inlineActions) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    actions?.let { PostActionRow(it.actions, it.format, inHeader = true) }
                    trailing?.invoke()
                }
            } else {
                trailing?.invoke()
            }
        }
    }
    when {
        actions == null -> Column(modifier) { identity(false) }
        actions.format == PostActionFormat.TEXT -> Column(modifier) {
            identity(false)
            PostActionRow(actions.actions, actions.format, Modifier.fillMaxWidth(), inHeader = true)
        }
        else -> HeaderWithIconActions(
            actions = actions,
            reservedWidth = avatarSpacing +
                (if (onAvatarClick == null) DEFAULT_AVATAR_SIZE else PostActionTargetSize) +
                (if (trailing == null) 0.dp else PostActionTargetSize),
            dateText = dateText,
            modifier = modifier,
            identity = identity,
        )
    }
}

@Composable
private fun HeaderWithIconActions(
    actions: PostHeaderActions,
    reservedWidth: Dp,
    dateText: String,
    modifier: Modifier,
    identity: @Composable (Boolean) -> Unit,
) {
    val dateSize = rememberTextMeasurer().measure(dateText, MaterialTheme.typography.labelMedium).size
    val dateWidth = with(LocalDensity.current) { dateSize.width.toDp() }
    // Reserve the identity's date at the actual font scale, the avatar, the menu and every target.
    val inlineWidth = reservedWidth + dateWidth + PostActionTargetSize * actions.actions.count
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val inline = maxWidth >= inlineWidth
        Column {
            identity(inline)
            if (!inline) {
                PostActionRow(actions.actions, actions.format, Modifier.fillMaxWidth(), inHeader = true)
            }
        }
    }
}

@Composable
private fun PostIdentityMetadata(
    dateText: String,
    color: Color,
    wrapGroups: Boolean,
    dateIcon: (@Composable () -> Unit)?,
    dateTrailing: (@Composable () -> Unit)?,
) {
    val spacing = Arrangement.spacedBy(4.dp)
    when {
        dateIcon == null && dateTrailing == null -> PostIdentityDate(dateText, color)
        wrapGroups -> {
            val date = dateText.substringBeforeLast(' ')
            val time = dateText.substringAfterLast(' ', missingDelimiterValue = "")
            FlowRow(horizontalArrangement = spacing, itemVerticalAlignment = Alignment.CenterVertically) {
                FlowRow(horizontalArrangement = spacing, itemVerticalAlignment = Alignment.CenterVertically) {
                    PostIdentityDate(date, color)
                    dateIcon?.invoke()
                }
                // Wrap the time and marker together whenever they fit. At larger font scales the
                // group itself can wrap so both remain readable.
                FlowRow(horizontalArrangement = spacing, itemVerticalAlignment = Alignment.CenterVertically) {
                    if (time.isNotEmpty()) PostIdentityDate(time, color)
                    dateTrailing?.invoke()
                }
            }
        }
        else -> Row(horizontalArrangement = spacing, verticalAlignment = Alignment.CenterVertically) {
            PostIdentityDate(dateText, color)
            if (dateIcon == null) {
                dateTrailing?.invoke()
            } else {
                Row(horizontalArrangement = spacing, verticalAlignment = Alignment.CenterVertically) {
                    dateIcon()
                    dateTrailing?.invoke()
                }
            }
        }
    }
}

@Composable
private fun PostIdentityDate(text: String, color: Color) {
    Text(text = text, style = MaterialTheme.typography.labelMedium, color = color)
}

/** Default avatar↔identity gap. Overridable by the call-site (#351 — density stays feature-owned). */
private val DEFAULT_AVATAR_SPACING: Dp = 12.dp

/** Default pseudo↔date gap. Overridable by the call-site (#351 — density stays feature-owned). */
private val DEFAULT_LINE_SPACING: Dp = 2.dp
