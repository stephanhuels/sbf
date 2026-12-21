package com.sbf.app.training

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object CatalogueLoader {
    private val imagePath = Regex("catalogue_images/[a-zA-Z0-9_.-]+\\.png")
    private val imageToken = Regex("\\[\\[image:(catalogue_images/[a-zA-Z0-9_.-]+\\.png)]]")

    fun load(context: Context): List<Question> {
        val source = context.assets.open("catalogue.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val root = JSONObject(source)
        require(root.getInt("version") == 1 && root.getString("source").isNotBlank()) {
            "Ungültige Katalogversion"
        }
        val items = root.getJSONArray("questions")
        val questions = (0 until items.length()).map { index ->
            val item = items.getJSONObject(index)
            val id = item.getInt("id")
            val section = when (id) {
                in 1..72 -> Section.BASIS
                in 73..253 -> Section.BINNEN
                in 254..300 -> Section.SEGELN
                else -> throw IllegalArgumentException("Ungültige Fragennummer: $id")
            }
            require(item.getString("section") == section.name) { "Ungültiger Fragenbereich: $id" }
            val text = item.getString("text")
            val images = readImages(context, item.getJSONArray("images"), text)
            val answerArray = item.getJSONArray("answers")
            val answers = (0 until answerArray.length()).map { answerIndex ->
                val answer = answerArray.getJSONObject(answerIndex)
                val answerText = answer.getString("text")
                Answer(
                    answer.getString("id"),
                    answerText,
                    readImages(context, answer.getJSONArray("images"), answerText)
                )
            }
            require(answers.size == 4 && answers.map { it.id }.toSet() == setOf("a", "b", "c", "d")) {
                "Ungültige Antworten für Frage $id"
            }
            require(item.getString("correctAnswerId") == "a") { "Ungültiger Lösungsschlüssel für Frage $id" }
            Question(id, section, text, images, answers, "a")
        }
        require(questions.map { it.id }.sorted() == (1..300).toList()) {
            "Der Fragenkatalog ist unvollständig oder enthält doppelte Fragen"
        }
        return questions
    }

    private fun readImages(context: Context, array: JSONArray, text: String): List<String> {
        require(text.isNotBlank()) { "Leerer Fragentext oder Antworttext" }
        val tokens = imageToken.findAll(text).map { it.groupValues[1] }.toList()
        require(!imageToken.replace(text, "").contains("[[image:")) { "Ungültiges Bild im Fragentext" }
        val paths = (0 until array.length()).map { array.getString(it) }
        (paths + tokens).forEach { path ->
            require(imagePath.matches(path)) { "Ungültiger Bildpfad: $path" }
            context.assets.open(path).use { require(it.read() >= 0) { "Leeres Bild: $path" } }
        }
        return paths
    }
}
