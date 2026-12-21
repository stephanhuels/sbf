package com.sbf.app.training

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class SessionStore(
    private val context: Context,
    preferenceName: String = "sbf_training_sessions"
) {
    private val preferences = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)

    fun load(section: Section): Session? {
        val encoded = preferences.getString(section.name, null) ?: return null
        val root = JSONObject(encoded)
        require(root.getInt("version") == 1 && root.getString("section") == section.name) {
            "Ungültiger gespeicherter Trainingsstand"
        }
        val questionIds = root.getJSONArray("questionIds").intList()
        val orderObject = root.getJSONObject("answerOrders")
        val answerObject = root.getJSONObject("answers")
        val session = Session(
            section = section,
            questionIds = questionIds,
            answerOrders = orderObject.keys().asSequence().associate { key ->
                key.toInt() to orderObject.getJSONArray(key).stringList()
            },
            answers = answerObject.keys().asSequence().associate { key ->
                key.toInt() to answerObject.getString(key)
            },
            index = root.getInt("index"),
            phase = Phase.valueOf(root.getString("phase"))
        )
        TrainingEngine.validateSession(session, CatalogueLoader.load(context))
        return session
    }

    fun save(session: Session): Boolean {
        val orders = JSONObject()
        session.answerOrders.forEach { (id, order) -> orders.put(id.toString(), JSONArray(order)) }
        val answers = JSONObject()
        session.answers.forEach { (id, answer) -> answers.put(id.toString(), answer) }
        val root = JSONObject()
            .put("version", 1)
            .put("section", session.section.name)
            .put("questionIds", JSONArray(session.questionIds))
            .put("answerOrders", orders)
            .put("answers", answers)
            .put("index", session.index)
            .put("phase", session.phase.name)
        return preferences.edit().putString(session.section.name, root.toString()).commit()
    }

    fun clear(section: Section): Boolean = preferences.edit().remove(section.name).commit()

    private fun JSONArray.intList(): List<Int> = (0 until length()).map { getInt(it) }
    private fun JSONArray.stringList(): List<String> = (0 until length()).map { getString(it) }
}
