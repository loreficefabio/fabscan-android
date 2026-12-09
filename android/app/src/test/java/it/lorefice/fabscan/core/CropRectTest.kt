package it.lorefice.fabscan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CropRectTest {
    @Test
    fun toPdfBoxConvertsTopLeftFractionsToBottomLeftOrigin() {
        val box = CropRect(0.1f, 0.2f, 0.6f, 0.7f).toPdfBox(600f, 800f)
        assertEquals(60f, box.x, 0.01f)
        assertEquals(240f, box.y, 0.01f)
        assertEquals(300f, box.width, 0.01f)
        assertEquals(400f, box.height, 0.01f)
    }

    @Test
    fun toPdfBoxFullPage() {
        val box = CropRect(0f, 0f, 1f, 1f).toPdfBox(600f, 800f)
        assertEquals(0f, box.x, 0.01f)
        assertEquals(0f, box.y, 0.01f)
        assertEquals(600f, box.width, 0.01f)
        assertEquals(800f, box.height, 0.01f)
    }

    @Test
    fun toPdfBoxBottomRightCorner() {
        val box = CropRect(0.5f, 0.5f, 1f, 1f).toPdfBox(600f, 800f)
        assertEquals(300f, box.x, 0.01f)
        assertEquals(0f, box.y, 0.01f)
        assertEquals(300f, box.width, 0.01f)
        assertEquals(400f, box.height, 0.01f)
    }

    @Test
    fun exactlyFivePercentIsAllowed() {
        CropRect(0.5f, 0.5f, 0.55f, 0.55f)
    }

    @Test
    fun rejectsInvertedCorners() {
        assertThrows(IllegalArgumentException::class.java) { CropRect(0.6f, 0f, 0.1f, 1f) }
        assertThrows(IllegalArgumentException::class.java) { CropRect(0f, 0.7f, 1f, 0.2f) }
    }

    @Test
    fun rejectsTooNarrow() {
        assertThrows(IllegalArgumentException::class.java) { CropRect(0f, 0f, 0.04f, 1f) }
    }

    @Test
    fun rejectsTooShort() {
        assertThrows(IllegalArgumentException::class.java) { CropRect(0f, 0f, 1f, 0.04f) }
    }

    @Test
    fun rejectsFractionsOutsidePage() {
        assertThrows(IllegalArgumentException::class.java) { CropRect(-0.1f, 0f, 1f, 1f) }
        assertThrows(IllegalArgumentException::class.java) { CropRect(0f, 0f, 1.1f, 1f) }
        assertThrows(IllegalArgumentException::class.java) { CropRect(0f, -0.1f, 1f, 1f) }
        assertThrows(IllegalArgumentException::class.java) { CropRect(0f, 0f, 1f, 1.1f) }
    }
}
