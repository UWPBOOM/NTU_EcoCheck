package com.ntu.electricity.data.model

import com.ntu.electricity.data.local.entity.QueryHistoryEntity
import kotlinx.serialization.json.Json

data class Dormitory(val campus: String, val building: String, val room: String) {
    val label: String get() = "$campus · $building · $room"

    fun matches(record: QueryHistoryEntity): Boolean =
        record.campus == campus && record.building == building && record.room == room
}

data class QueryTarget(
    val dormitory: Dormitory,
    val campusId: String,
    val buildingId: String,
    val roomId: String
)

class RoomCatalog(private val campuses: Map<String, CampusData>) {
    val campusNames = campuses.keys.toList()

    fun buildings(campus: String): List<String> =
        sorted(campuses[campus]?.buildings?.keys.orEmpty())

    fun rooms(campus: String, building: String): List<String> =
        sorted(campuses[campus]?.buildings?.get(building)?.rooms?.keys.orEmpty())

    fun resolve(dormitory: Dormitory): QueryTarget? {
        val campus = campuses[dormitory.campus] ?: return null
        val building = campus.buildings[dormitory.building] ?: return null
        val roomId = building.rooms[dormitory.room] ?: return null
        if (listOf(campus.id, building.id, roomId).any { it.isBlank() }) return null
        return QueryTarget(dormitory, campus.id, building.id, roomId)
    }

    private fun sorted(names: Set<String>) = names.sortedWith(
        compareBy({ number.find(it)?.value?.toIntOrNull() ?: Int.MAX_VALUE }, { it })
    )

    companion object {
        private val number = Regex("""\d+""")
        private val json = Json { ignoreUnknownKeys = true }
        fun parse(source: String) = RoomCatalog(json.decodeFromString<RoomDataFile>(source).campusData)
    }
}
