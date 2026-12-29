package fr.forumhfr.redface2.navigation

import android.app.Application
import android.os.Bundle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.runtime.serialization.NavKeySerializer
import androidx.savedstate.read
import androidx.savedstate.savedState
import androidx.savedstate.serialization.decodeFromSavedState
import androidx.savedstate.serialization.encodeToSavedState
import fr.forumhfr.redface2.feature.editor.PostEditorMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class RedfaceNavKeySavedStateTest {
    // Android's rememberNavBackStack saves JVM class names and typed Bundles. Deriving the
    // names from today's classes would hide a route rename on process restoration.
    private val serializer = NavBackStackSerializer(NavKeySerializer<NavKey>())

    @Test
    fun `frozen topic and editor stack preserves the anchor and shared draft handoff`() {
        val frozen = stateOf(
            "0" to stateOf("type" to "fr.forumhfr.redface2.navigation.FlagsListRoute", "value" to stateOf()),
            "1" to stateOf(
                "type" to "fr.forumhfr.redface2.navigation.TopicRoute",
                "value" to stateOf("cat" to 23, "post" to 42, "page" to 4, "scrollTo" to 101, "forceRefresh" to true),
            ),
            "2" to stateOf(
                "type" to "fr.forumhfr.redface2.navigation.PostEditorRoute",
                "value" to stateOf(
                    "mode" to 0, "cat" to 23, "topicId" to 42, "page" to 4, "subcat" to 0, "resumeSharedDraft" to true,
                ),
            ),
        )
        assertStack(
            frozen,
            FlagsListRoute,
            TopicRoute(cat = 23, post = 42, page = 4, scrollTo = 101, forceRefresh = true),
            PostEditorRoute(PostEditorMode.Reply, 23, topicId = 42, page = 4, subcat = 0, resumeSharedDraft = true),
        )
    }

    @Test
    fun `frozen conversation and reply stack restores omitted defaults without writing them back`() {
        val frozen = stateOf(
            "0" to stateOf("type" to "fr.forumhfr.redface2.navigation.MessagesRoute", "value" to stateOf()),
            "1" to stateOf(
                "type" to "fr.forumhfr.redface2.navigation.PrivateMessageThreadRoute",
                "value" to stateOf("threadId" to 42),
            ),
            "2" to stateOf(
                "type" to "fr.forumhfr.redface2.navigation.PrivateMessageReplyRoute",
                "value" to stateOf("threadId" to 42, "consumesQuoteBasket" to true),
            ),
        )
        assertStack(
            frozen,
            MessagesRoute,
            PrivateMessageThreadRoute(threadId = 42, page = 1),
            PrivateMessageReplyRoute(threadId = 42, page = 1, consumesQuoteBasket = true),
        )
    }

    @Test
    fun `an unknown route class fails stack restoration`() {
        val corrupt = stateOf(
            "0" to stateOf("type" to "fr.forumhfr.redface2.navigation.UnknownRoute", "value" to stateOf()),
        )
        assertThrows(ClassNotFoundException::class.java) { decodeFromSavedState(serializer, corrupt) }
    }

    private fun stateOf(vararg entries: Pair<String, Any?>): Bundle = savedState(entries.toMap())

    private fun assertStack(frozen: Bundle, vararg expected: RedfaceNavKey) {
        val restored = decodeFromSavedState(serializer, frozen)
        assertEquals(expected.toList(), restored.toList())
        val encoded = encodeToSavedState(serializer, restored)
        assertTrue(encoded.read { contentDeepToString() }, frozen.read { contentDeepEquals(encoded) })
    }
}
