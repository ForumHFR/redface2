package fr.forumhfr.redface2.feature.topic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.AccentPreset
import fr.forumhfr.redface2.core.domain.preferences.ThemeAccent
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.model.Poll
import fr.forumhfr.redface2.core.model.PollOption
import fr.forumhfr.redface2.core.model.write.PollVoteChoice
import fr.forumhfr.redface2.core.model.write.PollVoteForm
import fr.forumhfr.redface2.core.ui.RedfaceTheme
import fr.forumhfr.redface2.testing.captureRoboImage
import java.time.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #779/#1170 — screenshot verification and visual review of poll card states in the three static colour schemes,
 * plus the results in the generated blue scheme (#1399). The 29 PNG files are versioned references.
 *
 *     ./scripts/docker-dev.sh ./gradlew :feature:topic:testDebugUnitTest \
 *         --tests '*TopicPollVoteRoborazziTest*' --console=plain --no-daemon
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-rFR-w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class TopicPollVoteRoborazziTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun pollVoteLight() = captureTheme(darkTheme = false, amoledTheme = false, suffix = "light")

    @Test
    fun pollVoteDark() = captureTheme(darkTheme = true, amoledTheme = false, suffix = "dark")

    @Test
    fun pollVoteAmoled() = captureTheme(darkTheme = true, amoledTheme = true, suffix = "amoled")

    // #1399 — a generated scheme: its roles do not come from the hand-written palettes above.
    @Test
    fun pollResultsBlueLight() = captureTheme(
        darkTheme = false,
        amoledTheme = false,
        suffix = "blue_light",
        accent = AccentPreset.BLUE,
        scenarios = listOf(PollScenario.ManyOptions),
    )

    @Test
    fun pollResultsBlueDark() = captureTheme(
        darkTheme = true,
        amoledTheme = false,
        suffix = "blue_dark",
        accent = AccentPreset.BLUE,
        scenarios = listOf(PollScenario.ManyOptions),
    )

    private fun captureTheme(
        darkTheme: Boolean,
        amoledTheme: Boolean,
        suffix: String,
        accent: AccentPreset? = null,
        scenarios: List<PollScenario> = PollScenario.entries,
    ) {
        val scenario = mutableStateOf(scenarios.first())
        compose.setContent {
            RedfaceTheme(
                darkTheme = darkTheme,
                amoledTheme = amoledTheme,
                themeColorPreferences = accent?.let { ThemeColorPreferences(accent = ThemeAccent.Preset(it)) },
                dynamicColor = false,
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    Box(modifier = Modifier.width(360.dp).padding(12.dp)) {
                        val content = scenario.value.content()
                        TopicPollCard(
                            poll = content.poll,
                            pollVote = content.pollVote?.let { TopicPollVoteUi(it) },
                            revealed = true,
                            onExpansionChanged = {},
                        )
                    }
                }
            }
        }

        scenarios.forEach { next ->
            compose.runOnIdle { scenario.value = next }
            compose.waitForIdle()
            compose.onRoot().captureRoboImage(
                filePath = "src/test/screenshots/topic_poll_vote_${next.fileName}_$suffix.png",
            )
        }
    }

    private fun PollScenario.content(): PollContent = when (this) {
        PollScenario.MonoIdle -> {
            val form = pollForm(multipleChoice = false)
            PollContent(
                poll = votingPoll(form),
                pollVote = PollVoteUiState(form, selectedChoices = setOf(form.choices[0])),
            )
        }
        PollScenario.BlankVoteIdle -> {
            val form = pollForm(multipleChoice = false)
            PollContent(
                poll = votingPoll(form).copy(expiresAt = EXPIRATION),
                pollVote = PollVoteUiState(form),
            )
        }
        PollScenario.MultiIdle -> {
            val form = pollForm(multipleChoice = true, maxSelections = 2)
            PollContent(
                poll = votingPoll(form),
                pollVote = PollVoteUiState(form, selectedChoices = form.choices.take(2).toSet()),
            )
        }
        PollScenario.Submitting -> {
            val form = pollForm(multipleChoice = false)
            PollContent(
                poll = votingPoll(form),
                pollVote = PollVoteUiState(
                    form = form,
                    selectedChoices = setOf(form.choices[1]),
                    phase = PollVotePhase.Submitting,
                ),
            )
        }
        PollScenario.Results -> PollContent(
            poll = Poll(
                question = QUESTION,
                options = listOf(
                    PollOption("Kotlin", votes = 8, percentage = 66.7f),
                    PollOption("Java", votes = 3, percentage = 25f),
                    PollOption("Rust", votes = 1, percentage = 8.3f),
                ),
                multipleChoice = false,
                totalVotes = 12,
                hasVoted = true,
                resultsAvailable = true,
                maxSelections = 1,
            ),
            pollVote = null,
        )
        PollScenario.ResultsWithBlank -> PollContent(
            poll = Poll(
                question = QUESTION,
                options = listOf(
                    PollOption("Kotlin", votes = 18, percentage = 60f),
                    PollOption("Java", votes = 7, percentage = 23.3f),
                    PollOption("Rust", votes = 2, percentage = 6.7f),
                    PollOption("Compose Multiplatform", votes = 1, percentage = 3.3f),
                ),
                multipleChoice = false,
                totalVotes = 30,
                hasVoted = true,
                resultsAvailable = true,
                maxSelections = 1,
                blankVotes = 2,
            ),
            pollVote = null,
        )
        PollScenario.ClosedResults -> PollContent(
            poll = Poll(
                question = QUESTION,
                options = listOf(
                    PollOption("Kotlin", votes = 8, percentage = 61.5f),
                    PollOption("Java", votes = 4, percentage = 30.8f),
                ),
                multipleChoice = false,
                totalVotes = 13,
                hasVoted = true,
                resultsAvailable = true,
                maxSelections = 1,
                closed = true,
                expiresAt = EXPIRATION,
                blankVotes = 1,
            ),
            pollVote = null,
        )
        PollScenario.ManyOptions -> PollContent(
            poll = Poll(
                question = "Quels sont vos trois langages préférés en 2026 ?",
                options = listOf(
                    PollOption("1. Ada", votes = 4, percentage = 8f),
                    PollOption("2. C", votes = 4, percentage = 8f),
                    PollOption("3. Kotlin", votes = 12, percentage = 24f),
                    PollOption("4. Go", votes = 5, percentage = 10f),
                    PollOption(
                        "5. Un langage maison dont le nom est si long qu'il ne tient pas sur deux lignes " +
                            "dans un téléphone tenu à la verticale, même en écrivant petit",
                        votes = 7,
                        percentage = 14f,
                    ),
                    PollOption("6. Java", votes = 2, percentage = 4f),
                    PollOption("7. Python", votes = 5, percentage = 10f),
                    PollOption("8. Rust", votes = 8, percentage = 16f),
                    PollOption("9. Swift", votes = 2, percentage = 4f),
                    PollOption("10. Zig", votes = 1, percentage = 2f),
                ),
                multipleChoice = true,
                totalVotes = 55,
                hasVoted = true,
                resultsAvailable = true,
                maxSelections = 3,
                expiresAt = EXPIRATION,
                blankVotes = 5,
            ),
            pollVote = null,
        )
        PollScenario.WithoutToken -> {
            val form = pollForm(multipleChoice = false).copy(hashCheck = "")
            PollContent(poll = votingPoll(form), pollVote = PollVoteUiState(form))
        }
    }

    private fun pollForm(
        multipleChoice: Boolean,
        maxSelections: Int? = if (multipleChoice) 2 else 1,
    ): PollVoteForm = PollVoteForm(
        hashCheck = "0123456789abcdef0123456789abcdef",
        hiddenFields = mapOf("cat" to "13", "page" to "1", "numeropost" to "84540"),
        choices = listOf("Kotlin", "Java", "Rust").mapIndexed { index, label ->
            PollVoteChoice(
                id = "sond${index + 1}",
                name = if (multipleChoice) "reponse${index + 1}" else "reponse",
                value = if (multipleChoice) "1" else "${index + 1}",
                label = label,
            )
        },
        multipleChoice = multipleChoice,
        maxSelections = maxSelections,
    )

    private fun votingPoll(form: PollVoteForm): Poll = Poll(
        question = QUESTION,
        options = form.choices.map { PollOption(it.label, votes = 0, percentage = 0f) },
        multipleChoice = form.multipleChoice,
        totalVotes = 0,
        hasVoted = false,
        resultsAvailable = false,
        maxSelections = form.maxSelections,
    )

    private data class PollContent(
        val poll: Poll,
        val pollVote: PollVoteUiState?,
    )

    private enum class PollScenario(val fileName: String) {
        MonoIdle("mono_idle"),
        BlankVoteIdle("blank_vote_idle"),
        MultiIdle("multi_idle"),
        Submitting("submitting"),
        Results("results_read_only"),
        ResultsWithBlank("results_bars_blank"),
        ClosedResults("closed_results"),
        ManyOptions("results_many_options"),
        WithoutToken("without_token_read_only"),
    }

    private companion object {
        const val QUESTION = "Quel langage préférez-vous ?"
        val EXPIRATION: LocalDateTime = LocalDateTime.of(2026, 8, 30, 18, 45)
    }
}
