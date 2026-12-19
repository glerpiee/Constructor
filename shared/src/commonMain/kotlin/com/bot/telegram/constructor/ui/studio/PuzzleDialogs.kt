package com.bot.telegram.constructor.ui.studio

import com.bot.telegram.constructor.ui.components.motion.ExpandableSection
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bot.telegram.constructor.model.*
import com.bot.telegram.constructor.platform.newId

@Composable
fun CustomPuzzleCreatorDialog(
    categories: List<CustomPuzzleCategory>,
    isRu: Boolean,
    onCreateTemplate: (CustomPuzzleTemplate, Boolean) -> Unit, // second arg: also place on canvas immediately
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(puzzleSwatchColors.first()) }
    var selectedCategory by remember { mutableStateOf("ACTIONS") }
    var inputCount by remember { mutableIntStateOf(1) }
    var outputCount by remember { mutableIntStateOf(1) }
    var code by remember { mutableStateOf("# Пользовательская логика\nuser_vars['result'] = 'ok'") }
    var customFieldKey by remember { mutableStateOf("") }
    var customFieldVal by remember { mutableStateOf("") }
    val customFields = remember { mutableStateMapOf<String, String>() }
    var advanced by remember { mutableStateOf(false) }
    var isBlank by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 620.dp)
                .fillMaxWidth()
                .imePadding().wrapContentHeight().animateContentSize()
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        modifier = Modifier.weight(1f),
                        text = if (isRu) "Создать свой пазл" else "Create Custom Puzzle",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = isBlank,
                            onClick = {
                                isBlank = !isBlank
                                if (isBlank && name.isBlank()) {
                                    name = if (isRu) "Пустой пазл" else "Blank Puzzle"
                                    code = ""
                                }
                            },
                            label = { Text(if (isRu) "Пустой пазл" else "Blank", style = MaterialTheme.typography.labelMedium) }
                        )
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = if (isRu) "Закрыть" else "Close") }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(if (isRu) "Название пазла" else "Puzzle Name") },
                        placeholder = { Text(if (isRu) "Например: Проверка баланса API" else "e.g. API Balance Check") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(if (isRu) "Описание" else "Description") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    TextButton(onClick = { advanced = !advanced }) {
                        Text(if (isRu) "Цвет, порты и поля" else "Color, ports and fields")
                        Icon(if (advanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                    }
                    ExpandableSection(advanced) {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (isRu) "Цвет и категория" else "Color & Category", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        PuzzleSwatches(isRu, selectedColor) { selectedColor = it }

                        Box {
                            var menu by remember { mutableStateOf(false) }
                            val allCats = remember(categories, isRu) { listOf(
                                "EVENTS" to (if (isRu) "События" else "Events"),
                                "ACTIONS" to (if (isRu) "Действия" else "Actions"),
                                "LOGIC_MEMORY" to (if (isRu) "Логика" else "Logic"),
                                "INTEGRATIONS_CODE" to (if (isRu) "Скрипты" else "Scripts")
                            ) + categories.filterNot { it.isHidden }.map { it.id to it.name }
                            }
                            OutlinedButton(onClick = { menu = true }) {
                                Text(allCats.firstOrNull { it.first == selectedCategory }?.second
                                    ?: if (isRu) "Категория" else "Category")
                                Icon(Icons.Default.ArrowDropDown, null)
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                allCats.forEach { (cid, cname) ->
                                    DropdownMenuItem(text = { Text(cname) }, onClick = {
                                        selectedCategory = cid
                                        menu = false
                                    }, trailingIcon = {
                                        if (selectedCategory == cid) Icon(Icons.Default.Check, null)
                                    })
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(if (isRu) "Входов: $inputCount" else "Inputs: $inputCount", fontSize = 12.sp)
                                    Row {
                                        IconButton(onClick = { inputCount = (inputCount - 1).coerceAtLeast(0) }, modifier = Modifier.size(26.dp)) {
                                            Icon(Icons.Default.Remove, contentDescription = null, modifier = Modifier.size(14.dp))
                                        }
                                        IconButton(onClick = { inputCount = (inputCount + 1).coerceAtMost(4) }, modifier = Modifier.size(26.dp)) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(if (isRu) "Выходов: $outputCount" else "Outputs: $outputCount", fontSize = 12.sp)
                                    Row {
                                        IconButton(onClick = { outputCount = (outputCount - 1).coerceAtLeast(0) }, modifier = Modifier.size(26.dp)) {
                                            Icon(Icons.Default.Remove, contentDescription = null, modifier = Modifier.size(14.dp))
                                        }
                                        IconButton(onClick = { outputCount = (outputCount + 1).coerceAtMost(4) }, modifier = Modifier.size(26.dp)) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }

                        // Собственные поля
                        Text(if (isRu) "Собственные поля" else "Custom Fields", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = customFieldKey,
                                onValueChange = { customFieldKey = it },
                                label = { Text(if (isRu) "Ключ" else "Key", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customFieldVal,
                                onValueChange = { customFieldVal = it },
                                label = { Text(if (isRu) "Значение" else "Value", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalIconButton(
                                onClick = {
                                    if (customFieldKey.isNotBlank()) {
                                        customFields[customFieldKey.trim()] = customFieldVal
                                        customFieldKey = ""
                                        customFieldVal = ""
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                            }
                        }
                        customFields.forEach { (k, v) ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("$k = $v", fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                                IconButton(onClick = { customFields.remove(k) }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                                }
                            }
                        }

                        }
                    }
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text(if (isRu) "Код выполнения (Python)" else "Execution Code (Python)") },
                        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                        minLines = 4,
                        maxLines = 7,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(if (isRu) "Отмена" else "Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = name.isNotBlank(),
                        onClick = {
                            val inputs = (1..inputCount).map { idx -> PuzzlePortSpec("in_$idx", "IN$idx", "flow") }
                            val outputs = (1..outputCount).map { idx -> PuzzlePortSpec("out_$idx", if (idx == 1) "OUT" else "OUT$idx", "flow") }
                            val tpl = CustomPuzzleTemplate(
                                name = name.ifBlank { if (isRu) "Свой пазл" else "Custom Puzzle" },
                                description = description,
                                colorHex = selectedColor,
                                categoryId = selectedCategory,
                                inputs = inputs,
                                outputs = outputs,
                                defaultCode = code,
                                customFields = customFields.toMap(),
                                isBlankTemplate = isBlank
                            )
                            onCreateTemplate(tpl, true)
                        },
                    ) {
                        Text(if (isRu) "Создать и добавить" else "Create & Place")
                    }
                }
            }
        }
    }
}

@Composable
fun CustomCategoriesDialog(
    categories: List<CustomPuzzleCategory>,
    isRu: Boolean,
    onUpdateCategories: (List<CustomPuzzleCategory>) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var newColor by remember { mutableStateOf(puzzleSwatchColors[1]) }
    var parentId by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isRu) "Категории пазлов" else "Puzzle Categories", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = if (isRu) "Закрыть" else "Close") }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(if (isRu) "Новая категория" else "New Category", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newName.isNotBlank()) {
                                onUpdateCategories(
                                    categories + CustomPuzzleCategory(
                                        name = newName.trim(),
                                        colorHex = newColor,
                                        parentId = parentId
                                    )
                                )
                                newName = ""
                            }
                        },
                    ) {
                        Icon(Icons.Default.Add, contentDescription = if (isRu) "Добавить" else "Add", modifier = Modifier.size(20.dp))
                    }
                }

                PuzzleSwatches(isRu, newColor) { newColor = it }

                LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(categories, key = { _, c -> c.id }, contentType = { _, _ -> "category" }) { idx, cat ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(Color(cat.colorHex)))
                                Text(cat.name, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        onUpdateCategories(categories.mapIndexed { i, c -> if (i == idx) c.copy(isHidden = !c.isHidden) else c })
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        if (cat.isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onUpdateCategories(categories.filterIndexed { i, _ -> i != idx }) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HotkeySettingsDialog(
    bindings: Map<String, String>,
    isRu: Boolean,
    onSaveBindings: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit
) {
    val editable = remember(bindings) { mutableStateMapOf<String, String>().apply { putAll(defaultHotkeyBindings() + bindings) } }
    val labels = mapOf(
        "undo" to (if (isRu) "Отменить" else "Undo"),
        "redo" to (if (isRu) "Повторить" else "Redo"),
        "copy" to (if (isRu) "Копировать пазл" else "Copy"),
        "paste" to (if (isRu) "Вставить пазл" else "Paste"),
        "cut" to (if (isRu) "Вырезать пазл" else "Cut"),
        "delete" to (if (isRu) "Удалить" else "Delete"),
        "selectAll" to (if (isRu) "Выделить всё" else "Select All"),
        "deselectAll" to (if (isRu) "Снять выделение" else "Deselect All"),
        "save" to (if (isRu) "Сохранить проект" else "Save Project"),
        "duplicate" to (if (isRu) "Дублировать" else "Duplicate"),
        "group" to (if (isRu) "Сгруппировать" else "Group"),
        "ungroup" to (if (isRu) "Разгруппировать" else "Ungroup"),
        "cancel" to (if (isRu) "Отменить действие" else "Cancel / Escape")
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isRu) "Горячие клавиши" else "Keyboard Shortcuts", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = if (isRu) "Закрыть" else "Close") }
                }
                Text(
                    if (isRu) "Mod = Command (macOS) или Ctrl (Windows). Пробел + мышь = перемещение поля."
                    else "Mod = Command (macOS) or Ctrl (Windows). Space + Drag = Pan canvas.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(labels.entries.toList()) { _, (actionId, title) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(title, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                            OutlinedTextField(
                                value = editable[actionId] ?: "",
                                onValueChange = { editable[actionId] = it },
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                                modifier = Modifier.width(140.dp)
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = {
                        editable.clear()
                        editable.putAll(defaultHotkeyBindings())
                    }) { Text(if (isRu) "Сбросить" else "Reset") }
                    Button(onClick = { onSaveBindings(editable.toMap()); onDismiss() }) {
                        Text(if (isRu) "Сохранить" else "Save")
                    }
                }
            }
        }
    }
}

@Composable
expect fun ProjectManagementDialog(
    project: BotProject,
    isRu: Boolean,
    onUpdateProject: (BotProject) -> Unit,
    onToast: (String) -> Unit,
    onDismiss: () -> Unit
)
