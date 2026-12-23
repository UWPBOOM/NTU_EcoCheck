package com.ntu.electricity.portal

import com.ntu.electricity.data.model.QueryTarget
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The only values passed to the page are the requested room and the query stage. */
class QueryScript(source: String, target: QueryTarget) {
    private val invocation = source.trim() + "(" + Json.encodeToString(
        listOf(
            target.campusId, target.buildingId, target.roomId,
            target.dormitory.campus, target.dormitory.building, target.dormitory.room
        )
    ) + ","

    fun step(stage: String) = invocation + Json.encodeToString(stage) + ")"

    companion object {
        fun response(raw: String?): String? = raw?.takeIf { it.length < 512 }?.let {
            runCatching { Json.decodeFromString<String>(it) }.getOrNull()
        }
    }
}
