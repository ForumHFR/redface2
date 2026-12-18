package fr.forumhfr.redface2.core.network

import fr.forumhfr.redface2.core.model.search.SearchDateFilter
import fr.forumhfr.redface2.core.model.search.SearchTextScope
import java.time.LocalDate
import okhttp3.HttpUrl

private const val ORDER_BY_MATCHED_MESSAGE_DATE = "0"
private const val ORDER_BY_LAST_TOPIC_REPLY = "1"

/** Appends the search form fields between the category selector and pagination. */
internal fun HttpUrl.Builder.addTopicSearchForm(
    query: String,
    date: LocalDate,
    textScope: SearchTextScope,
    pseudo: String?,
    dateFilter: SearchDateFilter,
): HttpUrl.Builder {
    val orderSearch = if (textScope == SearchTextScope.TitlesOnly) {
        ORDER_BY_LAST_TOPIC_REPLY
    } else {
        ORDER_BY_MATCHED_MESSAGE_DATE
    }
    val (pivotDate, dateRange) = when (dateFilter) {
        SearchDateFilter.All -> date to "2"
        is SearchDateFilter.From -> dateFilter.date to "1"
        is SearchDateFilter.On -> dateFilter.date to "0"
    }
    return addQueryParameter("orderSearch", orderSearch)
        .addQueryParameter("config", "hfr.inc")
        .addQueryParameter("pseud", pseudo.orEmpty())
        .addQueryParameter("search", query)
        .addQueryParameter("titre", textScope.hfrTitreValue.toString())
        .addQueryParameter("jour", pivotDate.dayOfMonth.toString())
        .addQueryParameter("mois", pivotDate.monthValue.toString())
        .addQueryParameter("annee", pivotDate.year.toString())
        .addQueryParameter("resSearch", "20")
        .addQueryParameter("daterange", dateRange)
        .addQueryParameter("subcat", "0")
        .addQueryParameter("searchtype", "1")
        .addQueryParameter("trash", "0")
        .addQueryParameter("trash_post", "0")
        .addQueryParameter("moderation", "0")
}
