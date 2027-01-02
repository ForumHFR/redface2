package fr.forumhfr.redface2.core.ui.post

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import fr.forumhfr.redface2.core.domain.blacklist.canonicalizePseudo
import fr.forumhfr.redface2.core.domain.preferences.PostLineSpacing
import fr.forumhfr.redface2.core.ui.motion.rememberAnimationsEnabled
import fr.forumhfr.redface2.core.ui.pager.reserveHorizontalScroll
import fr.forumhfr.redface2.core.ui.R
import fr.forumhfr.redface2.core.ui.theme.LocalAdjustableDarkSurface
import fr.forumhfr.redface2.core.ui.theme.LocalBlockedQuoteAuthors
import fr.forumhfr.redface2.core.ui.theme.LocalEgoQuotePseudo
import fr.forumhfr.redface2.core.ui.theme.LocalFoldLongQuotes
import fr.forumhfr.redface2.core.ui.theme.LocalIgnoreInlineColors
import fr.forumhfr.redface2.core.ui.theme.LocalPostImageCorners
import fr.forumhfr.redface2.core.ui.theme.LocalPostImageMaxWidth
import fr.forumhfr.redface2.core.ui.theme.LocalPostLineSpacing
import fr.forumhfr.redface2.core.ui.theme.LocalReadingTileOutline
import fr.forumhfr.redface2.core.ui.theme.egoHighlightColors
import fr.forumhfr.redface2.core.ui.theme.usesAmoledBase
import fr.forumhfr.redface2.core.model.PostBlock
import fr.forumhfr.redface2.core.model.PostContent
import fr.forumhfr.redface2.core.model.PostInline
import fr.forumhfr.redface2.core.model.SmileyKind
import fr.forumhfr.redface2.core.model.isCcImageUrl
import fr.forumhfr.redface2.core.model.sharesListSpacingWith
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Maximum number of nested quote levels that render expanded inline. Issue #3 explicit
 * contract: "Max N=3 niveaux visibles, reste collapsible". Beyond that the quote tail
 * collapses to an "Afficher les citations imbriquées" Card so the user can opt in.
 *
 * Exposed `internal` (not `private`) so the JVM unit test in [PostRendererQuoteDepthTest] can
 * pin both the value and the depth predicate without instantiating the `@Composable`
 * [QuoteBlock] (which would require Robolectric — see issue #130 for that path).
 */
internal const val MAX_VISIBLE_QUOTE_DEPTH = 3

/**
 * Returns true when a `Quote` block at the given recursion depth must render as
 * `CollapsedQuoteBlock` instead of expanding inline. Pure decision so the rule is testable
 * without entering Compose; `QuoteBlock` is the only call site.
 */
internal fun isCollapsedQuoteDepth(depth: Int): Boolean = depth >= MAX_VISIBLE_QUOTE_DEPTH

/**
 * Issue #332 — character budget above which a TOP-LEVEL `[quote]`/`[quotemsg]` block renders
 * folded to a one-line header by default ("longues citations… repliées sur une ligne, dépliables
 * au clic puis repliables"), mirroring the long-quote behaviour of the existing HFR userscript.
 *
 * 280 ≈ a few lines of body text: a one- or two-sentence citation (the common "je cite la phrase à
 * laquelle je réponds" case) stays expanded so the reader never has to tap for a short quote, while
 * a wall-of-text citation folds away by default and can be opened on demand.
 *
 * This is ORTHOGONAL to [MAX_VISIBLE_QUOTE_DEPTH] / [isCollapsedQuoteDepth] (issue #3/#82 — collapse
 * by NESTING depth, not length): the length fold only applies at depth 0 (see [isLongQuote]) so the
 * two never compete on the same block.
 */
internal const val LONG_QUOTE_CHAR_THRESHOLD = 280

/**
 * Total length of the visible text carried by a [PostContent] (paragraph text + nested quote text,
 * line breaks counted as one char, plus one separator per block boundary since consecutive blocks
 * render on their own lines). Pure so the long-quote rule is pinned in a JVM test without entering
 * Compose; smiley tokens and image alt-text are deliberately ignored — they are not "reading length"
 * and a smiley-heavy line should not force a fold. A nested spoiler contributes nothing: its body is
 * hidden behind its own toggle by default, so it adds no visible reading length to the fold decision
 * (else a short quote wrapping a long spoiler would fold before the spoiler toggle even shows).
 */
internal fun quoteVisibleTextLength(content: PostContent): Int {
    if (content.blocks.isEmpty()) return 0
    // +1 per block boundary: consecutive paragraphs/blocks render on separate lines, so a quote made
    // of many short blocks accumulates the visible breaks between them (Codex review).
    return content.blocks.sumOf(::blockVisibleTextLength) + (content.blocks.size - 1)
}

private fun blockVisibleTextLength(block: PostBlock): Int = when (block) {
    is PostBlock.Paragraph -> block.inlines.sumOf(::inlineVisibleTextLength)
    is PostBlock.Quote -> quoteVisibleTextLength(block.content)
    is PostBlock.Spoiler -> 0
    is PostBlock.Fixed -> block.text.length
    is PostBlock.CodeBlock -> block.text.length
    is PostBlock.Image -> 0
}

private fun inlineVisibleTextLength(inline: PostInline): Int = when (inline) {
    is PostInline.Text -> inline.value.length
    PostInline.LineBreak -> 1
    is PostInline.Strong -> inline.children.sumOf(::inlineVisibleTextLength)
    is PostInline.Emphasis -> inline.children.sumOf(::inlineVisibleTextLength)
    is PostInline.Underline -> inline.children.sumOf(::inlineVisibleTextLength)
    is PostInline.Strike -> inline.children.sumOf(::inlineVisibleTextLength)
    is PostInline.Color -> inline.children.sumOf(::inlineVisibleTextLength)
    is PostInline.Link -> inline.children.sumOf(::inlineVisibleTextLength)
    is PostInline.InlineImage -> 0
    is PostInline.Smiley -> 0
}

/**
 * Issue #332 — true when a quote must fold by default because it is "long" (since #784 the fold
 * shows a bounded PREVIEW instead of a bare header line, cf. [FoldableQuoteBlock]).
 * Restricted to [quoteDepth] == 0: a nested quote is already governed by the depth rule
 * ([isCollapsedQuoteDepth]) and the parent fold, so folding it again by length would stack two
 * different toggles on the same sub-tree. Pure decision, pinned in [PostRendererQuoteDepthTest].
 */
internal fun isLongQuote(block: PostBlock.Quote, quoteDepth: Int): Boolean =
    quoteDepth == 0 && quoteVisibleTextLength(block.content) > LONG_QUOTE_CHAR_THRESHOLD

/**
 * #784 — how many `bodyMedium` lines of a folded long quote stay visible as a PREVIEW. 5 lines ≈
 * the reading depth of a short citation: enough context to decide whether the wall of text is
 * worth unfolding, small enough that a folded quote never dominates the post. Pure constant so
 * the budget is pinned in [PostRendererQuoteDepthTest] and any change is a deliberate review step.
 */
internal const val LONG_QUOTE_PREVIEW_LINES = 5

/** #784 — fallback line height (sp) when the theme leaves `bodyMedium.lineHeight` unspecified. */
internal const val LONG_QUOTE_FALLBACK_LINE_HEIGHT_SP = 20f

/**
 * #784 — max height (sp) of the folded preview container: [LONG_QUOTE_PREVIEW_LINES] ×
 * the body line height. Sp on purpose so the preview grows with the user's font scale (a fixed
 * dp cap would show fewer lines at accessibility font sizes). Pure so the sizing rule is
 * testable without composing anything ([PostRendererQuoteDepthTest]).
 */
internal fun longQuotePreviewMaxHeightSp(bodyLineHeightSp: Float): Float {
    val line = if (bodyLineHeightSp > 0f) bodyLineHeightSp else LONG_QUOTE_FALLBACK_LINE_HEIGHT_SP
    return line * LONG_QUOTE_PREVIEW_LINES
}

// Scale after conversion to preserve the original cap under non-linear system font scaling.
internal fun Density.longQuotePreviewMaxHeight(bodyLineHeightSp: Float, spacing: PostLineSpacing): Dp =
    longQuotePreviewMaxHeightSp(bodyLineHeightSp).sp.toDp() * spacing.factor

/** #784 — tolerance for the clip decision below (sub-pixel rounding of the constrained height). */
internal const val LONG_QUOTE_CLIP_TOLERANCE_PX = 1f

/**
 * #784 — whether the folded preview actually CLIPPED its content: the constrained box reports a
 * height at (or within a rounding tolerance of) the cap only when the content wanted more room.
 * Gates the bottom fade so a quote that is « long » by character count but renders short (wide
 * screen, media-light text) is not painted with a misleading « more below » scrim. Pure decision,
 * pinned in [PostRendererQuoteDepthTest].
 */
internal fun isLongQuotePreviewClipped(contentHeightPx: Float, maxHeightPx: Float): Boolean =
    contentHeightPx >= maxHeightPx - LONG_QUOTE_CLIP_TOLERANCE_PX

/**
 * Which themed accent the [QuoteFrame] left bar uses. Issue #252 — a **bare** `[quote]` (typed by
 * hand, no author) is the user formatting their own text, not citing a sourced post, so it must read
 * differently from a real HFR citation (`[quotemsg=]`, author set) and from a nested citation:
 *
 *  - [BARE] → neutral `outline` accent, regardless of depth: "quoted text, no source".
 *  - [SOURCED_EVEN] / [SOURCED_ODD] → the existing `primary` / `tertiary` alternation that keeps a
 *    subtle hierarchy for nested real citations (cf. [QuoteFrame] KDoc).
 *
 * The author palette stays colored (red/gold) so a citation always looks "sourced"; the bare quote
 * gets the muted neutral so the two are unambiguous in light, dark and AMOLED (where `secondary`
 * would collide with `primary`). Pure decision so it is pinned in [PostRendererQuoteDepthTest]
 * without entering Compose.
 */
internal enum class QuoteAccentRole { BARE, SOURCED_EVEN, SOURCED_ODD }

internal fun quoteAccentRole(quoteDepth: Int, isBareQuote: Boolean): QuoteAccentRole = when {
    isBareQuote -> QuoteAccentRole.BARE
    quoteDepth % 2 == 0 -> QuoteAccentRole.SOURCED_EVEN
    else -> QuoteAccentRole.SOURCED_ODD
}

/**
 * #252/#254 — a quote is "bare" (a hand-typed `[quote]`, no source) only when it carries **no source
 * metadata at all**. Author alone is not enough: a sourced `[quotemsg=id,page,user]` parsed in the
 * editor preview (`BbcodeContentParser`) yields `author == null` but a non-null `numreponse`, so an
 * author-only test would wrongly paint a sourced citation with the bare neutral accent + "Citation"
 * header. Reading-path citations always carry an author, so this only changes the editor-preview case.
 */
internal fun isBareQuote(quote: PostBlock.Quote): Boolean =
    quote.author == null && quote.numreponse == null && quote.page == null

/**
 * #785 — true when a quote cites a black-listed author: the quote's parsed author matches (by the
 * canonical key, cf. [canonicalizePseudo]) one of the blocked canonicals the reading surface
 * provided through [LocalBlockedQuoteAuthors]. Author-only on purpose: a citation HFR served in
 * the dynamic `forum2.php` form keeps `page`/`numreponse` null but still carries the author, so
 * the mask must never depend on the jump coordinates. A `[quotemsg]` forged with an arbitrary
 * pseudo masks too — acceptable, the author line is the only identity a citation carries. Pure
 * decision so it is pinned in [PostRendererQuoteDepthTest] without entering Compose.
 */
internal fun isBlockedQuoteAuthor(author: String?, blockedCanonicals: Set<String>): Boolean {
    if (author == null || blockedCanonicals.isEmpty()) return false
    return canonicalizePseudo(author) in blockedCanonicals
}

/**
 * Returns whether a top-level sourced quote belongs to the authenticated topic reader.
 *
 * Both nullable inputs are rejected before canonicalization: a bare `[quote]` on a surface using
 * [LocalEgoQuotePseudo]'s `null` default must never become an EgoQuote through `null == null`.
 * Nested quotes are excluded so only the direct citation that the current post answers is marked.
 */
internal fun isEgoQuote(author: String?, quoteDepth: Int, egoCanonical: String?): Boolean {
    if (egoCanonical == null || author == null || quoteDepth != 0) return false
    return canonicalizePseudo(author) == egoCanonical
}

@Composable
// LongParameterList: content and layout, selection ownership, and independent host actions.
@Suppress("LongParameterList")
fun PostRenderer(
    content: PostContent,
    modifier: Modifier = Modifier,
    // #281 — opt-in, default OFF so callers make the choice explicitly and we never silently change
    // surfaces outside scope (the editor BBCode preview and signatures keep their non-selectable
    // rendering). Both reading surfaces — topic AND private messages since #1042 — pass
    // `selectable = true` through ReadingPostCard, which keeps the capability structurally
    // constant over the card's lifetime (#946).
    selectable: Boolean = false,
    // #1391 — The reading list increments this epoch on a plain tap after a selection gesture.
    // Re-keying the selection host drops its selection while movable content keeps spoiler/media state.
    selectionEpoch: Int = 0,
    // #699 — invoked with the cited post's `(page, numreponse)` when the reader taps a sourced
    // quote's header. Null (default) keeps the header inert — both reading surfaces, topic and
    // private messages, wire it (the editor preview and signatures have nowhere to navigate).
    onGoToCitedPost: ((page: Int, numreponse: Int) -> Unit)? = null,
    // Ordered actions with distinct keys before Share and Web search, only for selectable content.
    leadingSelectionActions: List<PostSelectionAction> = emptyList(),
    // #813/#960 — media failure/retry state is NOT a parameter anymore: the per-URL
    // MediaAttemptLedger (ambient, process-wide) carries it, and the hosting screen retries
    // through the scoped public seam `retryFailedPostMedia(urls)` instead of the pre-#960
    // screen-owned refresh-generation bump.
) {
    if (selectable) {
        // #281 — allow selecting / copying a post's text. The SelectionContainer is wrapped at this
        // ENTRY POINT only, so recursive quotes and spoilers share the same selection owner.
        // Links (LinkAnnotation.Url) stay tappable.
        // Inline media contribute their alternate text to the selection, including native Copy.
        ResettableSelectionContainer(
            selectionEpoch = selectionEpoch,
            modifier = modifier,
            leadingSelectionActions = leadingSelectionActions,
        ) {
            val selection = LocalPostSelectionState.current
            // Clear during apply when a render input changes. Foundation does not refresh its
            // cached selection when a selected Text disappears. Keep the body and its fold state.
            DisposableEffect(
                selection,
                content,
                LocalBlockedQuoteAuthors.current,
                LocalFoldLongQuotes.current,
                LocalPostFolds.current,
                LocalFoldPath.current,
                stringResource(R.string.post_inline_image_alt),
            ) {
                onDispose { selection?.clear() }
            }
            PostBlocksRenderer(blocks = content.blocks, quoteDepth = 0, onGoToCitedPost = onGoToCitedPost)
        }
    } else {
        PostBlocksRenderer(
            blocks = content.blocks,
            modifier = modifier,
            quoteDepth = 0,
            onGoToCitedPost = onGoToCitedPost,
        )
    }
}

internal val LocalPostSelectionState = staticCompositionLocalOf<SelectionState?> { null }

/**
 * Recreates the selection owner when [selectionEpoch] changes without recreating its content.
 * [movableContentOf] gives the post body its own composition identity, so nested remember state
 * (notably opened spoilers and image attempts) survives the selection reset.
 */
@Composable
internal fun ResettableSelectionContainer(
    selectionEpoch: Int,
    modifier: Modifier = Modifier,
    leadingSelectionActions: List<PostSelectionAction> = emptyList(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val validatedActions = remember(leadingSelectionActions) {
        leadingSelectionActions.also(::requireUniquePostSelectionKeys)
    }
    val currentLeadingActions = rememberUpdatedState(validatedActions)
    val movableContent = remember { movableContentOf<@Composable () -> Unit> { it() } }
    key(selectionEpoch) {
        // Keep the selected post excerpts out of saved instance state.
        val state = remember { SelectionState() }
        WithPostSelectionToolbar(modifier) { selectionModifier ->
            SelectionContainer(
                state = state,
                modifier = selectionModifier.postSelectionActions(state, context, currentLeadingActions),
            ) {
                CompositionLocalProvider(LocalPostSelectionState provides state) {
                    movableContent(content)
                }
            }
        }
    }
}

@Composable
private fun PostBlocksRenderer(
    blocks: List<PostBlock>,
    modifier: Modifier = Modifier,
    quoteDepth: Int,
    onGoToCitedPost: ((page: Int, numreponse: Int) -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val parentPath = LocalFoldPath.current
        val frames = LocalPostSelectionFrames.current
        blocks.forEachIndexed { index, block ->
            val path = "$parentPath/$index"
            when (block) {
                is PostBlock.Paragraph -> when {
                    blocks.getOrNull(index - 1).sharesListSpacingWith(block) -> Unit
                    block.isBulletList || block.sharesListSpacingWith(blocks.getOrNull(index + 1)) ->
                        BulletListGroup(blocks, index, parentPath, frames)
                    else -> ParagraphBlock(block.inlines, PostSelectionBlock(path, frames))
                }
                is PostBlock.Quote -> WithPostSelectionFrame("$parentPath/q$index", PostSelectionTag.Quote) {
                    QuoteBlock(block, quoteDepth, onGoToCitedPost)
                }
                is PostBlock.Spoiler -> WithPostSelectionFrame("$parentPath/s$index", PostSelectionTag.Spoiler) {
                    SpoilerBlock(block, quoteDepth, onGoToCitedPost)
                }
                is PostBlock.Image -> BlockImage(
                    url = block.url,
                    description = block.description,
                    selectionBlock = PostSelectionBlock(path, frames),
                )
                is PostBlock.Fixed -> FixedBlock(
                    block, PostSelectionBlock(path, frames + PostSelectionFrame(path, PostSelectionTag.Fixed)),
                )
                is PostBlock.CodeBlock -> CodeBlockBlock(
                    block, PostSelectionBlock(path, frames + PostSelectionFrame(path, PostSelectionTag.Code)),
                )
            }
        }
    }
}

@Composable
private fun WithPostSelectionFrame(path: String, tag: PostSelectionTag, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalFoldPath provides path,
        LocalPostSelectionFrames provides (LocalPostSelectionFrames.current + PostSelectionFrame(path, tag)),
        content = content,
    )
}

/**
 * Android rounds each leading margin up to whole pixels. Measure up to the first letter
 * so the space after the bullet counts even when the layout trims trailing whitespace.
 */
@Composable
internal fun rememberBulletIndent(): TextIndent {
    val body = MaterialTheme.typography.bodyMedium
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(body, measurer, density) {
        val advance = measurer.measure("• M", body).getHorizontalPosition(2, usePrimaryDirection = true)
        with(density) {
            val first = (body.fontSize.value * 8f / 14f).sp
            TextIndent(first, (ceil(first.toPx()) + advance).toDp().toSp())
        }
    }
}

internal fun Density.bulletInsetPx(indent: TextIndent): Int = ceil(indent.restLine.toPx()).toInt()

/** Keep the original selection paths. Only the outer edges of a continuous run lose leading. */
@Composable
private fun BulletListGroup(
    blocks: List<PostBlock>,
    start: Int,
    parentPath: String,
    frames: List<PostSelectionFrame>,
) {
    val paragraphs = remember(blocks, start) {
        var end = start
        while (blocks[end].sharesListSpacingWith(blocks.getOrNull(end + 1))) end++
        blocks.subList(start, end + 1).map { it as PostBlock.Paragraph }
    }
    // A promoted gallery consumes the separators on both sides, even across a list boundary.
    val galleries = remember(paragraphs) {
        val segments = paragraphs.map {
            if (containsContentImage(it.inlines)) partitionParagraph(it.inlines) else emptyList()
        }
        segments.zipWithNext { left, right ->
            left.lastOrNull() is ParagraphSegment.MediaRun || right.firstOrNull() is ParagraphSegment.MediaRun
        }
    }
    val indent = rememberBulletIndent()
    Column {
        paragraphs.forEachIndexed { index, paragraph ->
            if (galleries.getOrNull(index - 1) == true) Spacer(Modifier.height(8.dp))
            val inlines = if (galleries.getOrNull(index) == true) {
                paragraph.inlines.dropLastWhile { it == PostInline.LineBreak }
            } else paragraph.inlines
            val layout = ListParagraphLayout(
                indent = indent.takeIf { paragraph.isBulletList },
                joinedAbove = galleries.getOrNull(index - 1) == false,
                joinedBelow = galleries.getOrNull(index) == false,
            )
            ParagraphBlock(inlines, PostSelectionBlock("$parentPath/${start + index}", frames), layout)
        }
    }
}

private data class ListParagraphLayout(
    val indent: TextIndent?,
    val joinedAbove: Boolean,
    val joinedBelow: Boolean,
) {
    fun applyTo(body: TextStyle): TextStyle {
        val trim = when {
            joinedAbove && joinedBelow -> LineHeightStyle.Trim.None
            joinedAbove -> LineHeightStyle.Trim.LastLineBottom
            joinedBelow -> LineHeightStyle.Trim.FirstLineTop
            else -> LineHeightStyle.Trim.Both
        }
        // A shared alignment keeps the descent identical when only one neighbour contains a sprite.
        val height = body.lineHeightStyle ?: LineHeightStyle.Default
        return body.copy(
            textIndent = indent,
            lineHeightStyle = height.copy(alignment = LineHeightStyle.Alignment.Bottom, trim = trim),
        )
    }
}

/** Paragraphs away from a list keep [body] untouched. */
private fun ListParagraphLayout?.styleFor(body: TextStyle): TextStyle = this?.applyTo(body) ?: body

@Composable
internal fun postBodyStyle(): TextStyle {
    val body = MaterialTheme.typography.bodyMedium
    val spacing = LocalPostLineSpacing.current
    if (spacing == PostLineSpacing.NORMAL || !body.lineHeight.isSp) return body
    return body.copy(lineHeight = (body.lineHeight.value * spacing.factor).sp)
}

@Composable
private fun ParagraphBlock(
    inlines: List<PostInline>,
    selectionBlock: PostSelectionBlock,
    listLayout: ListParagraphLayout? = null,
) {
    val readingColors = readingContentColors()
    val linkStyles = remember(readingColors.linkColor) {
        TextLinkStyles(
            style = SpanStyle(
                color = readingColors.linkColor,
                textDecoration = TextDecoration.Underline,
            ),
        )
    }
    val imageAlt = stringResource(R.string.post_inline_image_alt)
    // #553 — signatures provide LocalIgnoreInlineColors = true so author `[color]` is dropped.
    val ignoreColors =
        LocalIgnoreInlineColors.current || LocalReadingContentColors.current != null
    // State-hygiene audit 2026-07-05 — author `[color]` legibility: dark is detected from the
    // surface luminance so it follows AMOLED and a forced ThemeMode, not just the system flag
    // (same rule as CreatorHighlight). isDark keys the remember so a live theme switch rebuilds
    // the spans; it never changes during media measurements, so the #175 invariance holds.
    val isDark = MaterialTheme.colorScheme.surface.luminance() < DARK_SURFACE_LUMINANCE
    // The AnnotatedString is INVARIANT: inline media carry alternate text and IDs (via MediaCounter),
    // so it is never rebuilt when a measurement lands (#175 stability pivot).
    val (annotated, inlineOffsets) = remember(inlines, linkStyles, imageAlt, ignoreColors, isDark, selectionBlock) {
        val offsets = IntArray(inlines.size)
        val text = buildInlineText(inlines, linkStyles, imageAlt, ignoreColors, isDark, offsets)
        text.withPostSelectionBlock(selectionBlock) to offsets
    }
    val hasMedia = remember(inlines) { hasInlineMedia(inlines) }

    // Plain-text paragraph (the common case): no inline media to size, so render directly with the
    // bodyMedium rhythm and skip the whole #175 machinery — no cache reads, no measurement effect, no
    // BoxWithConstraints/SubcomposeLayout wrapper.
    if (!hasMedia) {
        if (annotated.text.isNotBlank()) {
            Text(
                text = annotated,
                style = listLayout.styleFor(postBodyStyle()),
                color = readingColors.onBody,
                modifier = Modifier.semantics {
                    this[PostRendererBodyColorKey] = readingColors.onBody
                    this[PostRendererLinkColorKey] = readingColors.linkColor
                },
            )
        }
        return
    }

    // #175 adaptive smileys retain their snapshot-observable FIFO memo. #224 inline content
    // now reads the process authority exclusively (v1.6-10); eviction/MIME cannot reopen its slot.
    val sizeCache = LocalIntrinsicMediaSizeCache.current
    val ledger = LocalMediaAttemptLedger.current
    val smileyUrls = remember(inlines) { collectMeasurableSmileyUrls(inlines) }
    val imageUrls = remember(inlines) { collectMeasurableImageUrls(inlines) }
    val smileySizes = smileyUrls.associateWith { sizeCache.get(it)?.size }
    val imageSizes = imageUrls.associateWith { ledger.geometryOf(it)?.size }

    // #416 — a smiley URL with a FRESH FAILURE on record is DEAD (HFR's BBCode engine turns any
    // unknown `:code:` into an <img> that 404s) : its token replaces the sprite as body-sized text.
    // Failures land from two writers — the #175 measurement effect below (perso smileys, PROBE
    // axis) and the render-time error slot of smileyInlineContent (builtins, which are
    // deliberately not measured — PAINTER axis) — so BOTH axes of the #960 ledger are consulted.
    // The reads track the ledger's SnapshotStateMap, so a failure landing recomposes this block ;
    // the AnnotatedString stays invariant (#175 pivot), only the inline-content map and the
    // placeholder box change.
    val allSmileyUrls = remember(inlines) { collectSmileyUrls(inlines) }
    val deadSmileyUrls: Set<String> = allSmileyUrls.filterTo(HashSet()) {
        ledger.hasFreshFailure(it, System.currentTimeMillis())
    }

    // Content probes are owned by each rendered occurrence's plan (including promoted blocks).
    // Perso smileys keep the shared historical measure effect, including the MP disk policy.
    // #813/#960: generations re-key the effect even when refreshed inlines compare equal.
    val platformContext = LocalPlatformContext.current
    val mediaDiskCachePolicy = LocalPostMediaDiskCachePolicy.current
    val mediaGenerations = smileyUrls.map { ledger.generationOf(it) }
    LaunchedEffect(smileyUrls, mediaGenerations, mediaDiskCachePolicy) {
        val loader = SingletonImageLoader.get(platformContext)
        smileyUrls.forEach { url ->
            measureAndCacheIntrinsicMediaSize(
                url = url,
                cache = sizeCache,
                ledger = ledger,
                context = platformContext,
                imageLoader = loader,
                diskCachePolicy = mediaDiskCachePolicy,
                isContentMedia = false,
            )
        }
    }

    // #876/#957 (Lot 1B) — STRUCTURAL topology (frozen contract v1.4 §2) : the paragraph is
    // partitioned by the pure Lot-1A policy ; measured sizes never decide inline/bloc anymore
    // (`shouldPromoteImagesToBlocks` and its threshold are gone, §9). Without a MediaRun the
    // original inlines can share a single text layout.
    val segments = remember(inlines) { partitionParagraph(inlines) }
    val media = ParagraphMedia(smileySizes, imageSizes, deadSmileyUrls)
    if (segments.none { it is ParagraphSegment.MediaRun }) {
        ParagraphProse(inlines, annotated, media, listLayout)
        return
    }
    // §4 — ONE spacing mechanism : 8 dp between a run and its neighbour segment (outer Column),
    // 8 dp between the images of a run (inner Column). Each prose segment rebuilds its own
    // INVARIANT AnnotatedString with the same remember keys as the paragraph-level one (#175).
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        segments.forEach { segment ->
            when (segment) {
                is ParagraphSegment.InlineSegment -> {
                    val sourceStart = inlineOffsets[segment.sourceStart] + segment.trimmedPrefixLength
                    val segmentAnnotated = remember(
                        segment.inlines, linkStyles, imageAlt, ignoreColors, isDark, selectionBlock,
                        annotated, sourceStart,
                    ) {
                        buildInlineText(segment.inlines, linkStyles, imageAlt, ignoreColors, isDark)
                            .withPostSelectionBlock(selectionBlock, annotated.postBodyOffset(sourceStart))
                            .withSourceLinks(annotated, sourceStart)
                    }
                    if (segmentAnnotated.text.isNotBlank() || hasInlineMedia(segment.inlines)) {
                        val layout = listLayout?.copy(
                            joinedAbove = listLayout.joinedAbove && segment === segments.first(),
                            joinedBelow = listLayout.joinedBelow && segment === segments.last(),
                        )
                        ParagraphProse(segment.inlines, segmentAnnotated, media, layout)
                    }
                }

                is ParagraphSegment.MediaRun -> Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    segment.images.forEach { runImage ->
                        BlockImage(
                            url = runImage.image.url,
                            description = runImage.image.description,
                            linkUrl = runImage.linkUrl,
                            selectionBlock = selectionBlock,
                        )
                    }
                }
            }
        }
    }
}

/**
 * PerLine gives tall placeholders room to grow. [withLineMetricRuns] confines that growth to their line.
 *
 * Bottom keeps all the extra leading above the glyphs, where a TextBottom placeholder can use it: a 20 sp
 * sprite then fits a 20 sp line. The default Proportional would leave a share of it below the placeholder,
 * shifting the lines around it. Trim.Both makes both alignments identical for the text itself.
 */
internal val InlineMediaLineHeightStyle = LineHeightStyle.Default.copy(
    alignment = LineHeightStyle.Alignment.Bottom,
    mode = LineHeightStyle.Mode.PerLine,
)

// A 1280 dp landscape tablet leaves 1260 dp in compact full-width cards. At S (12.6 sp, 1x),
// even repeated "i " fits about 380 characters per line in Roboto. This is a prose budget:
// wider windows and strings of narrow punctuation can exceed it.
private const val LINE_METRIC_WINDOW = 400

// Only appendInlineContent marks actual placeholders. Post selection also tags text-only smileys.
private const val INLINE_CONTENT_TAG = "androidx.compose.foundation.text.inlineContent"

/**
 * #1830 — StaticLayout reuses the FontMetricsInt mutated by PerLine across soft wraps in one
 * style run. A second line can inherit the first line's trim or a previous placeholder's height.
 * Body letter spacing creates a MetricAffectingSpan without changing the text or its appearance.
 * Only the first wrap after either change needs a fresh run. Hard breaks already reset the metrics.
 *
 * Use the text layout's [locale] for break opportunities. Keep each placeholder atomic even when
 * its alternative text contains spaces, and restart the window at its end to avoid duplicate spans.
 *
 * Known gap: a word wider than the line, glued to a tall placeholder, offers no break to split its run.
 * Its second line then inherits the placeholder's height. Fixing it would need a second text layout.
 */
internal fun AnnotatedString.withLineMetricRuns(letterSpacing: TextUnit, locale: Locale): AnnotatedString {
    val media = getStringAnnotations(INLINE_CONTENT_TAG, 0, length)
    if (media.isEmpty()) return this

    val source = this
    val style = SpanStyle(letterSpacing = letterSpacing)
    val breaks = BreakIterator.getLineInstance(locale).apply { setText(source.text) }
    return buildAnnotatedString {
        fun addWindow(from: Int, until: Int) {
            val limit = minOf(from + LINE_METRIC_WINDOW, until)
            // Bounded: every media opens a window, and a post can hold dozens of them.
            val newline = (from until limit).firstOrNull { source[it] == '\n' }
            val stop = when (newline) {
                null -> limit
                from -> from
                // Left out of its word's run, a newline is measured alone, with a fallback font's metrics.
                else -> newline + 1
            }
            fun nextEnd(start: Int) = if (start < stop) minOf(breaks.following(start), until) else BreakIterator.DONE

            var start = from
            var end = nextEnd(start)
            while (end in start + 1..stop) {
                addStyle(style, start, end)
                start = end
                end = nextEnd(start)
            }
        }

        var from = 0
        for (placeholder in media.sortedBy { it.start }) {
            addWindow(from, placeholder.start)
            from = placeholder.end
        }
        addWindow(from, source.length)
        // Compose applies letter spacing in annotation order after font sizes. Author styles must win.
        append(source)
    }
}

private data class ParagraphMedia(
    val smileySizes: Map<String, IntSize?>,
    val imageSizes: Map<String, IntSize?>,
    val deadSmileyUrls: Set<String>,
)

/** #957 — keep selection in [PostRenderer] so prose segments separated by media share one selection. */
@Composable
private fun ParagraphProse(
    inlines: List<PostInline>,
    annotated: AnnotatedString,
    media: ParagraphMedia,
    listLayout: ListParagraphLayout?,
) {
    val (smileySizes, imageSizes, deadSmileyUrls) = media
    val readingColors = readingContentColors()
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // #175 (smileys) + #224 (inline images) — RF1's `img { max-width: 90% }` relative cap, read
        // from the container width here (the only place it's known; it shrinks with quote depth).
        // `maxWidth` is dp but the media placeholders are sized in sp, so convert to the sp-equivalent
        // (Dp.toSp() divides by fontScale): without this, at fontScale > 1 a `0.9 × maxWidth` sp cap
        // renders ~fontScale× wider than the container and overflows a narrow quote (Codex review #246).
        val density = LocalDensity.current
        val available = with(density) {
            val indent = listLayout?.indent
            if (indent == null) maxWidth else (constraints.maxWidth - bulletInsetPx(indent)).coerceAtLeast(1).toDp()
        }
        val maxMediaWidthSp = with(density) {
            val cap = (available.toSp().value * SMILEY_RELATIVE_MAX_WIDTH_FRACTION).roundToInt()
            if (listLayout?.indent == null) cap else cap.coerceAtLeast(1)
        }
        // #959 (§3) + #991 — the CONTENT-IMAGE caps, in PHYSICAL px (the sizing equation works
        // px-only): fImage × container width, reduced when needed by the inline placeholder padding
        // so the padded inline node still fits the column, and the 200 sp inline height cap at the
        // current density × fontScale. Converted once here — the only place density is known.
        val postImageMaxWidth = LocalPostImageMaxWidth.current
        val imageConstraints = with(density) { inlineMediaConstraints(available.toPx(), postImageMaxWidth) }
        val maxImageWidthPx = imageConstraints.maxWidthPx
        val maxImageHeightPx = imageConstraints.maxHeightPx
        val inlineContent = remember(
            inlines, smileySizes, imageSizes, deadSmileyUrls,
            maxMediaWidthSp, maxImageWidthPx, maxImageHeightPx, density,
        ) {
            collectInlineMedia(
                inlines,
                smileyBox = { smiley ->
                    val url = smiley.imageUrl
                    if (url != null && url in deadSmileyUrls) {
                        // #416 — the box must fit the body-sized token BEFORE the placeholder is
                        // laid out, otherwise the text is clipped to the sprite footprint.
                        PostMediaDisplayPolicy.deadSmileyTokenBox(smiley.kind.token(), maxMediaWidthSp)
                    } else {
                        smileyDisplayBox(smiley, smileySizes, maxMediaWidthSp)
                    }
                },
                imageBox = { image ->
                    imageDisplayBox(
                        image, imageSizes, maxMediaWidthSp,
                        maxImageWidthPx, maxImageHeightPx, density, INLINE_IMAGE_HORIZONTAL_PADDING * 2,
                    )
                },
                deadSmileyUrls = deadSmileyUrls,
            )
        }
        val body = postBodyStyle()
        // The prose around a promoted image can hold no inline media: it then renders like any plain paragraph.
        val hasInlineContent = inlineContent.isNotEmpty()
        val locale = LocalLocale.current.platformLocale
        val text = remember(annotated, hasInlineContent, body.letterSpacing, locale) {
            if (hasInlineContent) annotated.withLineMetricRuns(body.letterSpacing, locale) else annotated
        }
        val style = if (hasInlineContent) body.copy(lineHeightStyle = InlineMediaLineHeightStyle) else body
        Text(
            text = text,
            inlineContent = inlineContent,
            style = listLayout.styleFor(style),
            color = readingColors.onBody,
            modifier = Modifier.semantics {
                this[PostRendererBodyColorKey] = readingColors.onBody
                this[PostRendererLinkColorKey] = readingColors.linkColor
            },
        )
    }
}

// ReturnCount: the guard chain (blocked author first, then the folds) IS the dispatch.
@Suppress("ReturnCount")
@Composable
private fun QuoteBlock(
    block: PostBlock.Quote,
    quoteDepth: Int,
    onGoToCitedPost: ((page: Int, numreponse: Int) -> Unit)? = null,
) {
    // #785 — the blacklist applies INSIDE quotes too: a citation whose author is black-listed is
    // masked like that author's own posts are. This branch runs BEFORE the depth/length folds so a
    // blocked quote can never leak through an expanded render; the QuoteBlock recursion covers
    // nested citations natively, and the local's empty default keeps every non-topic surface
    // (editor preview, MP threads, signatures) unchanged.
    if (isBlockedQuoteAuthor(block.author, LocalBlockedQuoteAuthors.current)) {
        BlockedQuoteBlock(block, quoteDepth, onGoToCitedPost)
        return
    }
    if (isCollapsedQuoteDepth(quoteDepth)) {
        CollapsedQuoteBlock(block, quoteDepth, onGoToCitedPost)
        return
    }
    // #332 — the long-quote fold is gated on the user preference (default ON = historical fold).
    // When OFF we skip FoldableQuoteBlock entirely and fall through to the normal expanded render,
    // exactly as if the quote were not "long". The depth fold above is unaffected.
    if (LocalFoldLongQuotes.current && isLongQuote(block, quoteDepth)) {
        FoldableQuoteBlock(block, quoteDepth, onGoToCitedPost)
        return
    }
    QuoteFrame(author = block.author, quoteDepth = quoteDepth, isBareQuote = isBareQuote(block)) {
        QuoteHeader(block, onGoToCitedPost)
        PostBlocksRenderer(
            blocks = block.content.blocks,
            quoteDepth = quoteDepth + 1,
            onGoToCitedPost = onGoToCitedPost,
        )
    }
}

/**
 * #252 — the "Citation de X" / "Citation" header shown above every framed quote so the block always
 * reads as a quotation, not a stray indented paragraph. A bare quote (no author) falls back to the
 * generic "Citation" label. Extracted so the expanded, depth-collapsed and long-fold variants share
 * one source of truth for the header text.
 *
 * #699 — when the quote carries its source coordinates (`page` + `numreponse`, parsed from the
 * citation href) AND the surface wired [onGoToCitedPost], the header becomes the « go to the cited
 * post » affordance: primary tint + tap. Quotes whose href HFR served in the dynamic `forum2.php`
 * form (coordinates unparsed, cf. PostContentParser) keep the inert neutral header — no invented
 * fallback target.
 */
@Composable
private fun QuoteHeader(
    block: PostBlock.Quote,
    onGoToCitedPost: ((page: Int, numreponse: Int) -> Unit)? = null,
) = DisableSelection {
    val readingColors = readingContentColors()
    val page = block.page
    val numreponse = block.numreponse
    val text = block.author
        ?.let { stringResource(R.string.post_quote_author, it) }
        ?: stringResource(R.string.post_quote_bare)
    if (onGoToCitedPost != null && page != null && numreponse != null) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = readingColors.linkColor,
            modifier = Modifier.postControlClickable(
                tapState = rememberPostControlTapState(),
                onClickLabel = stringResource(R.string.post_quote_go_to),
            ) { onGoToCitedPost(page, numreponse) },
        )
    } else {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = readingColors.onBodyVariant,
        )
    }
}

/**
 * Issue #332 — a "long" top-level citation (`isLongQuote`) folds by default, dépliable au clic puis
 * repliable. Since #784 the folded state is a bounded PREVIEW ([LongQuotePreview]: the first
 * ~[LONG_QUOTE_PREVIEW_LINES] lines, clipped, with a bottom fade) instead of a bare header line, so
 * the reader gets enough context to decide whether to unfold. Reuses [QuoteFrame] so the accent
 * bar, surface and bare-quote palette stay identical to a normal quote. Unlike
 * [CollapsedQuoteBlock] (issue #3 depth fold, which resets depth to 0 on reveal) this fold keeps the
 * real [quoteDepth] when expanded so a long quote that also nests deeply still hits the depth rule.
 *
 * Gesture contract (#784, Codex framing): the FRAME — preview body, fade, « Déplier »/« Replier »
 * label — toggles the fold, with its own a11y `onClickLabel`; the HEADER keeps its distinct #699
 * « go to the cited post » tap (its clickable consumes the event before the frame's). Inline links
 * inside the preview keep consuming their own taps, like everywhere else in the renderer.
 */
@Composable
private fun FoldableQuoteBlock(
    block: PostBlock.Quote,
    quoteDepth: Int,
    onGoToCitedPost: ((page: Int, numreponse: Int) -> Unit)? = null,
) {
    val (expanded, toggle) = postFold(block, "long")
    val readingColors = readingContentColors()
    QuoteFrame(
        author = block.author,
        quoteDepth = quoteDepth,
        isBareQuote = isBareQuote(block),
        modifier = Modifier.postControlClickable(
            tapState = rememberPostControlTapState(),
            onClickLabel = stringResource(
                if (expanded) R.string.post_quote_collapse_label else R.string.post_quote_expand_label,
            ),
            onClick = toggle,
        ),
    ) { containerColor ->
        Row(
            modifier = Modifier.postControlLabelHitTarget(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // #699 — the header keeps its own go-to-cited-post tap INSIDE the frame's fold toggle:
            // its clickable consumes the tap, the rest of the frame still folds/unfolds.
            QuoteHeader(block, onGoToCitedPost)
            DisableSelection {
                Text(
                    text = if (expanded) {
                        stringResource(R.string.post_quote_collapse)
                    } else {
                        stringResource(R.string.post_quote_expand)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = readingColors.linkColor,
                )
            }
        }
        if (expanded) {
            PostBlocksRenderer(
                blocks = block.content.blocks,
                quoteDepth = quoteDepth + 1,
                onGoToCitedPost = onGoToCitedPost,
            )
        } else {
            LongQuotePreview(
                block = block,
                quoteDepth = quoteDepth,
                onGoToCitedPost = onGoToCitedPost,
                fadeColor = containerColor,
            )
        }
    }
}

/** #784 — height of the bottom fade hinting at the clipped remainder of a folded preview. */
private val LONG_QUOTE_FADE_HEIGHT: Dp = 28.dp

/**
 * #784 — bounded, clipped preview of a folded long quote: the normal [PostBlocksRenderer] inside a
 * `heightIn(max = ~5 bodyMedium lines)` + `clipToBounds` container, with a bottom fade towards the
 * frame's own container colour hinting at the hidden remainder.
 *
 * STRICTLY a container: no AnnotatedString is ever rebuilt to measure or truncate the text (the
 * #175 invariance pivot — the paragraphs inside are byte-identical to the expanded render), and no
 * intrinsic measurement is asked of the subtree (`SubcomposeAsyncImage` crashes under
 * `IntrinsicSize`, cf. the [QuoteFrame] history note). The fade is skipped when the content
 * actually fits under the cap ([isLongQuotePreviewClipped]) so a char-count-long but visually
 * short quote is not painted with a misleading « more below » scrim.
 */
@Composable
private fun LongQuotePreview(
    block: PostBlock.Quote,
    quoteDepth: Int,
    onGoToCitedPost: ((page: Int, numreponse: Int) -> Unit)?,
    fadeColor: Color,
) {
    val bodyLineHeight = MaterialTheme.typography.bodyMedium.lineHeight
    val density = LocalDensity.current
    val maxHeight = density.longQuotePreviewMaxHeight(
        bodyLineHeightSp = if (bodyLineHeight.isSp) bodyLineHeight.value else 0f,
        spacing = LocalPostLineSpacing.current,
    )
    val maxHeightPx = with(density) { maxHeight.toPx() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .clipToBounds()
            .testTag(LONG_QUOTE_PREVIEW_TAG)
            .semantics { this[LongQuotePreviewFadeColorKey] = fadeColor }
            .drawWithContent {
                drawContent()
                if (isLongQuotePreviewClipped(contentHeightPx = size.height, maxHeightPx = maxHeightPx)) {
                    val fadeHeightPx = LONG_QUOTE_FADE_HEIGHT.toPx()
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, fadeColor),
                            startY = size.height - fadeHeightPx,
                            endY = size.height,
                        ),
                        topLeft = Offset(0f, size.height - fadeHeightPx),
                        size = Size(size.width, fadeHeightPx),
                    )
                }
            },
    ) {
        // The layout clips the preview, but its Text nodes still hold their full contents.
        DisableSelection {
            PostBlocksRenderer(
                blocks = block.content.blocks,
                quoteDepth = quoteDepth + 1,
                onGoToCitedPost = onGoToCitedPost,
            )
        }
    }
}

/**
 * Issue #202 — quote container with a thick left accent bar so citations are immediately
 * distinguishable from post content even on AMOLED, where `surface` (`#000000`) and
 * `surfaceContainerHighest` (`#1B1616`) are visually indistinguishable. The bar uses the
 * theme `primary` / `tertiary` accent (alternating by depth) so nested quotes keep a
 * subtle hierarchy without redefining `quoteDepth` semantics — the existing N=3 collapse
 * rule still applies above this layer (cf. `isCollapsedQuoteDepth`).
 *
 * Issue #252 — a **bare** `[quote]` (`isBareQuote`, no author) instead gets a neutral `outline`
 * accent so the user's own quoted text reads differently from a sourced HFR citation and from a
 * nested citation. See [quoteAccentRole] for the (pure, tested) role decision.
 *
 * #1297 — the theme adds a thin outline on WHITE light surfaces. Card owns both border and clip,
 * keeping their rounded corners aligned while the existing left accent bar stays in the content.
 */
@Composable
private fun QuoteFrame(
    author: String?,
    quoteDepth: Int,
    isBareQuote: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(containerColor: Color) -> Unit,
) {
    val accent = when (quoteAccentRole(quoteDepth, isBareQuote)) {
        QuoteAccentRole.BARE -> MaterialTheme.colorScheme.outline
        QuoteAccentRole.SOURCED_EVEN -> MaterialTheme.colorScheme.primary
        QuoteAccentRole.SOURCED_ODD -> MaterialTheme.colorScheme.tertiary
    }
    val moderationColors = LocalModerationHighlightColors.current
    val egoQuote = isEgoQuote(author, quoteDepth, LocalEgoQuotePseudo.current)
    val containerColor = when {
        // The structural moderation marker wins over every quote variant, including EgoQuote.
        moderationColors != null -> moderationColors.subSurfaceContainer
        egoQuote -> egoHighlightColors().quoteContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val egoStateDescription = if (egoQuote) {
        stringResource(R.string.post_quote_ego_state_description)
    } else {
        null
    }
    Card(
        modifier = modifier
            .testTag(POST_RENDERER_QUOTE_CONTAINER_TAG)
            .semantics { this[PostRendererContainerColorKey] = containerColor }
            .then(
                if (egoStateDescription != null) {
                    Modifier.semantics { stateDescription = egoStateDescription }
                } else {
                    Modifier
                },
            ),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
        ),
        border = LocalReadingTileOutline.current,
    ) {
        // Quote accent bar (4dp): outline for a bare [quote] (#252), else primary/tertiary
        // alternated by depth (#202). Colour resolved above via quoteAccentRole.
        //
        // History: the original `Row(height = IntrinsicSize.Min) + Box.fillMaxHeight()` crashes
        // on quotes containing `[img]` because `SubcomposeAsyncImage` (used by
        // `PostBlock.Image`) does not support intrinsic measurement — Compose throws
        // `IllegalStateException: "Asking for intrinsic measurements of SubcomposeLayout"`.
        // The round-2 fix swapped to `Box(fillMaxWidth) { accent.matchParentSize() ; Column }`,
        // but `Modifier.matchParentSize()` is documented to size the child to the **full** Box
        // size and Compose may resolve it ahead of `.width(4.dp)` — the accent then risks
        // painting across the entire card instead of staying a thin left border. The Codex
        // rereview on PR #207 flagged this as a real rendering hazard.
        //
        // Final form: draw the 4dp accent directly with `drawBehind` on the content Column.
        // No intrinsic measurement on a SubcomposeLayout subtree, no parent-matching child,
        // and the bar's width is hard-coded in pixels so no ordering of constraints can grow
        // it. The Column reserves `QUOTE_ACCENT_WIDTH + 12.dp` of left padding so the text
        // starts at exactly the same x as the round-1 layout (gutter accent↔text = 12dp).
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        color = accent,
                        topLeft = Offset.Zero,
                        size = Size(
                            width = QUOTE_ACCENT_WIDTH.toPx(),
                            height = this.size.height,
                        ),
                    )
                }
                .padding(start = QUOTE_START_PADDING, top = 12.dp, end = QUOTE_END_PADDING, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = { content(containerColor) },
        )
    }
}

private val QUOTE_ACCENT_WIDTH: Dp = 4.dp
internal val QUOTE_START_PADDING = QUOTE_ACCENT_WIDTH + 12.dp
internal val QUOTE_END_PADDING = 12.dp

internal const val LONG_QUOTE_PREVIEW_TAG = "LongQuotePreview"

/** Internal Compose-test diagnostic; custom semantics keys are ignored by accessibility services. */
internal val LongQuotePreviewFadeColorKey = SemanticsPropertyKey<Color>("LongQuotePreviewFadeColor")

/** Internal visual-role diagnostics; custom semantics are ignored by accessibility services. */
internal val PostRendererContainerColorKey = SemanticsPropertyKey<Color>("PostRendererContainerColor")
internal val PostRendererContentColorKey = SemanticsPropertyKey<Color>("PostRendererContentColor")
internal val PostRendererBodyColorKey = SemanticsPropertyKey<Color>("PostRendererBodyColor")
internal val PostRendererLinkColorKey = SemanticsPropertyKey<Color>("PostRendererLinkColor")

internal const val POST_RENDERER_QUOTE_CONTAINER_TAG = "PostRendererQuoteContainer"
internal const val POST_RENDERER_SPOILER_CONTAINER_TAG = "PostRendererSpoilerContainer"
internal const val POST_RENDERER_MONOSPACE_CONTAINER_TAG = "PostRendererMonospaceContainer"
internal const val POST_RENDERER_BLOCK_IMAGE_ERROR_TAG = "PostRendererBlockImageError"
internal const val POST_RENDERER_INLINE_IMAGE_ERROR_TAG = "PostRendererInlineImageError"

@Composable
private fun CollapsedQuoteBlock(
    block: PostBlock.Quote,
    quoteDepth: Int,
    onGoToCitedPost: ((page: Int, numreponse: Int) -> Unit)? = null,
) {
    // Issue #3 mandates the masked tail beyond N=3 nested quotes stays *collapsible* — the user
    // must be able to ask for the deeper sub-tree on demand. We reset quoteDepth to 0 once
    // revealed so the user gets another N levels before the next collapse, instead of an
    // unbounded recursion that would defeat the depth guard entirely.
    val (revealed, toggle) = postFold(block, "depth")
    val readingColors = readingContentColors()
    QuoteFrame(
        author = block.author,
        quoteDepth = quoteDepth,
        isBareQuote = isBareQuote(block),
        modifier = Modifier.postControlClickable(rememberPostControlTapState(), onClick = toggle),
    ) {
        DisableSelection {
            Row(
                modifier = Modifier.postControlLabelHitTarget(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (revealed) {
                        stringResource(R.string.post_quote_collapsed_revealed)
                    } else {
                        stringResource(R.string.post_quote_collapsed)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = readingColors.onBodyVariant,
                )
                Text(
                    text = if (revealed) {
                        stringResource(R.string.post_quote_hide)
                    } else {
                        stringResource(R.string.post_quote_show)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = readingColors.linkColor,
                )
            }
        }
        if (revealed) {
            // #252 — same "Citation"/"Citation de X" header rule as the expanded QuoteBlock.
            QuoteHeader(block, onGoToCitedPost)
            CompositionLocalProvider(LocalEgoQuotePseudo provides null) {
                PostBlocksRenderer(
                    blocks = block.content.blocks,
                    quoteDepth = 0,
                    onGoToCitedPost = onGoToCitedPost,
                )
            }
        }
    }
}

/**
 * #785 — placeholder for a quote whose author is black-listed, mirroring the [CollapsedQuoteBlock]
 * interaction (one-line label + « Afficher »/« Masquer », the whole frame toggles) and the shared
 * [HiddenPostCard] (the pseudo stays visible, consistent with the post-level mask).
 * The reveal is per-quote, with a separate key from ordinary folds.
 * Unlike [CollapsedQuoteBlock] the reveal keeps the REAL depth (`quoteDepth + 1`, like the expanded
 * render): revealing a blocked quote must not grant extra nesting levels, and a blocked citation
 * nested inside the revealed body stays masked through the recursion.
 */
@Composable
private fun BlockedQuoteBlock(
    block: PostBlock.Quote,
    quoteDepth: Int,
    onGoToCitedPost: ((page: Int, numreponse: Int) -> Unit)? = null,
) {
    val (revealed, toggle) = postFold(block, "blocked")
    val readingColors = readingContentColors()
    QuoteFrame(
        author = block.author,
        quoteDepth = quoteDepth,
        isBareQuote = isBareQuote(block),
        modifier = Modifier.postControlClickable(rememberPostControlTapState(), onClick = toggle),
    ) {
        DisableSelection {
            Row(
                modifier = Modifier.postControlLabelHitTarget(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    // isBlockedQuoteAuthor never matches a null author, so the fallback is defensive.
                    text = stringResource(R.string.post_quote_blocked_author, block.author.orEmpty()),
                    style = MaterialTheme.typography.bodySmall,
                    color = readingColors.onBodyVariant,
                )
                Text(
                    text = if (revealed) {
                        stringResource(R.string.post_quote_hide)
                    } else {
                        stringResource(R.string.post_quote_show)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = readingColors.linkColor,
                )
            }
        }
        if (revealed) {
            // #252/#699 — same header rule as the expanded QuoteBlock (and same jump affordance).
            QuoteHeader(block, onGoToCitedPost)
            PostBlocksRenderer(
                blocks = block.content.blocks,
                quoteDepth = quoteDepth + 1,
                onGoToCitedPost = onGoToCitedPost,
            )
        }
    }
}

@Composable
private fun SpoilerBlock(
    block: PostBlock.Spoiler,
    quoteDepth: Int,
    onGoToCitedPost: ((page: Int, numreponse: Int) -> Unit)? = null,
) {
    val (revealed, toggle) = postFold(block, "spoiler")
    val readingColors = readingContentColors()
    val containerColor = spoilerContainerColor()
    Card(
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
        ),
        modifier = Modifier
            .testTag(POST_RENDERER_SPOILER_CONTAINER_TAG)
            .semantics { this[PostRendererContainerColorKey] = containerColor }
            .postControlClickable(rememberPostControlTapState(), onClick = toggle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DisableSelection {
                Row(
                    modifier = Modifier.postControlLabelHitTarget(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = block.label ?: stringResource(R.string.post_spoiler_default_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = readingColors.onBodyVariant,
                    )
                    Text(
                        text = if (revealed) {
                            stringResource(R.string.post_spoiler_hide)
                        } else {
                            stringResource(R.string.post_spoiler_show)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = readingColors.linkColor,
                    )
                }
            }
            if (revealed) {
                PostBlocksRenderer(
                    blocks = block.content.blocks,
                    quoteDepth = quoteDepth,
                    onGoToCitedPost = onGoToCitedPost,
                )
            }
        }
    }
}

/** Shared by the renderer and the colour preview so a raised dark surface keeps a visible spoiler. */
@Composable
fun spoilerContainerColor(): Color = LocalModerationHighlightColors.current?.subSurfaceContainer
    ?: LocalAdjustableDarkSurface.current?.spoiler
    ?: spoilerContainerColor(MaterialTheme.colorScheme)

internal fun spoilerContainerColor(scheme: ColorScheme, level: Int? = null): Color =
    if (scheme.surface.usesAmoledBase(level)) scheme.surfaceBright else scheme.surfaceContainerLow

/**
 * Centred, bounded block image on its own line. The home of a standalone `PostBlock.Image`, and
 * (#876/#957, contract v1.4 §2) of every [ParagraphSegment.MediaRun] image — the STRUCTURAL
 * topology replaced the former measured promotion (#224 option B, removed in this lot).
 *
 * When [linkUrl] is non-null the image was posted as `[url=…][img]` (the "click to enlarge" pattern):
 * the whole block is tappable and opens that URL (#257), so a linked image gets the block treatment
 * AND keeps its tap-through instead of being kept as a small inline thumbnail.
 *
 * #610/#842 — a MEASURED image renders in a box of EXACTLY its parity display size
 * ([imageDisplaySizePx] §3 v1.6-1: density-bounded upscale, width ≤ fImage × column, height ≤
 * the clamped useful-height cap [rememberBlockImageColdCapDp]), centred. A not-yet-measured
 * image (cold cache / failed measurement) sits in the deterministic §6 COLD slot
 * ([coldBlockSlotDp], since #957 — formerly the legacy [160, 480] dp grow-on-load slot).
 * Bounded either way, so a 4000×3000 RAW screenshot can't blow up the post and destroy the
 * scroll position.
 *
 * #249 — anti-CLS survives the #610 unification: the exact box is computed BEFORE the bitmap arrives
 * (same measured-intrinsic cache as #175/#224), so the shimmer placeholder occupies the loaded
 * image's slot and nothing below moves; the image then `crossfade`s in (Coil native) into the
 * already-sized box. SubcomposeAsyncImage exposes loading/error slots so the user gets visual
 * feedback when an HFR image host (rehost.diberie.com, super-h.fr, …) is offline rather than a
 * silent empty Box. Animations honour the system reduce-motion preference
 * ([rememberAnimationsEnabled]).
 */
// CyclomaticComplexMethod: the §3/§6/§7 sizing states × the §5 interaction gates are all
// contractual branches of ONE render seam — splitting them would scatter the contract.
@Suppress("CyclomaticComplexMethod")
@Composable
private fun BlockImage(
    url: String,
    description: String?,
    selectionBlock: PostSelectionBlock,
    linkUrl: String? = null,
) {
    // E2 — old persisted ASTs may still contain a cc PostBlock.Image. Route it through the
    // inline #256 fast-path before any block geometry, probe or animation gate is composed.
    if (isCcImageUrl(url)) {
        val image = PostInline.InlineImage(url, description)
        ParagraphBlock(listOf(if (linkUrl != null) PostInline.Link(linkUrl, listOf(image)) else image), selectionBlock)
        return
    }
    val uriHandler = LocalUriHandler.current
    val openLabel = stringResource(R.string.post_image_open_link)
    val alt = description?.takeIf(String::isNotBlank) ?: stringResource(R.string.post_inline_image_alt)
    val loadingLabel = stringResource(R.string.post_image_loading)
    val animationsEnabled = rememberAnimationsEnabled()

    val ledger = LocalMediaAttemptLedger.current
    // #249/#610 exact reserved box, #957 cold slot. #973 [AMENDEMENT-v1.5-2] added MIME metadata;
    // v1.6-10 reads dimensions from the ledger only. MIME never participates in sizing.
    // #813/#960 retry parity with inline content now lives in rememberContentMediaPlan.
    val measured = ledger.geometryOf(url)?.size
    val platformContext = LocalPlatformContext.current
    val mediaDiskCachePolicy = LocalPostMediaDiskCachePolicy.current

    // #842 — the block height cap is recalibrated for mobile (relative to the viewport), read here
    // where the screen height is known; #610's flat 200 dp squeezed square/portrait photos to ~48 %
    // width on phones (the width cap ≈ 90 % never got a chance to bind).
    // §3 [v1.5-5, v1.6-15] — measured and cold paths share
    // min(usefulHeight, max(400 dp, 0.70 × usefulHeight)); bars coming and going do not move it (#1412).
    // Keep the cap fractional until the final layout sizing (E9).
    val capBlocDp = rememberBlockImageColdCapDp()
    val blockDensity = LocalDensity.current
    // §3 v1.6-1 — the first measured box already uses the content ceiling. The cold slot
    // below is unchanged; neither MIME nor a wrapping link can trigger a second correction.
    val postImageMaxWidth = LocalPostImageMaxWidth.current
    val imageCornerShape = cornerShapeFor(LocalPostImageCorners.current)
    // contentAlignment centres the (usually narrower-than-column, #610) exact box on its own line —
    // the same visual centring the pre-#610 full-width Fit letterboxing produced.
    BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // #959 (§3) — the measured box is the PHYSICAL-pixel equation (imageDisplaySizePx: single
        // scale, height derived from the rounded width, density-bounded upscale), caps converted to px
        // here and the result converted back to dp at this Compose boundary; anti-CLS: it is also
        // the reserved loading slot. Cold falls back to the deterministic §6 slot below.
        val mediaConstraints = with(blockDensity) {
            blockMediaConstraints(maxWidth.toPx(), postImageMaxWidth, capBlocDp)
        }
        val displayPx = measured?.let {
            imageDisplaySizePx(
                it, mediaConstraints.maxWidthPx, mediaConstraints.maxHeightPx, mediaConstraints.contentCeiling,
            )
        }
        val plan = rememberContentMediaPlan(url, mediaConstraints)
        val sizeModifier = if (displayPx != null) {
            with(blockDensity) { Modifier.size(displayPx.width.toDp(), displayPx.height.toDp()) }
        } else {
            // §6 COLD slot (v1.4, [AMENDEMENT-Lot0-3]) : deterministic box before any dimension is
            // known — width fImage × available, height min(capBloc, max(160 dp, 0,75 × width)).
            val (coldWidth, coldHeight) = coldBlockSlotDp(maxWidth.value, capBlocDp, postImageMaxWidth)
            Modifier.size(coldWidth.dp, coldHeight.dp)
        }
        // #831/#958/#182 — contextual image menu on long-press + block-image tap, BOTH gated by the
        // host capability below. An unlinked eligible block opens the viewer; a linked block opens
        // it when its target is image-like, otherwise it keeps the historical browser tap. Tap and
        // long-press share ONE combinedClickable. When the surface provides no actions (editor
        // preview, signatures
        // and any host omitting the callback: default null) the image is TOTALLY inert — even when
        // linked — the Lot 2 §5 target. data:/blob:/empty URLs are never menu-eligible.
        // #958 Lot 2 (§5) — the HOST capability (LocalPostImageActions != null) gates ALL image
        // interaction. On a null host (including editor preview and signature) the block image is
        // TOTALLY inert — no tap (even linked), no long-press. Its image composable still exposes
        // the content Role.Image from its non-null contentDescription on both active and inert
        // hosts; only OnClick / OnLongClick discriminate the host's interactive capability.
        // #1279 (v1.5) — viewerRequestFor also governs linked inline taps; §2 rendering stays unchanged.
        // Role.Image + onClickLabel « Ouvrir l'image » ([AMENDEMENT-Lot2-2] : Role.Link
        // does not exist in Compose 1.11.x ; the onClickLabel announces the link-open to TalkBack).
        val host = LocalPostImageActions.current
        val target = PostImageTarget(url = url, description = description, linkUrl = linkUrl)
        val viewerEligible = host != null && viewerRequestFor(
            target = target,
            diskCache = mediaDiskCachePolicy == PostMediaDiskCachePolicy.ENABLED,
        ) != null
        val tapOpensLink = host != null && linkUrl != null && !viewerEligible
        val menuEligible = host != null && isEligiblePostImageUrl(url)
        val optionsLabel = stringResource(R.string.post_image_options_action)
        val interactionModifier = when {
            viewerEligible && menuEligible ->
                Modifier.combinedClickable(
                    role = Role.Image,
                    onClickLabel = openLabel,
                    onLongClickLabel = optionsLabel,
                    onLongClick = { host.onLongPress(target) },
                    onClick = { host.onOpenViewer(target) },
                )

            tapOpensLink && menuEligible ->
                Modifier.combinedClickable(
                    role = Role.Image,
                    onClickLabel = openLabel,
                    onLongClickLabel = optionsLabel,
                    onLongClick = {
                        host.onLongPress(target)
                    },
                ) {
                    runCatching { uriHandler.openUri(linkUrl) }
                }

            tapOpensLink ->
                // Linked image whose own URL is not menu-eligible (e.g. data:) : tap still opens
                // the link, no long-press menu.
                Modifier.clickable(role = Role.Image, onClickLabel = openLabel) {
                    runCatching { uriHandler.openUri(linkUrl) }
                }

            menuEligible -> Modifier.postImageLongPress(
                actions = host,
                target = target,
                haptics = LocalHapticFeedback.current,
                optionsLabel = optionsLabel,
            )

            else -> Modifier
        }
        // #610 — the exact parity box centres via the BoxWithConstraints contentAlignment; no
        // fillMaxWidth here (the pre-#610 full-width shape is gone).
        // #959 (§3 GIF) — block images are always content images (a cc is never promoted, §2
        // cc-marker boundary rule): gate the animation on (measured box, window bounds, RESUMED).
        val gifGate = rememberGifAnimationGate(boxReady = measured != null)
        val containerModifier = sizeModifier
            // Structural test seam (#957 gate) : lets bounds-level tests COUNT the block images of
            // a rendered post — descriptions are often null on HFR `[img]`, so the a11y tree alone
            // cannot enumerate them. testTag is invisible to TalkBack.
            .testTag(BLOCK_IMAGE_TEST_TAG)
            .then(gifGate.modifier)
            .clip(imageCornerShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(interactionModifier)
        // The plan fixes the target once. A G2 geometry deposit changes the box only, never
        // the request; recompositions and MIME enrichment cannot trigger another decode.
        val decodeSize = plan.decodeSize
        val request = remember(plan, platformContext, decodeSize, animationsEnabled, mediaDiskCachePolicy) {
            decodeSize?.let {
                contentImageRequest(platformContext, url, mediaDiskCachePolicy, it, animationsEnabled)
            }
        }
        val attempt = rememberPainterAttempt(
            url, enabled = request != null, requestContext = plan, isContentMedia = true,
        )
        when {
            attempt.failedFresh -> {
                // §6 P3 — error state INSIDE the reserved box (anti-CLS, A11Y-5: contractual
                // wording on the same containing node) + the UNIVERSAL per-URL manual retry
                // (Role.Button « Réessayer » → new generation). Deliberately independent of the
                // §5 host capability: the §5 matrix gates the interactions of a RENDERED image
                // (link tap, long-press menu — none installed here); the slot's single action is
                // the retry, mechanically effective in every host through the ambient ledger.
                val retryLabel = stringResource(R.string.post_image_retry_action)
                Box(
                    modifier = sizeModifier
                        .testTag(BLOCK_IMAGE_TEST_TAG)
                        .clip(imageCornerShape)
                        .background(
                            LocalModerationHighlightColors.current?.subSurfaceContainer
                                ?: MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                        .clickable(role = Role.Button, onClickLabel = retryLabel) {
                            ledger.retryUrl(url)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    ImageBlockError(description)
                }
            }

            attempt.renderPainter && request != null -> key(attempt) {
                SubcomposeAsyncImage(
                    model = request,
                    // A11Y-2 (annexe a11y #876) — the HFR alt when present, otherwise the localized
                    // generic fallback; never null, never the raw URL. The error slot swaps in the
                    // contractual error wording (ImageBlockError) on the same containing node.
                    contentDescription = alt,
                    contentScale = ContentScale.Fit,
                    modifier = containerModifier.semantics {
                        // The custom loading slot has no SubcomposeAsyncImageContent to carry alt/role.
                        if (attempt.loading) {
                            contentDescription = alt
                            role = Role.Image
                            stateDescription = loadingLabel
                        }
                    },
                    loading = { state ->
                        SideEffect { attempt.onState(state) }
                        // Both branches have an exactly-sized box (measured parity #610 OR the §6 cold
                        // slot #957), so the shimmer always fills it — the legacy min→intrinsic
                        // grow-on-load is gone with the min/max slot.
                        ImageShimmer(animated = animationsEnabled, modifier = Modifier.fillMaxSize())
                    },
                    error = { state ->
                        // The settlement recomposes this node onto the failedFresh branch above; this
                        // slot only covers the transient frame in between (same wording). SideEffect:
                        // never write snapshot state during composition.
                        SideEffect { attempt.onState(state) }
                        ImageBlockError(description)
                    },
                    success = { state ->
                        // #959 (§3 GIF) — hand the Animatable behind the result to the gate.
                        SideEffect {
                            gifGate.onState(state)
                            attempt.onState(state)
                        }
                        SubcomposeAsyncImageContent()
                    },
                )
            }

            else ->
                // Grant pending (first frame) or another occurrence's attempt in flight: hold the
                // reserved box with the loading treatment until the ledger settles.
                Box(modifier = containerModifier.semantics {
                    contentDescription = alt
                    role = Role.Image
                    stateDescription = loadingLabel
                }) {
                    ImageShimmer(animated = animationsEnabled, modifier = Modifier.fillMaxSize())
                }
        }
    }
}

@Composable
internal fun ImageBlockError(description: String?) {
    val readingColors = readingContentColors()
    val containerColor = LocalModerationHighlightColors.current?.subSurfaceContainer
        ?: Color.Transparent
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(containerColor)
            .testTag(POST_RENDERER_BLOCK_IMAGE_ERROR_TAG)
            .semantics {
                this[PostRendererContainerColorKey] = containerColor
                this[PostRendererContentColorKey] = readingColors.onBodyVariant
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painter = painterResource(R.drawable.ic_ms_broken_image),
                contentDescription = null,
                tint = readingColors.onBodyVariant,
                modifier = Modifier.size(24.dp),
            )
            DisableSelection {
                Text(
                    text = description?.takeIf(String::isNotBlank)?.let {
                        stringResource(R.string.post_image_error_with_alt, it)
                    } ?: stringResource(R.string.post_image_error),
                    style = MaterialTheme.typography.labelSmall,
                    color = readingColors.onBodyVariant,
                )
            }
        }
    }
}

@Composable
private fun FixedBlock(block: PostBlock.Fixed, selectionBlock: PostSelectionBlock) {
    val readingColors = readingContentColors()
    val annotated = remember(block.text, selectionBlock) {
        AnnotatedString(block.text).withPostSelectionBlock(selectionBlock)
    }
    // [fixed] = column-aligned ASCII art/tables → keep no-wrap + horizontal scroll (#244).
    MonospaceContainer(scrollHorizontally = true) {
        Text(
            text = annotated,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            color = readingColors.onBody,
            softWrap = false,
        )
    }
}

@Composable
private fun CodeBlockBlock(block: PostBlock.CodeBlock, selectionBlock: PostSelectionBlock) {
    val readingColors = readingContentColors()
    val annotated = remember(block.text, selectionBlock) {
        AnnotatedString(block.text).withPostSelectionBlock(selectionBlock)
    }
    // [code] = often prose / long pasted lines → WRAP within the card width so it stays readable on
    // mobile (#244, dogfood). No horizontal scroll. A left line-number gutter (like HFR's web render)
    // makes the wrap unambiguous: one number per LOGICAL line, wrapped continuations stay unnumbered.
    MonospaceContainer(scrollHorizontally = false) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            block.language?.let { lang ->
                DisableSelection {
                    Text(
                        text = lang,
                        style = MaterialTheme.typography.labelSmall,
                        color = readingColors.onBodyVariant,
                    )
                }
            }
            CodeWithLineNumbers(
                code = annotated,
                codeStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                codeColor = readingColors.onBody,
                gutterColor = readingColors.onBodyVariant,
                dividerColor = MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
}

/** Gap between the right edge of the line-number gutter and the start of the code text. */
private val CodeGutterGap = 8.dp

/**
 * Renders `[code]` with a left line-number gutter that stays aligned when long lines soft-wrap.
 *
 * The whole block is a SINGLE soft-wrapping [Text] (so selection/copy stay contiguous and the
 * composable count is O(1) regardless of line count). Numbers are PAINTED in [Modifier.drawBehind] —
 * never part of the text content — by mapping each LOGICAL line's start offset to its first visual
 * line via [TextLayoutResult.getLineForOffset] then [TextLayoutResult.getLineTop]. A wrapped
 * continuation visual line is never visited, so it gets no number: that is what lets the reader tell
 * a soft-wrap apart from a real newline.
 *
 * The gutter width comes from the digit count of the line total (monospace ⇒ fixed advance), so
 * numbers are right-aligned and the code column never shifts. [layout] is read only in the draw phase
 * to avoid a recomposition loop.
 */
@Composable
private fun CodeWithLineNumbers(
    code: AnnotatedString,
    codeStyle: TextStyle,
    codeColor: Color,
    gutterColor: Color,
    dividerColor: Color,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val gutterStyle = remember(codeStyle, gutterColor) { codeStyle.copy(color = gutterColor) }

    // Start offset of each LOGICAL line, computed from the raw source before layout.
    val lineStartOffsets = remember(code) {
        buildList {
            add(0)
            code.forEachIndexed { index, char -> if (char == '\n') add(index + 1) }
            if (code.endsWith("\n")) removeAt(lastIndex)
        }
    }

    val digitCount = lineStartOffsets.size.toString().length
    val digitAdvancePx = remember(gutterStyle, density) { measurer.measure("0", gutterStyle).size.width }
    val gutterTextWidthPx = digitCount * digitAdvancePx
    val gapPx = with(density) { CodeGutterGap.toPx() }
    val gutterWidthDp = with(density) { (gutterTextWidthPx + gapPx).toDp() }

    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    // Code is LTR by nature; force it so the painted gutter (absolute-left coords) and the Text's
    // `start` padding agree under RTL locales (Codex review on the #244 PR) — otherwise `start` flips
    // to the right while the gutter stays on the left and overlaps the code.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val result = layout ?: return@drawBehind
                    val dividerX = gutterTextWidthPx + gapPx / 2f
                    drawLine(
                        color = dividerColor,
                        start = Offset(dividerX, 0f),
                        end = Offset(dividerX, size.height),
                    )
                    lineStartOffsets.forEachIndexed { index, offset ->
                        val visualLine = result.getLineForOffset(offset).coerceIn(0, result.lineCount - 1)
                        val label = (index + 1).toString()
                        val x = (gutterTextWidthPx - label.length * digitAdvancePx).toFloat()
                        drawText(
                            textMeasurer = measurer,
                            text = label,
                            topLeft = Offset(x, result.getLineTop(visualLine)),
                            style = gutterStyle,
                        )
                    }
                },
        ) {
            Text(
                text = code,
                style = codeStyle,
                color = codeColor,
                softWrap = true,
                onTextLayout = { layout = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = gutterWidthDp),
            )
        }
    }
}

/**
 * Wraps a `[fixed]` / `[code]` body in a tinted monospace card. [scrollHorizontally] picks the
 * overflow behaviour per block kind (#244) :
 *
 * - **`true` (`[fixed]`)** : long lines OVERFLOW horizontally (children opt out of soft wrap, the
 *   inner [Column] scrolls). `[fixed]` is column-aligned ASCII art / tables, so wrapping would
 *   mangle the alignment — horizontal scroll preserves it.
 * - **`false` (`[code]`)** : the body WRAPS within the card width. HFR `[code]` is most often prose
 *   or long pasted lines (e.g. articles), where a single horizontally-scrolling line is unreadable
 *   on mobile (the original dogfood bug — RF1's WebView wraps it). The inner [Column] fills the
 *   width so the soft-wrapping monospace [Text] flows.
 *
 * Modifier order (scroll mode): the **outer** [Card] carries [Modifier.fillMaxWidth] so the card
 * spans the parent; the **inner** [Column] must NOT carry [Modifier.fillMaxWidth] before
 * [Modifier.horizontalScroll] (that would clamp the children's measured width to the card's width
 * and turn the scroll into a no-op). [Modifier.padding] sits before the scroll so the inset stays
 * fixed and the children scroll inside it.
 */
@Composable
private fun MonospaceContainer(scrollHorizontally: Boolean, content: @Composable () -> Unit) {
    val containerColor = LocalModerationHighlightColors.current?.subSurfaceContainer
        ?: MaterialTheme.colorScheme.surfaceContainerHighest
    Card(
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(POST_RENDERER_MONOSPACE_CONTAINER_TAG)
            .semantics { this[PostRendererContainerColorKey] = containerColor },
    ) {
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .padding(12.dp)
                .let { base ->
                    if (scrollHorizontally) {
                        base.reserveHorizontalScroll(scrollState).horizontalScroll(scrollState)
                    } else {
                        base.fillMaxWidth()
                    }
                },
        ) {
            content()
        }
    }
}

@Suppress("LongParameterList") // The optional offset table is populated by the same text walk.
internal fun buildInlineText(
    inlines: List<PostInline>,
    linkStyles: TextLinkStyles,
    imageAlt: String,
    // #553 — when true, the author's inline `[color]` styling is dropped (used for signatures, whose
    // web-tuned colours read as garish/illegible on the app theme). Text falls back to the caller's
    // colour. Default false: post bodies keep author colours.
    ignoreColors: Boolean = false,
    // State-hygiene audit 2026-07-05 — when true, author `[color]` values are clamped for
    // legibility on a dark surface via [ensureReadableColor] (and symmetrically on light).
    // Default false: existing callers/tests keep the light-theme behaviour.
    isDark: Boolean = false,
    sourceInlineOffsets: IntArray? = null,
): AnnotatedString = buildAnnotatedString {
    val media = MediaCounter(trackSourceLinks = sourceInlineOffsets != null)
    inlines.forEachIndexed { index, inline ->
        sourceInlineOffsets?.set(index, length)
        appendInline(inline, linkStyles, media, imageAlt, ignoreColors, isDark)
    }
}

@Suppress("LongParameterList") // Recursive walker — every param is the same threaded context.
private fun AnnotatedString.Builder.appendInlines(
    inlines: List<PostInline>,
    linkStyles: TextLinkStyles,
    media: MediaCounter,
    imageAlt: String,
    ignoreColors: Boolean,
    isDark: Boolean,
) {
    inlines.forEach { inline -> appendInline(inline, linkStyles, media, imageAlt, ignoreColors, isDark) }
}

// LongParameterList: recursive walker — every param is the same threaded context.
@Suppress("CyclomaticComplexMethod", "LongParameterList")
private fun AnnotatedString.Builder.appendInline(
    inline: PostInline,
    linkStyles: TextLinkStyles,
    media: MediaCounter,
    imageAlt: String,
    ignoreColors: Boolean,
    isDark: Boolean,
) {
    when (inline) {
        is PostInline.Text -> append(inline.value)
        PostInline.LineBreak -> append('\n')
        is PostInline.Strong -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
            appendInlines(inline.children, linkStyles, media, imageAlt, ignoreColors, isDark)
        }

        is PostInline.Emphasis -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
            appendInlines(inline.children, linkStyles, media, imageAlt, ignoreColors, isDark)
        }

        is PostInline.Underline -> withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) {
            appendInlines(inline.children, linkStyles, media, imageAlt, ignoreColors, isDark)
        }

        is PostInline.Strike -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
            appendInlines(inline.children, linkStyles, media, imageAlt, ignoreColors, isDark)
        }

        // #553 — drop the author colour when asked (signatures): render the children plain so they
        // inherit the caller's neutral colour instead of the web-tuned, often-illegible author hue.
        // Otherwise the colour is kept but clamped for legibility on the current theme
        // (state-hygiene audit 2026-07-05): a web-tuned navy is unreadable on a dark surface.
        is PostInline.Color -> if (ignoreColors) {
            appendInlines(inline.children, linkStyles, media, imageAlt, ignoreColors, isDark)
        } else {
            withStyle(SpanStyle(color = ensureReadableColor(parseColor(inline.colorHex), isDark))) {
                appendInlines(inline.children, linkStyles, media, imageAlt, ignoreColors, isDark)
            }
        }

        // #958 Lot 2 (§5/G3) — a link whose subtree carries a CONTENT image is SPLIT: the image
        // placeholder leaves the LinkAnnotation (its interaction moves to the image node, see
        // imageInlineContent), while text, smileys and cc-images (#256) stay under lazily-opened
        // link ranges (never an empty one). A link without content image keeps today's single
        // range — text links and the #256 fast-path are structurally untouched.
        is PostInline.Link -> withSourceLink(inline, media) {
            if (containsContentImage(inline.children)) {
                val run = LinkRunState(inline.url, linkStyles)
                appendLinkedInlinesSplit(
                    inline.children, run, emptyList(), linkStyles, media, imageAlt, ignoreColors, isDark,
                )
                run.closeIfOpen(this)
            } else {
                withLink(LinkAnnotation.Url(inline.url, linkStyles)) {
                    appendInlines(inline.children, linkStyles, media, imageAlt, ignoreColors, isDark)
                }
            }
        }

        is PostInline.InlineImage -> appendPostInlineImage(media.nextImage(), inline.description ?: imageAlt)
        is PostInline.Smiley -> {
            val token = inline.kind.token()
            appendPostSmiley(id = inline.imageUrl?.let { media.nextSmiley() }, token = token)
        }
    }
}

private inline fun AnnotatedString.Builder.withSourceLink(
    link: PostInline.Link,
    media: MediaCounter,
    appendLabel: () -> Unit,
) {
    val ordinal = media.nextSourceLink()
    val start = length
    appendLabel()
    if (ordinal != null && start < length) {
        // The excerpt writer preserves text, line breaks and smiley tokens verbatim.
        val verbatimLabel = link.children.all {
            it is PostInline.Text || it is PostInline.LineBreak || it is PostInline.Smiley
        }
        addPostSelectionLink(PostSelectionLink(ordinal, start, length, verbatimLabel, link.url))
    }
}

/**
 * #958 Lot 2 (§5) — true when the subtree carries at least one CONTENT image (an
 * [PostInline.InlineImage] without the #256 cc marker). Decides whether a [PostInline.Link]
 * needs the LinkAnnotation split.
 */
private fun containsContentImage(inlines: List<PostInline>): Boolean = inlines.any { inline ->
    when (inline) {
        is PostInline.InlineImage -> !isCcImageUrl(inline.url)
        is PostInline.Strong -> containsContentImage(inline.children)
        is PostInline.Emphasis -> containsContentImage(inline.children)
        is PostInline.Underline -> containsContentImage(inline.children)
        is PostInline.Strike -> containsContentImage(inline.children)
        is PostInline.Color -> containsContentImage(inline.children)
        is PostInline.Link -> containsContentImage(inline.children)
        else -> false
    }
}

/**
 * Lazily-opened LinkAnnotation range over the split traversal ([appendLinkedInlinesSplit]):
 * opened at the first link-carried leaf, closed before a content image — adjacent images or
 * images at the link edges thus never leave an EMPTY link range behind. The open/close always
 * happens with a balanced style stack ([withStyles] wraps each leaf), so pop(openIndex) never
 * cuts a style range.
 */
private class LinkRunState(private val url: String, private val styles: TextLinkStyles) {
    private var openIndex = -1

    fun ensureOpen(builder: AnnotatedString.Builder) {
        if (openIndex < 0) openIndex = builder.pushLink(LinkAnnotation.Url(url, styles))
    }

    fun closeIfOpen(builder: AnnotatedString.Builder) {
        if (openIndex >= 0) {
            builder.pop(openIndex)
            openIndex = -1
        }
    }
}

// LongParameterList: recursive walker — the same threaded context as appendInline, plus the run.
@Suppress("LongParameterList")
private fun AnnotatedString.Builder.appendLinkedInlinesSplit(
    inlines: List<PostInline>,
    run: LinkRunState,
    spanStyles: List<SpanStyle>,
    linkStyles: TextLinkStyles,
    media: MediaCounter,
    imageAlt: String,
    ignoreColors: Boolean,
    isDark: Boolean,
) {
    inlines.forEach { inline ->
        when (inline) {
            // The content image leaves the link range; the generic walker appends its placeholder
            // (single append path = MediaCounter symmetry). cc-images are link-carried (#256).
            is PostInline.InlineImage -> if (isCcImageUrl(inline.url)) {
                carryUnderLink(inline, run, spanStyles, linkStyles, media, imageAlt, ignoreColors, isDark)
            } else {
                run.closeIfOpen(this)
                appendInline(inline, linkStyles, media, imageAlt, ignoreColors, isDark)
            }

            // A nested [url] (not produced by the parser — defensive): seal the outer run and let
            // the generic path decide again under the INNER url.
            is PostInline.Link -> {
                run.closeIfOpen(this)
                appendInline(inline, linkStyles, media, imageAlt, ignoreColors, isDark)
            }

            is PostInline.Strong -> splitOrCarryContainer(
                inline, inline.children, SpanStyle(fontWeight = FontWeight.Bold),
                run, spanStyles, linkStyles, media, imageAlt, ignoreColors, isDark,
            )

            is PostInline.Emphasis -> splitOrCarryContainer(
                inline, inline.children, SpanStyle(fontStyle = FontStyle.Italic),
                run, spanStyles, linkStyles, media, imageAlt, ignoreColors, isDark,
            )

            is PostInline.Underline -> splitOrCarryContainer(
                inline, inline.children, SpanStyle(textDecoration = TextDecoration.Underline),
                run, spanStyles, linkStyles, media, imageAlt, ignoreColors, isDark,
            )

            is PostInline.Strike -> splitOrCarryContainer(
                inline, inline.children, SpanStyle(textDecoration = TextDecoration.LineThrough),
                run, spanStyles, linkStyles, media, imageAlt, ignoreColors, isDark,
            )

            // Mirrors the #553/#(state-hygiene) colour handling of appendInline: dropped when
            // ignored, otherwise clamped for legibility on the current theme.
            is PostInline.Color -> splitOrCarryContainer(
                inline, inline.children,
                if (ignoreColors) null else SpanStyle(color = ensureReadableColor(parseColor(inline.colorHex), isDark)),
                run, spanStyles, linkStyles, media, imageAlt, ignoreColors, isDark,
            )

            // Text, LineBreak, Smiley — link-carried leaves.
            else -> carryUnderLink(inline, run, spanStyles, linkStyles, media, imageAlt, ignoreColors, isDark)
        }
    }
}

/**
 * One styled container inside the split traversal: recurse (accumulating [style]) only when its
 * subtree still carries a content image; an image-free subtree is appended whole through the
 * untouched generic walker, INSIDE the link range — keeping its nested style ranges intact.
 */
@Suppress("LongParameterList") // Same threaded context as the split walker.
private fun AnnotatedString.Builder.splitOrCarryContainer(
    container: PostInline,
    children: List<PostInline>,
    style: SpanStyle?,
    run: LinkRunState,
    spanStyles: List<SpanStyle>,
    linkStyles: TextLinkStyles,
    media: MediaCounter,
    imageAlt: String,
    ignoreColors: Boolean,
    isDark: Boolean,
) {
    if (containsContentImage(children)) {
        appendLinkedInlinesSplit(
            children, run, spanStyles + listOfNotNull(style), linkStyles, media, imageAlt, ignoreColors, isDark,
        )
    } else {
        carryUnderLink(container, run, spanStyles, linkStyles, media, imageAlt, ignoreColors, isDark)
    }
}

/**
 * Appends one image-free inline (leaf or whole subtree) INSIDE the link range, through the
 * untouched generic walker. [spanStyles] re-applies the styles of the containers the split had to
 * cut through — per-leaf ranges, visually identical to the nested ranges they replace.
 */
@Suppress("LongParameterList") // Same threaded context as the split walker.
private fun AnnotatedString.Builder.carryUnderLink(
    inline: PostInline,
    run: LinkRunState,
    spanStyles: List<SpanStyle>,
    linkStyles: TextLinkStyles,
    media: MediaCounter,
    imageAlt: String,
    ignoreColors: Boolean,
    isDark: Boolean,
) {
    run.ensureOpen(this)
    withStyles(spanStyles) { appendInline(inline, linkStyles, media, imageAlt, ignoreColors, isDark) }
}

private inline fun AnnotatedString.Builder.withStyles(styles: List<SpanStyle>, block: () -> Unit) {
    if (styles.isEmpty()) {
        block()
        return
    }
    val anchor = pushStyle(styles.first())
    for (i in 1 until styles.size) pushStyle(styles[i])
    block()
    pop(anchor)
}

/**
 * Builds the `InlineTextContent` map keyed by the same IDs [buildInlineText] emits (the MediaCounter
 * symmetry invariant). [smileyBox] resolves the placeholder size for each smiley: the production
 * caller ([ParagraphBlock]) passes the #175 smiley memo resolver and, since v1.6-10, a ledger-backed
 * content resolver. Tests can pass a stub; the default keeps the legacy fixed cold buckets.
 */
internal fun collectInlineMedia(
    inlines: List<PostInline>,
    smileyBox: (PostInline.Smiley) -> InlineMediaBox = { PostMediaDisplayPolicy.smileyBox(it) },
    imageBox: (PostInline.InlineImage) -> InlineMediaBox = { PostMediaDisplayPolicy.inlineImage },
    deadSmileyUrls: Set<String> = emptySet(),
): Map<String, InlineTextContent> {
    val out = mutableMapOf<String, InlineTextContent>()
    val media = MediaCounter()
    walkInlinesForMedia(inlines, out, media, smileyBox, imageBox, deadSmileyUrls)
    return out
}

@Suppress("LongParameterList") // Recursive walker — every param is the same threaded context.
private fun walkInlinesForMedia(
    inlines: List<PostInline>,
    out: MutableMap<String, InlineTextContent>,
    media: MediaCounter,
    smileyBox: (PostInline.Smiley) -> InlineMediaBox,
    imageBox: (PostInline.InlineImage) -> InlineMediaBox,
    deadSmileyUrls: Set<String>,
    // #958 Lot 2 (§5) — the URL of the enclosing [PostInline.Link], threaded down so the image
    // node of a linked CONTENT image can own the tap the LinkAnnotation split took away from the
    // text machinery (see appendInline / imageInlineContent).
    activeLinkUrl: String? = null,
) {
    inlines.forEach { inline ->
        when (inline) {
            is PostInline.InlineImage ->
                out += media.nextImage() to imageInlineContent(
                    inline,
                    imageBox(inline),
                    // A cc-image (#256) stays under the LinkAnnotation and must not gain a tap
                    // surface of its own through the split.
                    linkUrl = activeLinkUrl?.takeUnless { isCcImageUrl(inline.url) },
                )

            is PostInline.Smiley -> {
                val url = inline.imageUrl ?: return@forEach
                out += media.nextSmiley() to
                    smileyInlineContent(inline, smileyBox(inline), dead = url in deadSmileyUrls)
            }

            is PostInline.Strong ->
                walkInlinesForMedia(inline.children, out, media, smileyBox, imageBox, deadSmileyUrls, activeLinkUrl)
            is PostInline.Emphasis ->
                walkInlinesForMedia(inline.children, out, media, smileyBox, imageBox, deadSmileyUrls, activeLinkUrl)
            is PostInline.Underline ->
                walkInlinesForMedia(inline.children, out, media, smileyBox, imageBox, deadSmileyUrls, activeLinkUrl)
            is PostInline.Strike ->
                walkInlinesForMedia(inline.children, out, media, smileyBox, imageBox, deadSmileyUrls, activeLinkUrl)
            is PostInline.Color ->
                walkInlinesForMedia(inline.children, out, media, smileyBox, imageBox, deadSmileyUrls, activeLinkUrl)
            is PostInline.Link ->
                walkInlinesForMedia(inline.children, out, media, smileyBox, imageBox, deadSmileyUrls, inline.url)
            else -> Unit
        }
    }
}

/**
 * Collects distinct perso smiley image URLs of [inlines], for #175 intrinsic measurement.
 *
 * [builtinSmileySize] already knows each builtin's dimensions, so probing every `:jap:` or `:o`
 * would add avoidable work on a cold topic.
 */
internal fun collectMeasurableSmileyUrls(inlines: List<PostInline>): Set<String> {
    val urls = LinkedHashSet<String>()
    collectMeasurableSmileyUrlsInto(inlines, urls)
    return urls
}

private fun collectMeasurableSmileyUrlsInto(inlines: List<PostInline>, urls: MutableSet<String>) {
    inlines.forEach { inline -> collectMeasurableSmileyUrl(inline, urls) }
}

/**
 * #416 — collects EVERY smiley image URL (builtins included), unlike [collectMeasurableSmileyUrls]
 * which deliberately skips builtins for the measurement pre-seed contract. The dead-sprite check
 * needs the full set : an unknown `:code:` is served by HFR as a 404 builtin-style sprite, and its
 * failure is recorded at render time (error slot), not by the measurement effect.
 */
internal fun collectSmileyUrls(inlines: List<PostInline>): Set<String> {
    val urls = LinkedHashSet<String>()
    collectSmileyUrlsInto(inlines, urls)
    return urls
}

private fun collectSmileyUrlsInto(inlines: List<PostInline>, urls: MutableSet<String>) {
    inlines.forEach { inline ->
        when (inline) {
            is PostInline.Smiley -> inline.imageUrl?.let { urls += it }
            is PostInline.Strong -> collectSmileyUrlsInto(inline.children, urls)
            is PostInline.Emphasis -> collectSmileyUrlsInto(inline.children, urls)
            is PostInline.Underline -> collectSmileyUrlsInto(inline.children, urls)
            is PostInline.Strike -> collectSmileyUrlsInto(inline.children, urls)
            is PostInline.Color -> collectSmileyUrlsInto(inline.children, urls)
            is PostInline.Link -> collectSmileyUrlsInto(inline.children, urls)
            else -> Unit
        }
    }
}

private fun collectMeasurableSmileyUrl(inline: PostInline, urls: MutableSet<String>) {
    when (inline) {
        is PostInline.Smiley -> {
            if (inline.kind is SmileyKind.Perso) inline.imageUrl?.let { urls += it }
        }

        is PostInline.Strong -> collectMeasurableSmileyUrlsInto(inline.children, urls)
        is PostInline.Emphasis -> collectMeasurableSmileyUrlsInto(inline.children, urls)
        is PostInline.Underline -> collectMeasurableSmileyUrlsInto(inline.children, urls)
        is PostInline.Strike -> collectMeasurableSmileyUrlsInto(inline.children, urls)
        is PostInline.Color -> collectMeasurableSmileyUrlsInto(inline.children, urls)
        is PostInline.Link -> collectMeasurableSmileyUrlsInto(inline.children, urls)
        else -> Unit
    }
}

/**
 * #224 (option A) — collects distinct inline `[img]` URLs of [inlines] for intrinsic measurement
 * and density-bounded sizing in [imageDisplayBox]. The parser has already stripped
 * non-http(s) schemes, so every collected URL is safe to hand to Coil. Recurses into inline
 * containers (e.g. an `[img]` wrapped in a `[url=…]` link), mirroring [walkInlinesForMedia].
 *
 * #256 — URLs carrying the `hfr-cc-image=true` marker are EXCLUDED: their box is pinned by the
 * [imageDisplayBox] fast-path (never read from the measurement cache), so probing them would only
 * spend a useless network round-trip. Topology is unaffected: since #957 inline/bloc is decided by
 * the STRUCTURE ([partitionParagraph], contract v1.4 §2), never by measurement — a cc emoji in
 * prose stays inline by construction.
 */
internal fun collectMeasurableImageUrls(inlines: List<PostInline>): Set<String> {
    val urls = LinkedHashSet<String>()
    collectMeasurableImageUrlsInto(inlines, urls)
    return urls
}

private fun collectMeasurableImageUrlsInto(inlines: List<PostInline>, urls: MutableSet<String>) {
    inlines.forEach { inline -> collectMeasurableImageUrl(inline, urls) }
}

private fun collectMeasurableImageUrl(inline: PostInline, urls: MutableSet<String>) {
    when (inline) {
        // #256 — cc-image-marked URLs are not measurable (fixed one-line box, see the KDoc above).
        is PostInline.InlineImage -> if (!isCcImageUrl(inline.url)) urls += inline.url
        is PostInline.Strong -> collectMeasurableImageUrlsInto(inline.children, urls)
        is PostInline.Emphasis -> collectMeasurableImageUrlsInto(inline.children, urls)
        is PostInline.Underline -> collectMeasurableImageUrlsInto(inline.children, urls)
        is PostInline.Strike -> collectMeasurableImageUrlsInto(inline.children, urls)
        is PostInline.Color -> collectMeasurableImageUrlsInto(inline.children, urls)
        is PostInline.Link -> collectMeasurableImageUrlsInto(inline.children, urls)
        else -> Unit
    }
}

/**
 * #175 — builtins always use their known size, even when a content image shares their URL (E8).
 * Perso use measured native size (no-upscale + absolute cap), else the provisional 70×50 fallback.
 * Both are clamped to [maxWidthSp] (RF1's relative `max-width:90%`) to fit narrow quote lines.
 */
internal fun smileyDisplayBox(
    smiley: PostInline.Smiley,
    measured: Map<String, IntSize?>,
    maxWidthSp: Int,
): InlineMediaBox {
    val base = when (val kind = smiley.kind) {
        is SmileyKind.Builtin -> builtinSmileySize(kind.code)
        is SmileyKind.Perso -> {
            val size = smiley.imageUrl?.let { measured[it] }
            if (size != null) intrinsicSmileyDisplaySize(PixelSize(size.width, size.height)) else persoColdFallbackSize
        }
    }
    val capped = capToWidth(base, maxWidthSp)
    return InlineMediaBox(capped.width.sp, capped.height.sp)
}

/**
 * §3 v1.6-1 — resolve an inline `[img]` placeholder box in physical pixels with the same
 * density ceiling as block content. The caller passes the width cap (including reserved padding)
 * and the 200 sp height cap in pixels. The result converts back through [density]'s real inverse
 * font scaling; fontScale affects the cap and conversion, never the enlargement ceiling.
 * The measured bitmap has no legibility floor:
 * [INLINE_IMAGE_PLACEHOLDER_MIN_HEIGHT_SP] only shapes the placeholder SLOTS below.
 *
 * #253 — while the measurement is in flight (cold cache / miss) the SLOT falls back to a small
 * square of [INLINE_IMAGE_PLACEHOLDER_MIN_HEIGHT_SP] (≈ one text line, sp: it is a text-line
 * hitbox, not an image size) rather than the old 240×180 bucket — the dominant cold case (a
 * 16×16 emoji) is already at its final size, zero flash. The cold square obeys [maxWidthSp]
 * and [maxImageWidthPx], which reserves the §4 padding inside the text column (§14.3).
 *
 * #256 — a URL carrying the `hfr-cc-image=true` marker short-circuits ALL of the above: fixed
 * one-line square, no measurement involved (see [isCcImageUrl] and the fast-path comment below).
 */
// ReturnCount: three early-exit guards (cc fast-path, cold slot, measured) read better flat.
@Suppress("LongParameterList", "ReturnCount")
internal fun imageDisplayBox(
    image: PostInline.InlineImage,
    measured: Map<String, IntSize?>,
    // Relative cap of the sp-based placeholder SLOTS (cc fast-path + cold square) — unchanged.
    maxWidthSp: Int,
    // §3 px caps of the MEASURED path: fImage × container width, and the 200 sp inline height,
    // both converted to physical px by the caller (the only place density is known).
    maxImageWidthPx: Int,
    maxImageHeightPx: Float,
    // px→sp boundary conversion of the measured result (density × fontScale).
    density: Density,
    // §4 v1.4 (#957) — TOTAL horizontal padding (4 dp each side), added to the PLACEHOLDER of a
    // content image in the same dp operation as its bitmap width. The bitmap box is untouched.
    horizontalPadding: Dp = 0.dp,
): InlineMediaBox {
    // #256 — render-time fast-path: a URL carrying the `hfr-cc-image=true` marker declares itself a
    // community cc-image emoji (a one-line glyph). Pin its box to the one-line square immediately —
    // the same square as the #253 cold fallback below, so a marked emoji is at its final size from
    // the very first frame (zero flash, zero reflow) — and IGNORE any measured size on record: the
    // marker, not the measurement, is the contract (matching + duplicate rules in [isCcImageUrl]).
    // The companion exclusion in [collectMeasurableImageUrl] skips the async probe for these URLs
    // entirely. Still relative-capped so even this square cannot overflow a pathologically narrow
    // container. Everything else (AST, link semantics, MediaCounter, §2 topology) is untouched.
    if (isCcImageUrl(image.url)) {
        val fixed = capToWidth(
            PixelSize(INLINE_IMAGE_PLACEHOLDER_MIN_HEIGHT_SP, INLINE_IMAGE_PLACEHOLDER_MIN_HEIGHT_SP),
            maxWidthSp,
        )
        return InlineMediaBox(fixed.width.sp, fixed.height.sp)
    }
    val contentConstraints = ContentMediaConstraints(
        maxImageWidthPx, maxImageHeightPx, contentUpscaleCeiling(density.density),
    )
    val size = measured[image.url]
    if (size == null) {
        // #253 cold-fallback SLOT: a one-line square, not the 240×180 bucket (no giant Fit flash).
        val cold = capToWidth(
            PixelSize(INLINE_IMAGE_PLACEHOLDER_MIN_HEIGHT_SP, INLINE_IMAGE_PLACEHOLDER_MIN_HEIGHT_SP),
            maxWidthSp,
        )
        // E9 (§14.3) — the cold slot also fits Wdispo minus the 4 dp padding on each side.
        // Reuse the physical width cap and Density's inverse conversion (including fontScale).
        val paddedCapSp = with(density) { maxImageWidthPx.toDp().toSp().value }
        val sideSp = minOf(cold.width.toFloat(), paddedCapSp).coerceAtLeast(1f).sp
        return with(density) {
            InlineMediaBox(
                (sideSp.toDp() + horizontalPadding).toSp(), sideSp, contentConstraints = contentConstraints,
            )
        }
    }
    // §3 — the physical-pixel equation (single scale, height derived from the rounded width),
    // then the px→sp boundary conversion; §4 padding rides the PLACEHOLDER width only.
    // Gate Sol r1 (blocker #3): the conversion is the REAL Compose inverse — px → dp (÷density,
    // linear) then [Density]'s own Dp.toSp(), which on API 34+ goes through the platform's
    // NON-LINEAR font-scaling table. The text stack applies the same table forward at layout,
    // so the round-trip lands back on the computed physical pixels exactly. (A hand-rolled
    // linear px/(density×fontScale) drifted at fontScale > 1 on API 34+ — refused.)
    val px = imageDisplaySizePx(
        size, maxImageWidthPx, maxImageHeightPx, contentCeiling = contentUpscaleCeiling(density.density),
    )
    return with(density) {
        InlineMediaBox(
            placeholderWidth = (px.width.toDp() + horizontalPadding).toSp(),
            placeholderHeight = px.height.toDp().toSp(),
            // Suggested measured target / box-ready bit. The occurrence's plan owns the actual
            // request target, which may already be frozen as G2 when this box becomes exact.
            decodeSize = decodeSizePx(px.width, size),
            contentConstraints = contentConstraints,
        )
    }
}



/** True when [inlines] contains at least one renderable inline media (a smiley with a URL, or an image). */
private fun hasInlineMedia(inlines: List<PostInline>): Boolean = inlines.any { inline ->
    when (inline) {
        is PostInline.InlineImage -> true
        is PostInline.Smiley -> inline.imageUrl != null
        is PostInline.Strong -> hasInlineMedia(inline.children)
        is PostInline.Emphasis -> hasInlineMedia(inline.children)
        is PostInline.Underline -> hasInlineMedia(inline.children)
        is PostInline.Strike -> hasInlineMedia(inline.children)
        is PostInline.Color -> hasInlineMedia(inline.children)
        is PostInline.Link -> hasInlineMedia(inline.children)
        else -> false
    }
}

// CyclomaticComplexMethod: like BlockImage above, the §3/§6/§7 sizing states × the §5 interaction
// gates × the #960 painter-attempt gate are all contractual branches of ONE render seam —
// splitting them would scatter the contract.
@Suppress("CyclomaticComplexMethod")
internal fun imageInlineContent(
    image: PostInline.InlineImage,
    box: InlineMediaBox,
    // #958 Lot 2 (§5) — the URL of the enclosing link, when the LinkAnnotation split moved the
    // tap from the text machinery onto this image node (content images only — never cc-images).
    linkUrl: String? = null,
): InlineTextContent {
    return InlineTextContent(
        placeholder = Placeholder(
            width = box.placeholderWidth,
            height = box.placeholderHeight,
            // TextBottom (dogfood choice): the image bottom sits at the bottom of the surrounding
            // text, so a small inline emoji (cc-image) rides the line with the words rather than
            // floating in the middle (Center) — consistent with smileys, which use the same alignment.
            placeholderVerticalAlign = PlaceholderVerticalAlign.TextBottom,
        ),
    ) {
        // The image node fills the placeholder so its measured bounds track the sp box under any
        // fontScale. Measured content uses Fit inside the density-bounded box; a G2 cold painter
        // uses Inside until usable dimensions settle, so the 16 sp slot never forces an upscale.
        //
        // #257/#610/#959 — decode at the EXPLICIT §7 size instead of letting Coil resolve it from
        // the placeholder constraints (constraint-driven sizing re-decoded on every box change and
        // painted the previous tiny bitmap upscaled → pixelated). Smileys keep their own (much
        // smaller) path.
        val context = LocalPlatformContext.current
        val mediaDiskCachePolicy = LocalPostMediaDiskCachePolicy.current
        val isCcImage = isCcImageUrl(image.url)
        val plan = if (isCcImage) null else rememberContentMediaPlan(
            image.url,
            // Legacy direct InlineTextContent callers may supply a box without host caps.
            box.contentConstraints ?: ContentMediaConstraints(DECODE_BUCKET_PX, DECODE_BUCKET_PX.toFloat()),
        )
        val decodeSize = if (isCcImage) IntSize(DECODE_BUCKET_PX, DECODE_BUCKET_PX) else plan?.decodeSize
        val request = remember(image.url, context, plan, decodeSize, mediaDiskCachePolicy) {
            decodeSize?.let {
                contentImageRequest(context, image.url, mediaDiskCachePolicy, it)
            }
        }
        // #831/#958 (Lot 2, §5) — the lambda of an InlineTextContent is @Composable, so the
        // CompositionLocals are read HERE, without touching the invariant AnnotatedString (#175)
        // nor the remember keys of ParagraphBlock. The HOST capability (LocalPostImageActions
        // != null) gates ALL interaction of a content image: on a null host (including editor
        // preview and signature) the image is TOTALLY inert — no tap even when [linkUrl] is set, no
        // long-press. On an ACTIVE host a linked image is never inert: when its own URL is not
        // menu-eligible (data:, blob:, cc-image) the tap still opens the link, without a menu.
        // Its image composable still exposes the content Role.Image from its non-null
        // contentDescription on both active and inert hosts; only OnClick / OnLongClick
        // discriminate the host's capability. #1279 (v1.5) aligns linked inline taps with the
        // block viewer policy: image-like links open the viewer, other links open the browser.
        // Unlinked inline images keep only their long-press menu; cc-images and non-http(s)
        // payloads gain no image actions. Tap and long-press share ONE combinedClickable and
        // remain mutually exclusive. Role.Image + onClickLabel « Ouvrir l'image » is unchanged.
        // The pre-#958 "long-press only, never install an onClick" Codex reserve is superseded by
        // [AMENDEMENT-Lot2-1]: the device spike proved a tap reaches a clickable child even under
        // an active selection, so a linked image opens its target and clears the selection
        // exactly like a text link. Selection drags STARTED on the surrounding text still travel
        // across the image unaffected.
        val host = LocalPostImageActions.current
        val target = PostImageTarget(url = image.url, description = image.description, linkUrl = linkUrl)
        val viewerEligible = host != null && linkUrl != null && viewerRequestFor(
            target = target,
            diskCache = mediaDiskCachePolicy == PostMediaDiskCachePolicy.ENABLED,
        ) != null
        val menuEligible = host != null && !isCcImageUrl(image.url) && isEligiblePostImageUrl(image.url)
        val tapOpensLink = host != null && linkUrl != null && !viewerEligible
        val uriHandler = LocalUriHandler.current
        val openLabel = stringResource(R.string.post_image_open_link)
        val optionsLabel = stringResource(R.string.post_image_options_action)
        val interactionModifier = when {
            viewerEligible && menuEligible -> Modifier.combinedClickable(
                role = Role.Image,
                onClickLabel = openLabel,
                onLongClickLabel = optionsLabel,
                onLongClick = { host.onLongPress(target) },
                onClick = { host.onOpenViewer(target) },
            )

            tapOpensLink && menuEligible -> Modifier.combinedClickable(
                role = Role.Image,
                onClickLabel = openLabel,
                onLongClickLabel = optionsLabel,
                onLongClick = { host.onLongPress(target) },
            ) {
                runCatching { uriHandler.openUri(linkUrl) }
            }

            tapOpensLink ->
                // Linked inline image whose own URL is not menu-eligible (e.g. data:) : the tap
                // still opens the link, no long-press menu — exactly the block behaviour.
                // (cc-images never reach here: the split leaves them under the LinkAnnotation
                // with a null linkUrl.)
                Modifier.clickable(role = Role.Image, onClickLabel = openLabel) {
                    runCatching { uriHandler.openUri(linkUrl) }
                }

            menuEligible -> Modifier.postImageLongPress(
                actions = host,
                target = target,
                haptics = LocalHapticFeedback.current,
                optionsLabel = optionsLabel,
            )

            else -> Modifier
        }
        // §4 v1.4 (#957) — content images get 4 dp of horizontal breathing on EACH side inside
        // the widened placeholder (bitmap box unchanged) ; cc-images keep their exact square.
        // #958 (§5, Sol firm reserve) : the HITBOX is the BITMAP — the 4 dp strip must stay inert.
        // Chaining the gesture AFTER `padding` in the SAME layout node does NOT achieve that: a
        // pointer-input modifier still receives touches on the whole node's bounds (verified by
        // spike under the compose test harness — intra-node sub-geometry does not gate hit
        // testing). Hit testing BETWEEN layout nodes is geometric, so the padding lives on a
        // parent box and the gesture on the image's own node; the padding-strip test in
        // PostRendererImageLongPressTest pins the behaviour.
        val paddingModifier = if (isCcImageUrl(image.url)) {
            Modifier
        } else {
            Modifier.padding(horizontal = INLINE_IMAGE_HORIZONTAL_PADDING)
        }
        // #959 (§3 GIF) — the animation gate wraps CONTENT images only; a cc-image keeps its
        // historical ungated path (#256). `decodeSize != null` is exactly "the first native pair
        // landed": a cold GIF must not start before its box is final.
        val gifGate = if (isCcImageUrl(image.url)) {
            null
        } else {
            rememberGifAnimationGate(boxReady = box.decodeSize != null)
        }
        // #960 (§6) — the painter ATTEMPT gates the node (replaces the pre-#960 screen-wide
        // key(refreshGeneration) bump): a fresh failure keeps the placeholder box WITHOUT any
        // painter — no network re-attempt per occurrence or recomposition (P3 will put the §6
        // error slot + manual retry here) — and a scoped retry recreates the attempt (its
        // remember keys the url's generation), hence a fresh AsyncImage node.
        val attempt = rememberPainterAttempt(
            image.url, enabled = request != null, requestContext = plan, isContentMedia = !isCcImage,
        )
        val showPainter = request != null && !attempt.failedFresh && attempt.renderPainter
        // A11Y-2 (annexe a11y #876) — the HFR alt when present, otherwise the localized generic
        // fallback; never null, never the raw URL. When the gate withholds the painter the BOX
        // carries a description so the media never disappears from the semantics tree.
        val alt = image.description?.takeIf(String::isNotBlank)
            ?: stringResource(R.string.post_inline_image_alt)
        val loadingLabel = stringResource(R.string.post_image_loading)
        Box(Modifier.fillMaxSize().then(paddingModifier)) {
            when {
                showPainter -> key(attempt) {
                    AsyncImage(
                        model = request,
                        contentDescription = alt,
                        contentScale = inlineImageContentScale(
                            boxReady = box.decodeSize != null,
                            isCcImage = isCcImageUrl(image.url),
                        ),
                        onState = { state ->
                            attempt.onState(state)
                            gifGate?.onState?.invoke(state)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .semantics { if (attempt.loading) stateDescription = loadingLabel }
                            .then(gifGate?.modifier ?: Modifier)
                            .then(interactionModifier),
                    )
                }

                // §6 P3 — inline error slot INSIDE the reserved placeholder (anti-CLS) + the
                // universal per-URL manual retry, same stance as the block slot above.
                attempt.failedFresh -> InlineImageErrorSlot(url = image.url, description = image.description)

                // Attempt pending / another occurrence in flight: hold the placeholder.
                else -> Box(Modifier.fillMaxSize().semantics {
                    contentDescription = alt
                    role = Role.Image
                    stateDescription = loadingLabel
                })
            }
        }
    }
}

/**
 * #960 P3 (§6) — the INLINE error slot: broken-image glyph in the reserved placeholder, the
 * localized error description (A11Y-5) and the universal Role.Button retry (« Réessayer » → new
 * generation for THIS url only). Independent of the §5 host capability — see the block slot.
 */
@Composable
internal fun InlineImageErrorSlot(url: String, description: String?) {
    val ledger = LocalMediaAttemptLedger.current
    val errorText = description?.takeIf(String::isNotBlank)
        ?.let { stringResource(R.string.post_image_error_with_alt, it) }
        ?: stringResource(R.string.post_image_error)
    val retryLabel = stringResource(R.string.post_image_retry_action)
    val readingColors = readingContentColors()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag(POST_RENDERER_INLINE_IMAGE_ERROR_TAG)
            .semantics { this[PostRendererContentColorKey] = readingColors.onBodyVariant }
            .clickable(role = Role.Button, onClickLabel = retryLabel) { ledger.retryUrl(url) }
            .semantics { contentDescription = errorText },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_ms_broken_image),
            contentDescription = null,
            tint = readingColors.onBodyVariant,
            modifier = Modifier.fillMaxSize(INLINE_ERROR_GLYPH_FRACTION),
        )
    }
}

/** §6 P3 — the broken-image glyph fills most of the slot while keeping a breathing margin. */
private const val INLINE_ERROR_GLYPH_FRACTION = 0.8f

/**
 * #831 — long-press-ONLY gesture + a11y surface for a post image. Deliberately NOT a
 * `combinedClickable`: that would install an onClick and consume every tap (Codex framing, firm
 * reserve — cf. the call-site comments for the tap contracts it would break).
 *
 * `detectTapGestures(onLongPress)` DOES claim the gesture's down, and that claim is load-bearing:
 * a fully non-consuming variant (`awaitEachGesture` + `awaitLongPressOrCancellation`) was tried
 * after the Codex gate flagged the consumption, and its own tests proved it worse — with the down
 * unclaimed, the parent SelectionContainer (#281) ALSO reacts to the long press, starting a word
 * selection with its magnifier underneath the menu sheet (the Robolectric suite crashes in
 * `Magnifier.dismiss`, pinning exactly that). The claim costs what a tap on an inline image was
 * already documented to cost (a no-op — the known clear-selection loss), and does NOT break
 * scrolling: Compose `scrollable` starts from unconsumed MOVE deltas past the touch slop and is
 * insensitive to a consumed down. Selection drags STARTED on surrounding text never reach this
 * node (they are captured by the text at their own down) and keep travelling across the image.
 * The `semantics` block exposes the same action to TalkBack as a custom long-click action
 * labelled [optionsLabel] (`combinedClickable`'s `onLongClickLabel` equivalent).
 *
 * Non-composable on purpose (the resolved [haptics]/[optionsLabel] come in as parameters):
 * composable `Modifier` factories are flagged by the Compose lint (`ComposableModifierFactory`).
 */
private fun Modifier.postImageLongPress(
    actions: PostImageActions,
    target: PostImageTarget,
    haptics: HapticFeedback,
    optionsLabel: String,
): Modifier = this
    .pointerInput(actions, target) {
        detectTapGestures(
            onLongPress = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                actions.onLongPress(target)
            },
        )
    }
    .semantics {
        onLongClick(label = optionsLabel) {
            actions.onLongPress(target)
            true
        }
    }

internal fun smileyInlineContent(
    smiley: PostInline.Smiley,
    box: InlineMediaBox,
    dead: Boolean = false,
): InlineTextContent {
    val description = smiley.kind.token()
    return InlineTextContent(
        placeholder = Placeholder(
            width = box.placeholderWidth,
            height = box.placeholderHeight,
            // TextBottom (dogfood choice, same alignment as inline [img]): the sprite bottom sits at
            // the bottom of the surrounding text so the smiley rides the line with the words.
            placeholderVerticalAlign = PlaceholderVerticalAlign.TextBottom,
        ),
    ) {
        if (dead) {
            // #416 (round 2, retour dev v118) — the sprite is KNOWN dead (fresh failure on record :
            // HFR 404s any unknown `:code:`) and the box was sized for the token by deadSmileyTokenBox,
            // so render the token at body size — no image attempt, no ellipsis budget needed (Clip is
            // a guard for extreme fontScale).
            // The paragraph already contributes the token through the placeholder's alternate text.
            DisableSelection {
                Text(
                    text = description,
                    fontSize = DEAD_SMILEY_TOKEN_FONT_SP.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            }
            return@InlineTextContent
        }
        val url = smiley.imageUrl
        if (url == null) {
            // No sprite URL: same visual as the historical model-null error slot, without the
            // pointless painter machinery.
            TransientSmileyToken(description)
            return@InlineTextContent
        }
        val context = LocalPlatformContext.current
        val mediaDiskCachePolicy = LocalPostMediaDiskCachePolicy.current
        val request = remember(url, context, mediaDiskCachePolicy) {
            smileyRequest(context, url, mediaDiskCachePolicy)
        }
        // #960 (§6, Sol P1 blocker 2) — the smiley painter obeys V2 like every media: ONE painter
        // attempt per (url, generation), the concurrent occurrences of a sprite hold an empty
        // box for the frame(s) until the winner settles. A granted failure settles through
        // onState and the paragraph recomposes onto the dead-token path above (#416 — readable,
        // body-sized); the tiny ellipsised token below only covers the transient frames.
        val attempt = rememberPainterAttempt(url)
        when {
            attempt.failedFresh -> TransientSmileyToken(description)

            attempt.renderPainter -> SubcomposeAsyncImage(
                model = request,
                contentDescription = description,
                contentScale = PostMediaDisplayPolicy.smileyContentScale,
                modifier = Modifier.fillMaxSize(),
                success = { state ->
                    SideEffect { attempt.onState(state) }
                    SubcomposeAsyncImageContent()
                },
                error = { state ->
                    SideEffect { attempt.onState(state) }
                    TransientSmileyToken(description)
                },
            )

            else -> Unit // grant pending / another occurrence's attempt in flight
        }
    }
}

/**
 * #416 — tiny ellipsised stand-in for a sprite whose failure is not yet reflected by the
 * paragraph's dead-token path (the readable body-sized swap happens on the next recomposition).
 */
@Composable
private fun TransientSmileyToken(description: String) = DisableSelection {
    Text(
        text = description,
        fontSize = 10.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** #416 — body-sized token for a dead sprite (bodyMedium is 14 sp ; keep in sync with the box). */
private const val DEAD_SMILEY_TOKEN_FONT_SP = 14

private fun SmileyKind.token(): String = when (this) {
    is SmileyKind.Builtin -> code
    is SmileyKind.Perso -> "[:$name]"
}

/**
 * State-hygiene audit 2026-07-05 — clamps an author `[color]`'s relative luminance into the
 * current theme's readable range, hue preserved. A web-tuned navy (`#000080`) is invisible on a
 * dark/AMOLED surface; symmetrically a pale yellow washes out on light. Pure function (no
 * Composable dependency) so it stays JVM-testable like [parseColor]:
 *
 * - dark theme + luminance below [MIN_DARK_LUMINANCE] → lerp towards White just enough to reach
 *   the floor;
 * - light theme + luminance above [MAX_LIGHT_LUMINANCE] → lerp towards Black down to the ceiling;
 * - already-readable colours (e.g. `#CC0000`) pass through UNTOUCHED in both themes — this is a
 *   clamp, not a remap.
 *
 * The minimal lerp fraction is found by binary search: Compose's [lerp] interpolates in Oklab, so
 * luminance is not linear in the fraction (a closed form would be wrong). The invariant
 * `reached(high)` guarantees the returned colour satisfies the threshold. The original alpha is
 * preserved (the defensive #RRGGBBAA parse path).
 */
internal fun ensureReadableColor(color: Color, isDark: Boolean): Color {
    if (color == Color.Unspecified) return color
    val luminance = color.luminance()
    return when {
        isDark && luminance < MIN_DARK_LUMINANCE ->
            clampLuminance(color, towards = Color.White) { it >= MIN_DARK_LUMINANCE }
        !isDark && luminance > MAX_LIGHT_LUMINANCE ->
            clampLuminance(color, towards = Color.Black) { it <= MAX_LIGHT_LUMINANCE }
        else -> color
    }
}

/** Smallest-fraction lerp of [color] towards [towards] whose luminance satisfies [reached]. */
private fun clampLuminance(color: Color, towards: Color, reached: (Float) -> Boolean): Color {
    var low = 0f
    // `reached(1f)` always holds: a full lerp IS the target (White = 1.0, Black = 0.0).
    var high = 1f
    repeat(LUMINANCE_CLAMP_ITERATIONS) {
        val mid = (low + high) / 2f
        if (reached(lerp(color, towards, mid).luminance())) high = mid else low = mid
    }
    return lerp(color, towards, high).copy(alpha = color.alpha)
}

/**
 * Dark detection threshold on the surface's relative luminance — duplicated from
 * `CreatorHighlight.DARK_SURFACE_LUMINANCE` (private there): follows AMOLED and a forced
 * ThemeMode, not just the system flag.
 */
private const val DARK_SURFACE_LUMINANCE = 0.5f

/**
 * Author-colour luminance floor on dark surfaces. Deliberately conservative (a CLAMP for the
 * unreadable tail, not a beautifier): classic dark-but-readable hues like `#CC0000` (≈ 0.13) or
 * pure red `#FF0000` (≈ 0.21) pass untouched, while navy `#000080` (≈ 0.016) or pure blue
 * `#0000FF` (≈ 0.07) — invisible on near-black — get lifted to the floor.
 */
internal const val MIN_DARK_LUMINANCE = 0.1f

/** Author-colour luminance ceiling on light surfaces (pure yellow `#FFFF00` ≈ 0.93 gets darkened). */
internal const val MAX_LIGHT_LUMINANCE = 0.78f

/** Binary-search depth for [clampLuminance] — 2^-12 fraction precision, plenty for 8-bit channels. */
private const val LUMINANCE_CLAMP_ITERATIONS = 12

internal fun parseColor(hex: String): Color {
    // Pure-Kotlin parsing keeps :core:ui testable on plain JVM (no Android runtime). The parser
    // already normalises the input to #RRGGBB or #RRGGBBAA in PostContentParser.normalizeColorHex,
    // so we do not need android.graphics.Color.parseColor's permissive behaviour.
    val value = hex.removePrefix("#")
    return when (value.length) {
        6 -> Color(0xFF000000L or value.toLong(16))
        8 -> {
            // HFR BBCode never carries an alpha channel today; accepting RRGGBBAA is purely
            // defensive in case a future producer drifts to the longer shape.
            val rgba = value.toLong(16)
            val rgb = rgba ushr 8
            val alpha = rgba and 0xFFL
            Color((alpha shl 24) or rgb)
        }

        else -> Color.Unspecified
    }
}

/**
 * MUST be created fresh per Text/AnnotatedString — sharing it across paragraphs would offset the
 * IDs emitted by [appendInlineContent] from the keys produced by [collectInlineMedia], leading to
 * orphan entries (placeholder rendered with no Composable) or stranded Composables (no anchor in
 * the AnnotatedString). The parallel walks in [appendInline] and [walkInlinesForMedia] match
 * because they advance the counter under the exact same conditions; do not break that symmetry.
 */
private class MediaCounter(private val trackSourceLinks: Boolean = false) {
    private var image = 0
    private var smiley = 0
    private var sourceLink = 0
    fun nextImage(): String = "post-image-${image++}"
    fun nextSmiley(): String = "post-smiley-${smiley++}"
    fun nextSourceLink(): Int? = if (trackSourceLinks) sourceLink++ else null
}

/** §4 v1.4 (#957) — horizontal padding of an inline CONTENT image, each side. */
internal val INLINE_IMAGE_HORIZONTAL_PADDING = 4.dp

/** Structural test seam on every [BlockImage] node (#957) — see the modifier-site comment. */
internal const val BLOCK_IMAGE_TEST_TAG = "PostBlockImage"
