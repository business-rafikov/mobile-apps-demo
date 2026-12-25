package com.businessdatamanager.core.ui.form

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/**
 * A draft of an existing row (`claude/data/common-db.md`, `drafts`): the form entries encoded by [FormDrafts] plus
 * named lists of IDs the screen keeps with them (e.g. the photo and clip changes that wait for Save). A draft of a new
 * row is the form entries alone.
 */
object DraftEnvelope {
    private val json = Json

    fun wrap(formJson: String, lists: Map<String, List<String>>): String = buildJsonObject {
        put(KEY_FORM, json.parseToJsonElement(formJson))
        put(KEY_LISTS, JsonObject(lists.mapValues { (_, ids) -> JsonArray(ids.map(::JsonPrimitive)) }))
    }.toString()

    /**
     * The form entries and the lists of a draft written by [wrap]; `null` for a draft without lists.
     *
     * @throws IllegalArgumentException when [draftJson] is not valid JSON
     */
    fun unwrap(draftJson: String): Pair<String, Map<String, List<String>>>? {
        val root = json.parseToJsonElement(draftJson) as? JsonObject
        val lists = root?.get(KEY_LISTS) as? JsonObject
        val form = root?.get(KEY_FORM) as? JsonObject
        return if (lists == null || form == null) {
            null
        } else {
            form.toString() to lists.mapValues { (_, ids) -> ids.jsonArray.map { it.jsonPrimitive.content } }
        }
    }

    private const val KEY_FORM = "form"
    private const val KEY_LISTS = "lists"
}
