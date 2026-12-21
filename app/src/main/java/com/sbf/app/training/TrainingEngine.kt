package com.sbf.app.training

import kotlin.random.Random

object TrainingEngine {
    fun start(section: Section, questions: List<Question>, random: Random): Session {
        val selected = questions.filter { it.section == section }
        require(selected.isNotEmpty()) { "Section contains no questions" }
        require(selected.map { it.id }.toSet().size == selected.size) { "Duplicate questions" }
        selected.forEach { question ->
            val ids = question.answers.map { it.id }
            require(ids.size == 4 && ids.toSet().size == 4 && question.correctAnswerId in ids) {
                "Invalid answers for question ${question.id}"
            }
        }
        return Session(
            section = section,
            questionIds = selected.map { it.id }.shuffled(random),
            answerOrders = selected.associate { question ->
                question.id to question.answers.map { it.id }.shuffled(random)
            },
            answers = emptyMap(),
            index = 0,
            phase = Phase.ANSWERING
        )
    }

    fun select(session: Session, question: Question, answerId: String): Session {
        if (session.phase == Phase.FEEDBACK) return session
        require(session.phase == Phase.ANSWERING) { "Session is not accepting answers" }
        require(session.questionIds.getOrNull(session.index) == question.id) { "Wrong question" }
        require(question.section == session.section) { "Wrong section" }
        require(answerId in session.answerOrders.getValue(question.id)) { "Unknown answer" }
        require(question.answers.any { it.id == answerId }) { "Unknown answer" }
        require(question.id !in session.answers) { "Question already answered" }
        return session.copy(answers = session.answers + (question.id to answerId), phase = Phase.FEEDBACK)
    }

    fun advance(session: Session): Session {
        require(session.phase == Phase.FEEDBACK) { "No answer to advance from" }
        require(session.questionIds.getOrNull(session.index) in session.answers) { "Answer missing" }
        return if (session.index == session.questionIds.lastIndex) {
            session.copy(phase = Phase.FINISHED)
        } else {
            session.copy(index = session.index + 1, phase = Phase.ANSWERING)
        }
    }

    fun score(session: Session, questions: List<Question>): Pair<Int, Int> {
        val byId = questions.associateBy { it.id }
        val correct = session.answers.count { (questionId, answerId) ->
            val question = requireNotNull(byId[questionId]) { "Unknown question $questionId" }
            question.correctAnswerId == answerId
        }
        return correct to session.answers.size - correct
    }

    fun validateSession(session: Session, catalogue: List<Question>) {
        val questions = catalogue.filter { it.section == session.section }.associateBy { it.id }
        require(session.questionIds.size == questions.size && session.questionIds.toSet() == questions.keys) {
            "Gespeicherte Fragen passen nicht zum Katalog"
        }
        require(session.answerOrders.keys == questions.keys) { "Gespeicherte Antwortreihenfolge ist ungültig" }
        session.answerOrders.forEach { (id, order) ->
            require(order.size == 4 && order.toSet() == questions.getValue(id).answers.map { it.id }.toSet()) {
                "Gespeicherte Antwortreihenfolge ist ungültig"
            }
        }
        require(session.index in session.questionIds.indices) { "Ungültiger gespeicherter Fortschritt" }
        val answeredCount = when (session.phase) {
            Phase.ANSWERING -> session.index
            Phase.FEEDBACK -> session.index + 1
            Phase.FINISHED -> {
                require(session.index == session.questionIds.lastIndex) { "Ungültiges Trainingsergebnis" }
                session.questionIds.size
            }
        }
        require(session.answers.keys == session.questionIds.take(answeredCount).toSet()) {
            "Gespeicherte Antworten sind unvollständig"
        }
        session.answers.forEach { (id, answer) ->
            require(answer in session.answerOrders.getValue(id)) { "Ungültige gespeicherte Antwort" }
        }
    }
}
