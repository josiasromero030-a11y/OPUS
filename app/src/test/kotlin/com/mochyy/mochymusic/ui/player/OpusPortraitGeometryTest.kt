package com.mochyy.mochymusic.ui.player

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpusPortraitGeometryTest {
    @Test
    fun referenceViewportPlacesCenteredSquareAtReferenceTop() {
        val width = 393.dp
        val height = (1536f * width.value / 694f).dp
        val cover = opusPortraitCover(width, height, 24.dp, 24.dp, 1f)

        assertEquals(24f, cover.x.value, 0.01f)
        assertEquals((height * (265f / 1536f)).value, cover.y.value, 0.01f)
        assertEquals(cover.width, cover.height)
        assertEquals(width / 2, cover.x + cover.width / 2)
    }

    @Test
    fun smallerViewportAndLargeTextReduceTheSquareToReserveControlsRoom() {
        val normal = opusPortraitCover(360.dp, 700.dp, 24.dp, 24.dp, 1f)
        val largerText = opusPortraitCover(360.dp, 700.dp, 24.dp, 24.dp, 2f)

        assertTrue(largerText.width < normal.width)
        assertTrue(largerText.y + largerText.height < normal.y + normal.height)
    }
}
