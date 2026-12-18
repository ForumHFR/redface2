package fr.forumhfr.redface2.core.network

import fr.forumhfr.redface2.core.model.search.SearchDateFilter
import fr.forumhfr.redface2.core.model.search.SearchTextScope
import java.time.LocalDate
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class TopicSearchFormTest {

    @Test
    fun `encodes the date and range in form order for each date filter`() {
        val today = LocalDate.of(2026, 5, 22)
        val cases = listOf(
            SearchDateFilter.All to "jour=22&mois=5&annee=2026&resSearch=20&daterange=2",
            SearchDateFilter.From(LocalDate.of(2025, 1, 9)) to "jour=9&mois=1&annee=2025&resSearch=20&daterange=1",
            SearchDateFilter.On(LocalDate.of(2024, 2, 29)) to "jour=29&mois=2&annee=2024&resSearch=20&daterange=0",
        )

        for ((filter, dateParameters) in cases) {
            val url = "https://example.com/".toHttpUrl().newBuilder()
                .addTopicSearchForm(
                    query = "kotlin coroutines",
                    date = today,
                    textScope = SearchTextScope.TitlesAndPosts,
                    pseudo = null,
                    dateFilter = filter,
                )
                .build()

            assertEquals(
                filter.toString(),
                "orderSearch=0&config=hfr.inc&pseud=&search=kotlin%20coroutines&titre=3" +
                    "&$dateParameters&subcat=0&searchtype=1&trash=0&trash_post=0&moderation=0",
                url.encodedQuery,
            )
        }
    }
}
