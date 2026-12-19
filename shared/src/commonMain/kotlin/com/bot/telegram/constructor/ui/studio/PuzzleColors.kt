package com.bot.telegram.constructor.ui.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bot.telegram.constructor.model.PuzzlePaletteTab

internal fun ColorScheme.puzzleAccent(tab: PuzzlePaletteTab): Color = when (tab) {
    PuzzlePaletteTab.EVENTS -> primary
    PuzzlePaletteTab.ACTIONS -> tertiary
    PuzzlePaletteTab.LOGIC_MEMORY -> secondary
    PuzzlePaletteTab.INTEGRATIONS_CODE -> onSurfaceVariant
}

// User-selected accents are stored as ARGB values in the project, independent of the device theme.
internal val puzzleSwatchColors = listOf(0xFF3865BBL, 0xFF2E7D32L, 0xFFB46B10L, 0xFF6750A4L, 0xFFBA1A1AL, 0xFF006A6AL)

@Composable
internal fun PuzzleSwatches(ru: Boolean, selected: Long?, onSelect: (Long) -> Unit) {
    val labels = if (ru) listOf("Синий", "Зелёный", "Янтарный", "Фиолетовый", "Красный", "Бирюзовый")
        else listOf("Blue", "Green", "Amber", "Purple", "Red", "Teal")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup()) {
        puzzleSwatchColors.forEachIndexed { index, hex ->
            val color = Color(hex)
            Box(Modifier.size(48.dp).semantics { contentDescription = labels[index] }
                .selectable(selected == hex, role = Role.RadioButton, onClick = { onSelect(hex) }),
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(30.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
                    if (selected == hex) Icon(Icons.Default.Check, null, Modifier.size(18.dp),
                        tint = if (color.luminance() > .179f) Color.Black else Color.White)
                }
            }
        }
    }
}
