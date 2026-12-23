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

    // The catalog is loaded off the UI thread. Do the sorting here, before the
    // first frame of a picker transition, and reuse the lists on the way back.
    private val buildingNames = campuses.mapValues { (_, campus) -> sorted(campus.buildings.keys) }
    private val roomNames = campuses.mapValues { (_, campus) ->
        campus.buildings.mapValues { (_, building) -> sorted(building.rooms.keys) }
    }

    fun buildings(campus: String): List<String> = buildingNames[campus].orEmpty()

    fun rooms(campus: String, building: String): List<String> =
        roomNames[campus]?.get(building).orEmpty()

    fun resolve(dormitory: Dormitory): QueryTarget? {
        val campus = campuses[dormitory.campus] ?: return null
        val building = campus.buildings[dormitory.building] ?: return null
        val roomId = building.rooms[dormitory.room] ?: return null
        if (listOf(campus.id, building.id, roomId).any { it.isBlank() }) return null
        return QueryTarget(dormitory, campus.id, building.id, roomId)
    }

    private fun sorted(names: Set<String>) = names
        .map { it to (number.find(it)?.value?.toIntOrNull() ?: Int.MAX_VALUE) }
        .sortedWith(compareBy({ it.second }, { it.first }))
        .map { it.first }

    companion object {
        private val number = Regex("""\d+""")
        private val json = Json { ignoreUnknownKeys = true }
        fun parse(source: String) = RoomCatalog(json.decodeFromString<RoomDataFile>(source).campusData)
    }
}
