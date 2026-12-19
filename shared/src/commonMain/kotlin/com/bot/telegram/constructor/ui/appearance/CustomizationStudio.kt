package com.bot.telegram.constructor.ui.appearance

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bot.telegram.constructor.ui.components.controls.BotButton
import com.bot.telegram.constructor.ui.components.controls.BotButtonVariant
import com.bot.telegram.constructor.ui.components.controls.BotSegmentedControl
import com.bot.telegram.constructor.ui.components.controls.BotTooltip
import com.bot.telegram.constructor.ui.components.tokens.BotSize
import com.bot.telegram.constructor.ui.components.tokens.BotSpace
import com.bot.telegram.constructor.ui.theme.*

data class GradientPresetOption(
    val key: String,
    val labelRu: String,
    val labelEn: String,
    val primaryArgb: Long,
    val secondaryArgb: Long,
)

val SharedGradientPresets = listOf(
    GradientPresetOption("midnight", "Ночь", "Midnight", 0xFF191C2B, 0xFF0E1017),
    GradientPresetOption("ocean", "Океан", "Ocean", 0xFF0E2942, 0xFF0A1424),
    GradientPresetOption("plum", "Слива", "Plum", 0xFF281938, 0xFF130E1D),
    GradientPresetOption("forest", "Хвоя", "Forest", 0xFF142A21, 0xFF0B1410),
    GradientPresetOption("sunset", "Закат", "Sunset", 0xFF331B1C, 0xFF181116),
    GradientPresetOption("graphite", "Графит", "Graphite", 0xFF23252A, 0xFF141518),
)

private val ExpressiveCustomSeeds = listOf(
    0xFF6750A4L,
    0xFF006A65L,
    0xFF1B6EF3L,
    0xFFB3261EL,
    0xFFE65100L,
    0xFF2E7D32L,
    0xFFC2185BL,
    0xFF00838FL,
    0xFF5C6BC0L,
    0xFF8D6E63L,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomizationScreen(
    themeMode: String,
    onChangeThemeMode: (String) -> Unit,
    colorPreset: String,
    onChangeColorPreset: (String) -> Unit,
    appearance: AppAppearanceState,
    onUpdateAppearance: (AppAppearanceState) -> Unit,
    onPickBackgroundPhoto: () -> Unit = {},
    liteGraphicsMode: Boolean = false,
    onToggleLiteGraphicsMode: (Boolean) -> Unit = {},
    isRu: Boolean,
    onBack: () -> Unit,
) {
    var previewTab by remember { mutableStateOf(DockModuleTab.BOTS) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = {
                    val backLabel = if (isRu) "Назад" else "Back"
                    BotTooltip(backLabel) {
                        IconButton(onClick = onBack, modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = backLabel)
                        }
                    }
                },
                title = {
                    Text(
                        text = if (isRu) "Оформление Material You" else "Material You Appearance",
                        fontWeight = FontWeight.Bold,
                    )
                },
            )
        },
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            val twoPane = maxWidth >= 900.dp

            @Composable
            fun ControlsList(includePreview: Boolean, listModifier: Modifier) {
                LazyColumn(
                    modifier = listModifier,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (includePreview) {
                        item {
                            ThemePreview(isRu, previewTab) { previewTab = it }
                        }
                    }
                    item {
                        AppearanceSection(if (isRu) "Режим темы" else "Theme mode") {
                            val modes = listOf("system", "light", "dark")
                            val selectedTheme = modes.indexOf(themeMode).coerceAtLeast(0)
                            BotSegmentedControl(
                                items = if (isRu) listOf("Системная", "Светлая", "Тёмная") else listOf("System", "Light", "Dark"),
                                selectedIndex = selectedTheme,
                                onSelect = { onChangeThemeMode(modes[it]) },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                height = 48.dp,
                                itemContent = { index, selected ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            when (index) {
                                                0 -> Icons.Default.BrightnessAuto
                                                1 -> Icons.Default.LightMode
                                                else -> Icons.Default.DarkMode
                                            },
                                            null,
                                            Modifier.size(18.dp),
                                            tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            when (index) {
                                                0 -> if (isRu) "Системная" else "System"
                                                1 -> if (isRu) "Светлая" else "Light"
                                                else -> if (isRu) "Тёмная" else "Dark"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                        )
                                    }
                                },
                            )
                            AppearanceSwitch(
                                label = if (isRu) "Чисто чёрный режим (AMOLED)" else "Pure black (AMOLED)",
                                value = appearance.amoled,
                            ) {
                                onUpdateAppearance(appearance.copy(amoled = it))
                            }
                        }
                    }
                    item {
                        AppearanceSection(if (isRu) "Графика и анимации" else "Graphics & motion") {
                            AppearanceSwitch(
                                label = if (isRu) "Упрощённая графика" else "Lite graphics",
                                subtitle = if (isRu) "Упрощает анимации и эффекты на слабых устройствах"
                                else "Simplifies animations and effects on slower devices",
                                value = liteGraphicsMode,
                            ) { onToggleLiteGraphicsMode(it) }
                        }
                    }
                    item {
                        AppearanceSection(if (isRu) "Палитра Material You" else "Material You palette") {
                            val dark = LocalIsDarkTheme.current
                            val palette = listOf("pink", "blue", "vanilla", "purple", "ruby", "orange", "amber", "green", "teal", "graphite")
                            val labels = if (isRu) {
                                listOf("Розовый", "Голубой", "Сапфир", "Сирень", "Рубин", "Оранжевый", "Янтарь", "Зелёный", "Бирюзовый", "Графит")
                            } else {
                                listOf("Pink", "Blue", "Sapphire", "Purple", "Ruby", "Orange", "Amber", "Green", "Teal", "Graphite")
                            }
                            val hasSystemColors = deviceColors(dark) != null
                            Column(Modifier.fillMaxWidth().selectableGroup().padding(8.dp)) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .selectable(
                                            selected = colorPreset == "dynamic",
                                            role = Role.RadioButton,
                                            onClick = { onChangeColorPreset("dynamic") },
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(
                                        selected = colorPreset == "dynamic",
                                        onClick = null,
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            if (hasSystemColors) (if (isRu) "Динамические цвета системы" else "System dynamic colors")
                                            else (if (isRu) "По умолчанию" else "Default"),
                                        )
                                        Text(
                                            if (hasSystemColors) {
                                                if (isRu) "Акцент ОС или оттенки выбранного фона"
                                                else "OS accent or tones extracted from background"
                                            } else {
                                                if (isRu) "Адаптивная палитра Material 3" else "Adaptive Material 3 palette"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                FlowRow(
                                    Modifier.fillMaxWidth(),
                                    maxItemsInEachRow = 5,
                                    horizontalArrangement = Arrangement.SpaceAround,
                                ) {
                                    palette.forEachIndexed { index, id ->
                                        val selected = colorPreset == id
                                        val swatch = remember(id, dark) { botColorScheme(dark, id) }
                                        Box(
                                            Modifier
                                                .size(48.dp)
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .semantics { contentDescription = labels[index] }
                                                .selectable(
                                                    selected = selected,
                                                    role = Role.RadioButton,
                                                    onClick = { onChangeColorPreset(id) },
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(34.dp)
                                                    .background(swatch.primary, CircleShape)
                                                    .border(
                                                        width = if (selected) 2.5.dp else 1.dp,
                                                        color = if (selected) MaterialTheme.colorScheme.onSurface else swatch.outlineVariant,
                                                        shape = CircleShape,
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (selected) {
                                                    Icon(Icons.Default.Check, null, Modifier.size(18.dp), tint = swatch.onPrimary)
                                                }
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(
                                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                )

                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Default.AutoAwesome,
                                        null,
                                        Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        if (isRu) "Свой ключевой цвет (Seed)" else "Custom Seed Color",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                FlowRow(
                                    Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                    maxItemsInEachRow = 5,
                                    horizontalArrangement = Arrangement.SpaceAround,
                                ) {
                                    ExpressiveCustomSeeds.forEach { seedArgb ->
                                        val selected = colorPreset == "custom" && appearance.customSeedArgb == seedArgb
                                        val seedColor = Color(seedArgb.toInt())
                                        val scheme = remember(seedArgb, dark) {
                                            MaterialYouColorEngine.fromSeed(seedColor, dark)
                                        }
                                        Box(
                                            Modifier
                                                .size(48.dp)
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .selectable(
                                                    selected = selected,
                                                    role = Role.RadioButton,
                                                    onClick = {
                                                        onUpdateAppearance(appearance.copy(customSeedArgb = seedArgb))
                                                        onChangeColorPreset("custom")
                                                    },
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(30.dp)
                                                    .background(scheme.primaryContainer, CircleShape)
                                                    .border(
                                                        width = if (selected) 2.5.dp else 1.dp,
                                                        color = if (selected) scheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                        shape = CircleShape,
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Box(
                                                    Modifier
                                                        .size(16.dp)
                                                        .background(scheme.primary, CircleShape),
                                                )
                                                if (selected) {
                                                    Icon(Icons.Default.Check, null, Modifier.size(14.dp), tint = scheme.onPrimary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (colorPreset == "dynamic") {
                                AppearanceSwitch(
                                    label = if (isRu) "Цвета из обоев / градиента" else "Extract palette from background",
                                    subtitle = if (isRu) "Подбирает тональную схему под выбранное фото или цвет фона"
                                    else "Derives tonal palette from custom photo or gradient",
                                    value = appearance.dynamicFromBackground,
                                ) {
                                    onUpdateAppearance(appearance.copy(dynamicFromBackground = it))
                                }
                            }
                        }
                    }
                    item {
                        AppearanceSection(if (isRu) "Масштаб текста" else "Text size") {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text("Aa", style = MaterialTheme.typography.titleMedium)
                                Slider(
                                    value = appearance.textScale,
                                    onValueChange = { onUpdateAppearance(appearance.copy(textScale = it)) },
                                    modifier = Modifier.weight(1f),
                                    valueRange = .85f..1.3f,
                                    steps = 8,
                                )
                                Text(
                                    ((appearance.textScale * 100 + .5f).toInt()).toString() + "%",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                    item {
                        AppearanceSection(if (isRu) "Редактор фона" else "Background Editor") {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                val bgModes = AppBackgroundMode.entries
                                BotSegmentedControl(
                                    items = bgModes.map { if (isRu) it.labelRu else it.labelEn },
                                    selectedIndex = bgModes.indexOf(appearance.backgroundMode).coerceAtLeast(0),
                                    onSelect = { idx ->
                                        val mode = bgModes[idx]
                                        if (mode == AppBackgroundMode.CUSTOM_PHOTO && appearance.customPhotoPath.isNullOrBlank()) {
                                            onPickBackgroundPhoto()
                                        } else {
                                            onUpdateAppearance(appearance.copy(backgroundMode = mode))
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                AnimatedVisibility(visible = appearance.backgroundMode == AppBackgroundMode.CUSTOM_COLOR_GRADIENT) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        SharedGradientPresets.forEach { preset ->
                                            val isSelected = appearance.customPrimaryColorArgb == preset.primaryArgb &&
                                                appearance.customSecondaryColorArgb == preset.secondaryArgb
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier
                                                    .clip(MaterialTheme.shapes.small)
                                                    .pointerHoverIcon(PointerIcon.Hand)
                                                    .clickable {
                                                        onUpdateAppearance(
                                                            appearance.copy(
                                                                backgroundMode = AppBackgroundMode.CUSTOM_COLOR_GRADIENT,
                                                                customPrimaryColorArgb = preset.primaryArgb,
                                                                customSecondaryColorArgb = preset.secondaryArgb,
                                                            ),
                                                        )
                                                    }
                                                    .padding(4.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(38.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            Brush.linearGradient(
                                                                listOf(
                                                                    Color(preset.primaryArgb.toInt()),
                                                                    Color(preset.secondaryArgb.toInt()),
                                                                ),
                                                            ),
                                                        )
                                                        .border(
                                                            width = if (isSelected) 2.5.dp else 1.dp,
                                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                            shape = CircleShape,
                                                        ),
                                                )
                                                Text(
                                                    if (isRu) preset.labelRu else preset.labelEn,
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }

                                AnimatedVisibility(visible = appearance.backgroundMode == AppBackgroundMode.CUSTOM_PHOTO) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            BotButton(
                                                onClick = onPickBackgroundPhoto,
                                                variant = BotButtonVariant.Tonal,
                                            ) {
                                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(if (isRu) "Выбрать фото" else "Choose Photo", fontSize = 12.sp)
                                            }
                                            Text(
                                                "${if (isRu) "Затемнение" else "Dimmer"}: ${(appearance.photoDimmer * 100).toInt()}%",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Slider(
                                            value = appearance.photoDimmer,
                                            onValueChange = { onUpdateAppearance(appearance.copy(photoDimmer = it)) },
                                            valueRange = 0.15f..0.85f,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (twoPane) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 1160.dp)
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.width(360.dp).padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ThemePreview(isRu, previewTab) { previewTab = it }
                    }
                    ControlsList(
                        includePreview = false,
                        listModifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            } else {
                ControlsList(
                    includePreview = true,
                    listModifier = Modifier.widthIn(max = 760.dp).fillMaxSize(),
                )
            }
        }
    }
}
