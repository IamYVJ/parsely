package dev.parsely.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.TimeZone

class MessageTimeTest {
    private val india = TimeZone.getTimeZone("Asia/Kolkata")
    private val minute = 60_000L
    private val hour = 60 * minute
    private val received = 1_798_000_000_000L
    private fun lateBy(millis: Long, zone: TimeZone = india) = messageTime(received, received - millis, zone)

    @Test fun aLateMessageCountsWhenItWasSent() {
        for (d in listOf(3 * minute, 9 * hour, 3 * 24 * hour)) assertEquals(received - d, lateBy(d))
    }

    @Test fun aSentTimeThatCannotBeRightIsLeftAlone() {
        assertEquals(received, messageTime(received, 0, india)) // not given
        assertEquals(received, lateBy(20_000)) // clocks differ a little
        assertEquals(received, lateBy(-3 * hour)) // sent after it came
        assertEquals(received, lateBy(400 * 24 * hour))
    }

    @Test fun localTimeGivenAsUtcIsNotADelay() {
        assertEquals(received, lateBy(5 * hour + 30 * minute + 4_000))
        assertEquals(received - 5 * hour, lateBy(5 * hour))
        assertEquals(received, lateBy(5 * hour, TimeZone.getTimeZone("GMT-5")))
        assertEquals(received - 5 * minute, lateBy(5 * minute, TimeZone.getTimeZone("UTC")))
    }

    @Test fun theKeyDoesNotMoveWithTheTime() {
        val m = Sms(1, "AD-HDFCBK-S", "Rs 100 debited", received)
        assertEquals(m.key, m.copy(date = received - 9 * hour).key)
        assertNotEquals(m.key, m.copy(received = received - 9 * hour).key)
    }

    @Test fun aLateMessageIsStillTheOneThatWasSaved() {
        val m = Sms(1, "AD-HDFCBK-S", "Rs 100 debited", received - 9 * hour, received)
        val saved = m.copy(id = -1)
        assertEquals(listOf(m), withSaved(listOf(m), listOf(saved)))
        // Also when it was saved with another time, such as in another time zone.
        assertEquals(listOf(m), withSaved(listOf(m), listOf(saved.copy(date = received))))
        assertEquals(listOf(saved), withSaved(emptyList(), listOf(saved)))
    }
}
