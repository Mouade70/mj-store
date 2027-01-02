package mj.store.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/** v5.3: the masthead reserves the status-bar inset once, capped. */
class MjLayoutTest {
    @Test fun topInsetCapped() {
        assertEquals(36.dp, MjLayout.forWidth(400.dp, 0.dp, false, 80.dp).topPadding)
        assertEquals(24.dp, MjLayout.forWidth(400.dp, 0.dp, false, 24.dp).topPadding)
    }

    @Test fun hiddenBarReservesNothing() {
        // Immersive mode: inset 0 -> compact header sits at the top.
        assertEquals(0.dp, MjLayout.forWidth(400.dp, 0.dp, false, 0.dp).topPadding)
        assertEquals(0.dp, MjLayout.forWidth(400.dp, 0.dp, false, (-4).dp).topPadding)
    }
}
