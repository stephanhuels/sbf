package com.sbf.app.training

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrainingScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun homeOffersAllSections() {
        compose.setContent { HomeScreen(onSectionSelected = {}) }
        compose.onNodeWithContentDescription("SBF App-Symbol").assertIsDisplayed()
        compose.onNodeWithText("Basisfragen").assertExists()
        compose.onNodeWithText("Spezifische Fragen Binnen").assertExists()
        compose.onNodeWithText("Spezifische Fragen Segeln").assertExists()
    }

    @Test
    @SdkSuppress(minSdkVersion = 26)
    fun homeButtonHasWhiteBackgroundAndBlackText() {
        compose.setContent { HomeScreen(onSectionSelected = {}) }
        val pixels = compose.onNodeWithText("Basisfragen").captureToImage().toPixelMap()
        assertEquals(Color.White, pixels[pixels.width / 10, pixels.height / 2])
        val hasBlackText = (pixels.width / 5 until pixels.width * 4 / 5).any { x ->
            (pixels.height / 4 until pixels.height * 3 / 4).any { y ->
                pixels[x, y].luminance() < 0.1f
            }
        }
        assertTrue("Expected dark text inside the button", hasBlackText)
    }

    @Test
    fun selectionShowsFeedbackAndAdvancesAfterDelay() {
        val question = Question(
            1, Section.BASIS, "Testfrage", emptyList(),
            listOf("a", "b", "c", "d").map { Answer(it, it, emptyList()) }, "a"
        )
        var session by mutableStateOf(TrainingEngine.start(Section.BASIS, listOf(question), Random(1)))
        var advances = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QuestionScreen(
                session = session,
                question = question,
                busy = false,
                onAnswer = { session = TrainingEngine.select(session, question, it) },
                onAdvance = { advances++ }
            )
        }
        compose.onNodeWithText("Frage 1 von 1").assertExists()
        val correctPosition = session.answerOrders.getValue(1).indexOf("a")
        compose.onNodeWithText("${'A' + correctPosition}. a").performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Richtig!").assertExists()
        compose.mainClock.advanceTimeBy(3_100)
        compose.runOnIdle { assertEquals(1, advances) }
    }

    @Test
    fun resultsShowCorrectAndIncorrectTotals() {
        compose.setContent { ResultsScreen(Section.BASIS, 5, 2, {}, {}) }
        compose.onNodeWithText("Richtig beantwortet: 5").assertExists()
        compose.onNodeWithText("Falsch beantwortet: 2").assertExists()
        compose.onNodeWithText("Erneut trainieren").assertExists()
    }

    @Test
    fun nextQuestionStartsAtTopAfterScrolling() {
        val answers = listOf("a", "b", "c", "d").map { Answer(it, it, emptyList()) }
        val questions = listOf(
            Question(1, Section.BASIS, "Langer Fragentext ".repeat(120), emptyList(), answers, "a"),
            Question(2, Section.BASIS, "Nächste Frage", emptyList(), answers, "a")
        )
        var session by mutableStateOf(TrainingEngine.start(Section.BASIS, questions, Random(5)))
        val firstId = session.questionIds[0]
        val longQuestion = questions.single { it.id == 1 }
        if (firstId != 1) {
            session = session.copy(questionIds = session.questionIds.reversed())
        }
        val lastAnswer = session.answerOrders.getValue(1).last()
        compose.setContent {
            val question = questions.single { it.id == session.questionIds[session.index] }
            QuestionScreen(session, question, false, {}, {})
        }
        compose.onNodeWithText("D. $lastAnswer").performScrollTo()
        compose.runOnIdle {
            session = TrainingEngine.advance(TrainingEngine.select(session, longQuestion, "a"))
        }
        compose.onNodeWithText("Frage 2 von 2").assertIsDisplayed()
    }
}
