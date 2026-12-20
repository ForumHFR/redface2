package fr.forumhfr.redface2.core.data.topic

import fr.forumhfr.redface2.core.domain.error.HfrServerException
import fr.forumhfr.redface2.core.domain.topic.PostSourceResult
import fr.forumhfr.redface2.core.network.HfrClient
import fr.forumhfr.redface2.core.parser.topic.ViewBbcodeParser
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PostSourceRepositoryTest {
    private val client = mockk<HfrClient>()
    private val parser = mockk<ViewBbcodeParser>()
    private val repository = PostSourceRepositoryImpl(client, parser, Dispatchers.Unconfined)

    @Test
    fun `fetches the requested post and parses its source on the IO dispatcher`() = runTest {
        val threadName = "post-source-io"
        val executor = Executors.newSingleThreadExecutor { runnable -> Thread(runnable, threadName) }
        executor.asCoroutineDispatcher().use { ioDispatcher ->
            coEvery { client.getPostSource(23, 2_808_603) } coAnswers {
                assertEquals(threadName, Thread.currentThread().name)
                "source page"
            }
            every { parser.parse("source page") } answers {
                assertEquals(threadName, Thread.currentThread().name)
                ViewBbcodeParser.Result.Found("[b]source[/b]")
            }
            val ioRepository = PostSourceRepositoryImpl(client, parser, ioDispatcher)

            val result = ioRepository.getPostSource(23, 2_808_603)

            assertEquals(PostSourceResult.Found("[b]source[/b]"), result.getOrThrow())
        }
    }

    @Test
    fun `maps each non-source parser result to its domain counterpart`() = runTest {
        val cases = listOf(
            ViewBbcodeParser.Result.NotFound to PostSourceResult.NotFound,
            ViewBbcodeParser.Result.AccessDenied to PostSourceResult.AccessDenied,
            ViewBbcodeParser.Result.UnexpectedPage to PostSourceResult.UnexpectedPage,
        )
        coEvery { client.getPostSource(23, 2_808_603) } returns "source page"

        for ((parsed, expected) in cases) {
            every { parser.parse("source page") } returns parsed
            assertEquals(expected, repository.getPostSource(23, 2_808_603).getOrThrow())
        }
    }

    @Test
    fun `maps HTTP 404 to missing`() = runTest {
        coEvery { client.getPostSource(23, 2_808_603) } throws HfrServerException(404, "viewbbcode.php")

        assertEquals(PostSourceResult.NotFound, repository.getPostSource(23, 2_808_603).getOrThrow())
    }

    @Test
    fun `preserves other HTTP and transport failures`() = runTest {
        val failures = listOf(
            HfrServerException(302, "viewbbcode.php"),
            HfrServerException(403, "viewbbcode.php"),
            HfrServerException(503, "viewbbcode.php"),
            IOException("connection lost"),
        )
        for (error in failures) {
            coEvery { client.getPostSource(23, 2_808_603) } throws error
            assertSame(error, repository.getPostSource(23, 2_808_603).exceptionOrNull())
        }
    }

    @Test
    fun `propagates coroutine cancellation`() = runTest {
        val cancellation = CancellationException("screen left")
        coEvery { client.getPostSource(23, 2_808_603) } throws cancellation

        val error = runCatching { repository.getPostSource(23, 2_808_603) }.exceptionOrNull()

        assertSame(cancellation, error)
    }
}
