package com.moryjin.moristore.core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.moryjin.moristore.core.model.MoriThemeMode
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import org.junit.Assert.assertTrue
import org.junit.Test

class MoriThemeContrastUnitTest {

    private fun ratio(fg: Color, bg: Color): Double =
        MoriSecurityPolicy.contrastRatio(
            fg.toArgb().toLong() and 0xFFFFFFFFL,
            bg.toArgb().toLong() and 0xFFFFFFFFL,
        )

    @Test
    fun allThemeTextAndTrustBadgePairsMeetWcagAa() {
        MoriThemeMode.entries.forEach { mode ->
            val c = moriColorsFor(mode)
            val textPairs = listOf(
                "foreground/background" to (c.foreground to c.background),
                "foreground/surface" to (c.foreground to c.surface),
                "muted/surface" to (c.muted to c.surface),
                "primary/surface" to (c.primary to c.surface),
                "onPrimary/primary" to (c.onPrimary to c.primary),
                "officialFg/officialBg" to (c.officialFg to c.officialBg),
                "externalFg/externalBg" to (c.externalFg to c.externalBg),
                "githubFg/githubBg" to (c.githubFg to c.githubBg),
                "error/surface" to (c.error to c.surface),
            )
            textPairs.forEach { (label, pair) ->
                val r = ratio(pair.first, pair.second)
                assertTrue("$mode: $label contrast was ${"%.2f".format(r)} (< 4.5:1)", r >= 4.5)
            }
            assertTrue("$mode: borderInteractive/surface >= 3.0", ratio(c.borderInteractive, c.surface) >= 3.0)
        }
    }
}
