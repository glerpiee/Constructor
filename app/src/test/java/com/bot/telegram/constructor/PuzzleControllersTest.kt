package com.bot.telegram.constructor

import androidx.compose.ui.geometry.Offset
import com.bot.telegram.constructor.model.BlockCategory
import com.bot.telegram.constructor.model.BotBlock
import com.bot.telegram.constructor.ui.studio.*
import org.junit.Assert.*
import org.junit.Test

class PuzzleControllersTest {

    @Test
    fun cameraController_pinchZoomAndPanAreIndependent() {
        val cam = CameraController(initialX = 0f, initialY = 0f, initialZoom = 1f)
        // Обычный свайп/панорамирование не меняет масштаб
        cam.panBy(120f, -80f)
        assertEquals(120f, cam.offsetX, 0.001f)
        assertEquals(-80f, cam.offsetY, 0.001f)
        assertEquals(1f, cam.zoom, 0.001f)

        // Разведение пальцев увеличивает масштаб вокруг курсора
        cam.zoomAt(1.25f, Offset(300f, 200f))
        assertEquals(1.25f, cam.zoom, 0.001f)

        // Сведение пальцев уменьшает масштаб
        cam.zoomAt(0.8f, Offset(300f, 200f))
        assertEquals(1.0f, cam.zoom, 0.001f)
    }

    @Test
    fun dragController_movesOnlyTargetTileAndPreservesOthers() {
        val b1 = BotBlock(id = "b1", title = "Start", posX = 100f, posY = 100f)
        val b2 = BotBlock(id = "b2", title = "Reply", posX = 400f, posY = 100f)
        val drag = DragController()

        drag.start("b1", setOf("b1"), listOf(b1, b2))
        drag.moveBy(setOf("b1"), 50f, 30f)
        val offsets = drag.finish()

        assertEquals(Offset(50f, 30f), offsets["b1"])
        assertNull(offsets["b2"])
    }

    @Test
    fun clipboardController_copyDoesNotPasteAndPastePreservesInternalLinks() {
        val b1 = BotBlock(id = "b1", title = "A", posX = 100f, posY = 100f, yesTargetId = "b2")
        val b2 = BotBlock(id = "b2", title = "B", posX = 100f, posY = 280f, yesTargetId = "external_b3")
        val b3 = BotBlock(id = "external_b3", title = "C", posX = 400f, posY = 280f)

        val clip = ClipboardController()
        val copiedCount = clip.copy(listOf(b1, b2, b3), setOf("b1", "b2"))
        assertEquals(2, copiedCount)
        assertEquals(2, clip.buffer.size)

        // Вставка в пустом месте (500, 400)
        val pasted = clip.buildPasteBatch(Offset(500f, 400f))
        assertEquals(2, pasted.size)
        assertNotEquals("b1", pasted[0].id)
        assertNotEquals("b2", pasted[1].id)
        assertEquals(500f, pasted[0].posX, 0.001f)
        assertEquals(400f, pasted[0].posY, 0.001f)
        assertEquals(580f, pasted[1].posY, 0.001f)
        // Внутренняя связь сохранена на новый ID, внешняя очищена
        assertEquals(pasted[1].id, pasted[0].yesTargetId)
        assertNull(pasted[1].yesTargetId)
    }

    @Test
    fun contextMenuController_hitsTileGroupAndCanvasAccurately() {
        val b1 = BotBlock(id = "b1", title = "Tile 1", posX = 100f, posY = 100f)
        val b2 = BotBlock(id = "b2", title = "Tile 2", posX = 500f, posY = 100f)
        val sel = SelectionController()
        val ctx = ContextMenuController()

        // ПКМ на плитке b1 -> TileMenu("b1"), НЕ Select All
        ctx.openAt(
            screenPos = Offset(150f, 150f),
            worldPos = Offset(150f, 150f),
            blocks = listOf(b1, b2),
            selectedIds = sel.selectedIds,
            cardWidth = 268f,
            cardHeight = 156f,
            onSelectSingle = { sel.selectSingle(it) }
        )
        assertTrue(ctx.target is ContextMenuTarget.TileMenu)
        assertEquals("b1", (ctx.target as ContextMenuTarget.TileMenu).blockId)
        assertEquals(setOf("b1"), sel.selectedIds)

        // ПКМ на пустом месте -> CanvasMenu
        ctx.openAt(
            screenPos = Offset(900f, 500f),
            worldPos = Offset(900f, 500f),
            blocks = listOf(b1, b2),
            selectedIds = sel.selectedIds,
            cardWidth = 268f,
            cardHeight = 156f,
            onSelectSingle = { sel.selectSingle(it) }
        )
        assertTrue(ctx.target is ContextMenuTarget.CanvasMenu)

        // ПКМ на выделенной группе -> GroupMenu
        sel.setSelection(setOf("b1", "b2"))
        ctx.openAt(
            screenPos = Offset(550f, 150f),
            worldPos = Offset(550f, 150f),
            blocks = listOf(b1, b2),
            selectedIds = sel.selectedIds,
            cardWidth = 268f,
            cardHeight = 156f,
            onSelectSingle = { sel.selectSingle(it) }
        )
        assertTrue(ctx.target is ContextMenuTarget.GroupMenu)
    }

    @Test
    fun scenarioStepNumbers_updatesAutomatically() {
        val b1 = BotBlock(id = "1", category = BlockCategory.TRIGGER, yesTargetId = "2")
        val b2 = BotBlock(id = "2", category = BlockCategory.MESSAGE, yesTargetId = "3")
        val b3 = BotBlock(id = "3", category = BlockCategory.MESSAGE)
        val nums = computeScenarioStepNumbers(listOf(b1, b2, b3))
        assertEquals("1", nums["1"])
        assertEquals("2", nums["2"])
        assertEquals("3", nums["3"])
    }
}
