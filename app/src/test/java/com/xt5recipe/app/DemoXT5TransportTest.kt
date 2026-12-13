package com.xt5recipe.app

import com.xt5recipe.app.camera.transport.DemoXT5Transport
import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.FilmSimulation
import com.xt5recipe.app.domain.model.Recipe
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoXT5TransportTest {

    @Test
    fun demoTransportConnectsReadsAll7SlotsAndWritesSlot() = runTest {
        val transport = DemoXT5Transport()
        val devices = transport.scanDevices()
        assertEquals(1, devices.size)

        val info = transport.connect(devices.first()).getOrThrow()
        assertEquals("FUJIFILM X-T5", info.modelName)
        assertEquals(7, info.supportedSlotCount)

        val allSlots = transport.readAllSlots().getOrThrow()
        assertEquals(7, allSlots.size)
        assertTrue(allSlots.containsKey(CameraSlot.C1))
        assertTrue(allSlots.containsKey(CameraSlot.C7))

        val customRecipe = Recipe(
            name = "Istanbul Chrome",
            filmSimulation = FilmSimulation.CLASSIC_CHROME,
            wbShiftRed = 3,
            wbShiftBlue = -5,
            highlightTone = 1.5f,
            shadowTone = 2.0f
        )
        val written = transport.writeSlot(CameraSlot.C4, customRecipe).getOrThrow()
        assertEquals(CameraSlot.C4, written.slot)
        assertEquals("Istanbul Chrome", written.recipe.name)

        val reread = transport.readSlot(CameraSlot.C4).getOrThrow()
        assertEquals(FilmSimulation.CLASSIC_CHROME, reread.recipe.filmSimulation)
        assertEquals(3, reread.recipe.wbShiftRed)
        assertEquals(-5, reread.recipe.wbShiftBlue)
        assertEquals(1.5f, reread.recipe.highlightTone, 0.01f)

        transport.disconnect()
    }
}
