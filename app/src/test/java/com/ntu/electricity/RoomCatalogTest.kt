package com.ntu.electricity

import com.ntu.electricity.data.local.entity.QueryHistoryEntity
import com.ntu.electricity.data.model.Dormitory
import com.ntu.electricity.data.model.QueryTarget
import com.ntu.electricity.data.model.RoomCatalog
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class RoomCatalogTest {
    private val catalog = RoomCatalog.parse(File("src/main/assets/ntu_electricity_rooms.json").readText())

    @Test
    fun resolveOnlyFullMatches() {
        val room = Dormitory("啬园校区", "3号楼", "3101")
        assertEquals(QueryTarget(room, "2", "3", "3001"), catalog.resolve(room))
        assertNull(catalog.resolve(room.copy(campus = "不存在")))
        assertNull(catalog.resolve(room.copy(building = "1号楼")))
        assertNull(catalog.resolve(room.copy(room = "")))
        assertTrue(catalog.rooms("", "").isEmpty())
        val buildings = catalog.buildings("啬园校区")
        assertTrue(buildings.indexOf("2号楼") < buildings.indexOf("10号楼"))
    }

    @Test
    fun allBundledRoomsAreSelectable() {
        assertEquals(3, catalog.campusNames.size)
        var roomCount = 0
        var buildingCount = 0
        for (campus in catalog.campusNames) {
            for (building in catalog.buildings(campus)) {
                buildingCount++
                for (name in catalog.rooms(campus, building)) {
                    roomCount++
                    val room = Dormitory(campus, building, name)
                    assertEquals(room, catalog.resolve(room)?.dormitory)
                }
            }
        }
        assertEquals(74, buildingCount)
        assertEquals(11607, roomCount)
    }

    @Test
    fun doNotMixReadingsAcrossCampuses() {
        val room = Dormitory("啬园校区", "3号楼", "3101")
        val record = QueryHistoryEntity(
            date = "2026-01-01", time = "12:00:00", electricity = "15.35",
            campus = room.campus, building = room.building, room = room.room
        )
        assertTrue(room.matches(record))
        assertFalse(room.matches(record.copy(campus = "启秀校区")))
        assertFalse(room.matches(record.copy(building = "1号楼")))
        assertFalse(room.matches(record.copy(room = "3103")))
    }
}
