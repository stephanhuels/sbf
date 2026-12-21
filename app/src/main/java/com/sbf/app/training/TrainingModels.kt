package com.sbf.app.training

enum class Section { BASIS, BINNEN, SEGELN }

data class Answer(
    val id: String,
    val text: String,
    val images: List<String>
)

data class Question(
    val id: Int,
    val section: Section,
    val text: String,
    val images: List<String>,
    val answers: List<Answer>,
    val correctAnswerId: String
)

enum class Phase { ANSWERING, FEEDBACK, FINISHED }

data class Session(
    val section: Section,
    val questionIds: List<Int>,
    val answerOrders: Map<Int, List<String>>,
    val answers: Map<Int, String>,
    val index: Int,
    val phase: Phase
)
