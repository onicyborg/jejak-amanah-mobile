package id.jejakamanah.feature

import id.jejakamanah.data.repository.BoxPlaceOp
import id.jejakamanah.data.repository.BoxWithdrawOp
import id.jejakamanah.data.repository.OpType
import id.jejakamanah.data.repository.json
import id.jejakamanah.domain.model.BoxPhotoRef
import id.jejakamanah.feature.box.PlacementAction
import id.jejakamanah.feature.box.TripContext
import id.jejakamanah.feature.box.placementAction
import org.junit.Assert.assertEquals
import org.junit.Test

class BoxPlacementTest {
    private val none = TripContext(null, false)
    private val tripNotPicked = TripContext("trip-1", false)
    private val tripPicked = TripContext("trip-1", true)

    @Test fun `kotak gudang bisa dipasang tanpa perjalanan (FR-BOX-017)`() {
        assertEquals(PlacementAction.PLACE, placementAction("STORED", none))
        assertEquals(PlacementAction.PLACE, placementAction("STORED", tripPicked))
    }

    @Test fun `tarik atau pindah butuh perjalanan dan isi kotak tercatat dulu (BR-36)`() {
        assertEquals(PlacementAction.START_TRIP, placementAction("ACTIVE", none))
        assertEquals(PlacementAction.RECORD_PICKUP, placementAction("ACTIVE", tripNotPicked))
        assertEquals(PlacementAction.WITHDRAW_OR_MOVE, placementAction("ACTIVE", tripPicked))
    }

    @Test fun `kotak rusak, hilang, nonaktif tidak punya aksi penempatan`() {
        listOf("DAMAGED", "LOST", "INACTIVE").forEach { assertEquals(PlacementAction.NONE, placementAction(it, tripPicked)) }
    }

    @Test fun `antrean mengenali kotak dari setiap operasi penempatan`() {
        val place = BoxPlaceOp("box-1", "pl-1", "Toko Baru", "area-1", -3.4, 114.8, photos = listOf(BoxPhotoRef("POSITION", "m-1")))
        val placeJson = json.encodeToString(BoxPlaceOp.serializer(), place)
        assertEquals("box-1", OpType.boxIdOf(OpType.BOX_PLACE, placeJson))
        assertEquals("box-1", OpType.boxIdOf(OpType.BOX_MOVE, json.encodeToString(BoxPlaceOp.serializer(), place.copy(reason = "Pindah"))))
        assertEquals("box-2", OpType.boxIdOf(OpType.BOX_WITHDRAW, json.encodeToString(BoxWithdrawOp.serializer(), BoxWithdrawOp("box-2", "Tutup"))))
        assertEquals(null, OpType.boxIdOf("TRIP_START", "{\"tripId\":\"t\"}"))
    }

    @Test fun `isian pasang tersimpan utuh di antrean (kiriman ulang sama persis)`() {
        val op = BoxPlaceOp(
            "box-1", "pl-1", "Toko Baru", "area-1", -3.4, 114.8, accuracyM = 6.0, contactName = "Pak Ali",
            duplicateReason = "Kotak kedua", photos = listOf(BoxPhotoRef("POSITION", "m-1"), BoxPhotoRef("STOREFRONT", "m-2")), reason = "Pindah",
        )
        assertEquals(op, json.decodeFromString(BoxPlaceOp.serializer(), json.encodeToString(BoxPlaceOp.serializer(), op)))
    }
}
