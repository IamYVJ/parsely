package dev.parsely.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenTest {
    @Test fun everyScreenComesBackFromItsKey() {
        val screens = listOf(
            Screen.Home, Screen.Senders, Screen.Combined, Screen.Search, Screen.Labels, Screen.Subscriptions,
            Screen.Settings, Screen.Faqs, Screen.Support,
            Screen.CategoryDetail("3f0c-12"), Screen.CategoryDetail("home"),
        )
        assertEquals(screens, screens.map { Screen.parse(it.key) })
    }

    @Test fun anUnknownKeyIsHome() {
        assertEquals(Screen.Home, Screen.parse("gone"))
    }
}
