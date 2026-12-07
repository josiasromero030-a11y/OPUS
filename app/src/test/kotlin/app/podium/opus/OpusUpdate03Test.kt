package app.podium.opus

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.mochyy.mochymusic.ui.component.detail.featuredArtistsOf
import com.mochyy.mochymusic.ui.theme.DarkOpusScheme
import com.mochyy.mochymusic.ui.theme.LightOpusScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpusUpdate03Test {
    @Test fun bothThemesUseTheOriginalDarkAccentWithReadableInk() {
        val expected = Color(0xFF65B9F2)
        for (scheme in listOf(LightOpusScheme, DarkOpusScheme)) {
            assertEquals(expected, scheme.primary)
            val fill = scheme.primary.luminance() + 0.05f
            val ink = scheme.onPrimary.luminance() + 0.05f
            assertTrue("Accent ink must have 4.5:1 contrast", maxOf(fill, ink) / minOf(fill, ink) >= 4.5f)
        }
    }

    @Test fun albumOwnersAreExcludedByIdentityBeforeGuestRanking() {
        val credits = listOf(
            "owner" to "Shared name",
            "co-owner" to "Another artist",
            "owner" to "Alternative spelling",
            "guest" to "Shared name",
            "other-guest" to "Track owner",
            "guest" to "Shared name",
        )
        val album = featuredArtistsOf(
            credits, { it.first }, { it.second },
            limit = 2, excludedIds = setOf("owner", "co-owner"),
        )
        assertEquals(listOf("guest", "other-guest"), album.map { it.id })

        val playlist = featuredArtistsOf(credits, { it.first }, { it.second })
        assertEquals(setOf("owner", "co-owner", "guest", "other-guest"), playlist.map { it.id }.toSet())
    }
}
