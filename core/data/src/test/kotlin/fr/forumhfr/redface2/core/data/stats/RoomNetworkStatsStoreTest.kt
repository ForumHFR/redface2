package fr.forumhfr.redface2.core.data.stats

import fr.forumhfr.redface2.core.database.stats.NetworkActionEntity
import fr.forumhfr.redface2.core.database.stats.NetworkStatsDatabase
import fr.forumhfr.redface2.core.database.stats.NetworkStatsRows
import fr.forumhfr.redface2.core.domain.stats.NetworkAction
import fr.forumhfr.redface2.core.domain.stats.NetworkActionKey
import fr.forumhfr.redface2.core.domain.stats.NetworkTrigger
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class RoomNetworkStatsStoreTest {
    @Test
    fun `reading persisted actions restores the historical topic reconcile trigger`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val path = File(context.noBackupFilesDir, NetworkStatsDatabase.DATABASE_NAME)
        try {
            val row = NetworkActionEntity(24, 72, "FLAG_REFRESH_IGNORED", "TOPIC_RECONCILE", 3)
            val database = NetworkStatsDatabase.open(context)
            try {
                database.statsDao().merge(NetworkStatsRows(emptyList(), emptyList(), emptyList(), listOf(row)))
            } finally {
                database.close()
            }

            val report = RoomNetworkStatsStore(context).read(fromHour = 24, untilHour = 48)
            val key = NetworkActionKey(72, NetworkAction.FLAG_REFRESH_IGNORED, NetworkTrigger.TOPIC_RECONCILE)
            assertEquals(mapOf(key to 3L), report.period.actions)
            assertEquals(mapOf(key to 3L), report.days.single().totals.actions)
        } finally {
            context.deleteDatabase(path.absolutePath)
        }
    }
}
