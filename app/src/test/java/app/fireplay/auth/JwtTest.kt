package app.fireplay.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class JwtTest {
    private val decode: (String) -> ByteArray = { Base64.getUrlDecoder().decode(it) }

    private fun token(payload: String): String {
        val enc = Base64.getUrlEncoder().withoutPadding()
        return enc.encodeToString("""{"alg":"none"}""".toByteArray()) + "." +
            enc.encodeToString(payload.toByteArray()) + ".sig"
    }

    @Test fun readsExpiryAndSubject() {
        val t = token("""{"sub":"client/1823c31f7d3","exp":1796765829}""")
        assertEquals(1796765829L, Jwt.expiry(t, decode))
        assertEquals("client/1823c31f7d3", Jwt.subject(t, decode))
    }

    @Test fun distinguishesTemporaryFromUserTokens() {
        assertFalse(Jwt.isUserToken(token("""{"sub":"client/abc"}"""), decode))
        assertTrue(Jwt.isUserToken(token("""{"sub":"kp_0123456789"}"""), decode))
        assertFalse(Jwt.isUserToken("garbage", decode))
    }
}
