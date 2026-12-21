package com.sbf.app.training

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogueAndStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferenceName = "sbf_training_instrumentation_test"

    @After
    fun cleanUp() {
        context.getSharedPreferences(preferenceName, 0).edit().clear().commit()
    }

    @Test
    fun realCatalogueHasAllSectionsAndReadableImages() {
        val questions = CatalogueLoader.load(context)
        assertEquals((1..300).toList(), questions.map { it.id }.sorted())
        assertEquals(72, questions.count { it.section == Section.BASIS })
        assertEquals(181, questions.count { it.section == Section.BINNEN })
        assertEquals(47, questions.count { it.section == Section.SEGELN })
        questions.forEach { question ->
            assertEquals(setOf("a", "b", "c", "d"), question.answers.map { it.id }.toSet())
            assertEquals("a", question.correctAnswerId)
            (question.images + question.answers.flatMap { it.images }).forEach { path ->
                context.assets.open(path).use { assertTrue(it.read() >= 0) }
            }
        }
    }

    @Test
    fun feedbackAndAnswerOrderSurviveStoreRecreation() {
        val questions = CatalogueLoader.load(context)
        val start = TrainingEngine.start(Section.BASIS, questions, Random(17))
        val question = questions.single { it.id == start.questionIds[start.index] }
        val feedback = TrainingEngine.select(start, question, question.correctAnswerId)
        assertTrue(SessionStore(context, preferenceName).save(feedback))
        val restored = SessionStore(context, preferenceName).load(Section.BASIS)
        assertEquals(feedback, restored)
        assertEquals(1 to 0, TrainingEngine.score(TrainingEngine.advance(restored!!), questions))
        assertNull(SessionStore(context, preferenceName).load(Section.BINNEN))
    }

    @Test
    fun corruptStoredSessionIsNotTreatedAsMissing() {
        context.getSharedPreferences(preferenceName, 0).edit().putString("BASIS", "{").commit()
        assertThrows(Exception::class.java) {
            SessionStore(context, preferenceName).load(Section.BASIS)
        }
    }
}
