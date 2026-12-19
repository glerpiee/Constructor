package com.bot.telegram.constructor

import com.bot.telegram.constructor.ui.theme.DockModuleTab
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationTest {
    @Test fun fixedDestinations() {
        assertEquals(listOf("Боты", "Чат", "Плагины", "Настройки"), DockModuleTab.entries.map { it.title(true) })
        assertEquals(listOf("Bots", "Chat", "Plugins", "Settings"), DockModuleTab.entries.map { it.title(false) })
    }
}
