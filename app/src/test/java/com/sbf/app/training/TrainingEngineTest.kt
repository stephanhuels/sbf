package com.sbf.app.training

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class TrainingEngineTest {
    private fun question(id: Int, section: Section = Section.BASIS) = Question(
        id = id,
        section = section,
        text = "Frage $id",
        images = emptyList(),
        answers = listOf("a", "b", "c", "d").map { Answer(it, it, emptyList()) },
        correctAnswerId = "a"
    )

    @Test
    fun shuffledAnswerKeepsItsIdentityAndIsCountedOnce() {
        val question = question(1)
        val start = TrainingEngine.start(Section.BASIS, listOf(question), Random(7))
        assertEquals(setOf("a", "b", "c", "d"), start.answerOrders.getValue(1).toSet())
        val answered = TrainingEngine.select(start, question, "a")
        assertEquals(Phase.FEEDBACK, answered.phase)
        assertEquals(answered, TrainingEngine.select(answered, question, "b"))
        assertEquals(1 to 0, TrainingEngine.score(answered, listOf(question)))
    }

    @Test
    fun sessionIncludesEachQuestionFromSelectedSectionOnce() {
        val questions = listOf(question(1), question(2), question(3), question(73, Section.BINNEN))
        val session = TrainingEngine.start(Section.BASIS, questions, Random(17))
        assertEquals(3, session.questionIds.size)
        assertEquals(setOf(1, 2, 3), session.questionIds.toSet())
        session.answerOrders.values.forEach { order ->
            assertEquals(4, order.size)
            assertEquals(setOf("a", "b", "c", "d"), order.toSet())
        }
    }

    @Test
    fun advancesAndScoresCorrectAndIncorrectAnswers() {
        val questions = listOf(question(1), question(2))
        var session = TrainingEngine.start(Section.BASIS, questions, Random(9))
        val first = questions.single { it.id == session.questionIds[0] }
        val second = questions.single { it.id == session.questionIds[1] }
        session = TrainingEngine.advance(TrainingEngine.select(session, first, "b"))
        assertEquals(1, session.index)
        assertEquals(Phase.ANSWERING, session.phase)
        session = TrainingEngine.advance(TrainingEngine.select(session, second, "a"))
        assertEquals(Phase.FINISHED, session.phase)
        assertEquals(1 to 1, TrainingEngine.score(session, questions))
    }

    @Test
    fun rejectsInvalidQuestionAnswerAndTransitions() {
        val first = question(1)
        val second = question(2)
        val start = TrainingEngine.start(Section.BASIS, listOf(first), Random(1))
        assertThrows(IllegalArgumentException::class.java) {
            TrainingEngine.select(start, first, "z")
        }
        assertThrows(IllegalArgumentException::class.java) {
            TrainingEngine.select(start, second, "a")
        }
        assertThrows(IllegalArgumentException::class.java) {
            TrainingEngine.advance(start)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TrainingEngine.start(Section.SEGELN, listOf(first), Random(1))
        }
    }

    @Test
    fun restoredFeedbackIsValidButIncompleteAndCorruptProgressIsRejected() {
        val questions = listOf(question(1), question(2))
        val start = TrainingEngine.start(Section.BASIS, questions, Random(12))
        val current = questions.single { it.id == start.questionIds[0] }
        val feedback = TrainingEngine.select(start, current, "b")
        TrainingEngine.validateSession(feedback, questions)
        assertEquals(0 to 1, TrainingEngine.score(TrainingEngine.advance(feedback), questions))
        assertThrows(IllegalArgumentException::class.java) {
            TrainingEngine.validateSession(feedback.copy(answers = emptyMap()), questions)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TrainingEngine.validateSession(feedback.copy(questionIds = listOf(1, 1)), questions)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TrainingEngine.validateSession(
                feedback.copy(answerOrders = feedback.answerOrders + (current.id to listOf("a", "a", "b", "c"))),
                questions
            )
        }
    }
}
