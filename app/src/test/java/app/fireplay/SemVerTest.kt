package app.fireplay

import app.fireplay.data.SemVer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerTest {
    private fun v(s: String) = SemVer.parse(s)!!

    @Test fun parsesTagsAndVersionNames() {
        assertEquals(SemVer(0, 2, 0), v("v0.2.0"))
        assertEquals(SemVer(1, 10, 3, "beta.2"), v("1.10.3-beta.2"))
        assertEquals(SemVer(0, 2, 0, "debug"), v("0.2.0-debug"))
        assertNull(SemVer.parse("latest"))
        assertNull(SemVer.parse("1.2"))
    }

    @Test fun ordersNumerically() {
        assertTrue(v("0.10.0") > v("0.9.9"))
        assertTrue(v("1.0.0") > v("0.99.99"))
        assertTrue(v("0.2.1") > v("0.2.0"))
    }

    @Test fun releaseOutranksItsPrereleases() {
        assertTrue(v("0.2.0") > v("0.2.0-debug"))
        assertTrue(v("0.2.0") > v("0.2.0-rc.1"))
        assertTrue(v("0.2.0-rc.2") > v("0.2.0-rc.1"))
        assertTrue(v("0.2.0-rc.10") > v("0.2.0-rc.9"))
        assertEquals(0, v("v0.2.0").compareTo(v("0.2.0")))
    }
}
