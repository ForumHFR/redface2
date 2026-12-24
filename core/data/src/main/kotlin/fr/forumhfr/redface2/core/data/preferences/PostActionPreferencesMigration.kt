package fr.forumhfr.redface2.core.data.preferences

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import fr.forumhfr.redface2.core.domain.preferences.PostActionFormat
import fr.forumhfr.redface2.core.domain.preferences.PostActionPlacement

internal val POST_ACTION_PLACEMENT_KEY = stringPreferencesKey("post_action_placement")
internal val POST_ACTION_FORMAT_KEY = stringPreferencesKey("post_action_format")
internal val QUOTES_REPLACE_REPLY_KEY = booleanPreferencesKey("quotes_replace_reply")
private val legacyQuoteActionsKey = booleanPreferencesKey("quote_actions_in_header")

internal object PostActionPreferencesMigration : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        legacyQuoteActionsKey in currentData ||
            POST_ACTION_PLACEMENT_KEY !in currentData ||
            POST_ACTION_FORMAT_KEY !in currentData

    override suspend fun migrate(currentData: Preferences): Preferences {
        val inHeader = currentData[legacyQuoteActionsKey] == true
        val placement = if (inHeader) PostActionPlacement.TOP else PostActionPlacement.BOTTOM
        val format = if (inHeader) PostActionFormat.ICONS else PostActionFormat.TEXT
        return currentData.toMutablePreferences().apply {
            this[POST_ACTION_PLACEMENT_KEY] = currentData[POST_ACTION_PLACEMENT_KEY] ?: placement.name
            this[POST_ACTION_FORMAT_KEY] = currentData[POST_ACTION_FORMAT_KEY] ?: format.name
            remove(legacyQuoteActionsKey)
        }
    }

    override suspend fun cleanUp() = Unit
}
