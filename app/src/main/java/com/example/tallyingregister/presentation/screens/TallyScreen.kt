package com.example.tallyingregister.presentation.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.tallyingregister.data.local.PeriodStatus
import com.example.tallyingregister.data.local.SectionEntity
import com.example.tallyingregister.data.local.TallyRow
import com.example.tallyingregister.data.local.ProjectEntity
import com.example.tallyingregister.domain.formatReportingPeriod
import com.example.tallyingregister.presentation.RegisterViewModel
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TallyScreen(
    viewModel: RegisterViewModel,
    projectId: Long,
    periodId: Long,
    sectionId: Long,
    onBack: () -> Unit,
    onSectionSelected: (Long) -> Unit,
    onSummary: () -> Unit,
    onHistory: () -> Unit
) {
    val sections by viewModel.sections(projectId).collectAsState(initial = emptyList())
    val project by produceState<ProjectEntity?>(null, projectId) {
        value = viewModel.getProject(projectId)
    }
    val preferences by viewModel.preferences.collectAsState()
    val section = sections.firstOrNull { it.id == sectionId }
    val periodList by viewModel.periods(projectId).collectAsState(initial = emptyList())
    val period = periodList.firstOrNull { it.id == periodId }
    val tallies by viewModel.tallies(periodId, sectionId).collectAsState(initial = emptyList())
    val editable = period?.status == PeriodStatus.OPEN
    val haptic = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }
    var sectionMenuOpen by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<TallyRow?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var pendingDecrement by remember { mutableStateOf<TallyRow?>(null) }
    var showElementManager by remember { mutableStateOf(false) }
    var editSection by remember { mutableStateOf(false) }
    var creatingElement by remember { mutableStateOf(false) }
    var editingElement by remember { mutableStateOf<TallyRow?>(null) }
    var editingElementId by remember { mutableLongStateOf(0L) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        TextButton(
                            onClick = { sectionMenuOpen = true },
                            enabled = sections.size > 1
                        ) {
                            Text(section?.name ?: "Section")
                        }
                        DropdownMenu(
                            expanded = sectionMenuOpen,
                            onDismissRequest = { sectionMenuOpen = false }
                        ) {
                            sections.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.name) },
                                    onClick = {
                                        sectionMenuOpen = false
                                        if (option.id != sectionId) onSectionSelected(option.id)
                                    }
                                )
                            }
                        }
                        Text(
                            "${period?.let {
                                project?.let { current ->
                                    formatReportingPeriod(LocalDate.parse(it.startDate), current.frequency)
                                } ?: it.periodKey
                            } ?: ""}${if (editable) "" else " · Read only"}",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    pendingDecrement?.let { row ->
                        AlertDialog(
                            onDismissRequest = { pendingDecrement = null },
                            title = { Text("Decrement ${row.elementNameSnapshot}?") },
                            text = { Text("The count will change from ${row.count} to ${row.count - 1}.") },
                            confirmButton = {
                                TextButton(
                                    enabled = row.count > 0,
                                    onClick = {
                                        viewModel.adjust(periodId, row.elementId, -1, "DECREMENT")
                                        pendingDecrement = null
                                    }
                                ) { Text("Decrement") }
                            },
                            dismissButton = { TextButton(onClick = { pendingDecrement = null }) { Text("Cancel") } }
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (editable) {
                        IconButton(onClick = { viewModel.undo(periodId) }) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo last tally")
                        }
                    }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Section actions")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Show summary") },
                            leadingIcon = { Icon(Icons.Default.Assessment, null) },
                            onClick = { menuOpen = false; onSummary() }
                        )
                        DropdownMenuItem(
                            text = { Text("Edit section") },
                            leadingIcon = { Icon(Icons.Default.Edit, null) },
                            enabled = editable,
                            onClick = { menuOpen = false; editSection = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Manage elements") },
                            leadingIcon = { Icon(Icons.Default.Add, null) },
                            enabled = editable,
                            onClick = { menuOpen = false; showElementManager = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Reset section") },
                            leadingIcon = { Icon(Icons.Default.RestartAlt, null) },
                            enabled = editable,
                            onClick = {
                                menuOpen = false
                                if (preferences.confirmReset) showResetConfirm = true
                                else viewModel.resetSection(periodId, sectionId)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Tally history") },
                            leadingIcon = { Icon(Icons.Default.History, null) },
                            onClick = { menuOpen = false; onHistory() }
                        )
                    }
                }
            )
        }
    ) { padding ->
        if (tallies.isEmpty()) {
            EmptyState(
                title = "No elements in this section",
                detail = if (editable) "Use Manage elements to add tally items."
                else "This report has no tally items for this section.",
                modifier = Modifier.fillMaxSize().padding(padding)
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(tallies, key = { it.id }) { row ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 164.dp)
                            .semantics {
                                contentDescription =
                                    "${row.elementNameSnapshot}, ${row.count} tallies. Use the minus and plus buttons to change the count. Long press to adjust."
                            }
                            .combinedClickable(
                                enabled = editable,
                                onClick = {
                                    if (preferences.vibrationEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    viewModel.adjust(periodId, row.elementId, 1, "INCREMENT")
                                },
                                onLongClick = { selected = row }
                            )

                    ) {
                        Column(
                            Modifier.fillMaxSize().padding(top = 16.dp, start = 12.dp, end = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                row.elementNameSnapshot,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                row.count.toString(),
                                modifier = Modifier.padding(top = 8.dp),
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                if (editable) "Long press to adjust" else "Read only",
                                modifier = Modifier.padding(top = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (preferences.confirmDecrement) pendingDecrement = row
                                        else {
                                            if (preferences.vibrationEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            viewModel.adjust(periodId, row.elementId, -1, "DECREMENT")
                                        }
                                    },
                                    enabled = editable && row.count > 0,
                                    modifier = Modifier.weight(1f).semantics {
                                        contentDescription = "Decrement ${row.elementNameSnapshot}"
                                    }
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = null)
                                }
                                IconButton(
                                    onClick = {
                                        if (preferences.vibrationEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        viewModel.adjust(periodId, row.elementId, 1, "INCREMENT")
                                    },
                                    enabled = editable,
                                    modifier = Modifier.weight(1f).semantics {
                                        contentDescription = "Increment ${row.elementNameSnapshot}"
                                    }
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selected?.let { row ->
        AdjustmentDialog(
            row = row,
            onDismiss = { selected = null },
            onAdjust = { amount, increment ->
                val signedAmount = if (increment) amount else -amount
                viewModel.adjust(periodId, row.elementId, signedAmount, "BULK_ADJUST") {
                    selected = null
                }
            }
        )
    }
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset this section?") },
            text = {
                Text(
                    "Only this section in ${
                        period?.let {
                            project?.let { current ->
                                formatReportingPeriod(LocalDate.parse(it.startDate), current.frequency)
                            } ?: it.periodKey
                        } ?: "this period"
                    } will be reset. Each changed count is recorded in history."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.resetSection(periodId, sectionId)
                    showResetConfirm = false
                }) { Text("Reset counts") }
            },
            dismissButton = { TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") } }
        )
    }
    if (editSection && section != null) {
        NameDialog(
            title = "Edit section",
            initialValue = section.name,
            label = "Section name",
            onDismiss = { editSection = false },
            onSave = { viewModel.renameSection(sectionId, it); editSection = false }
        )
    }
    if (showElementManager) {
        ElementManagerDialog(
            viewModel = viewModel,
            sectionId = sectionId,
            periodId = periodId,
            onDismiss = { showElementManager = false },
            onAdd = { creatingElement = true },
            onEdit = { row ->
                editingElement = row
                editingElementId = row.elementId
            },
            onArchive = { id -> viewModel.archiveElement(id, true) },
            onReorder = { ids -> viewModel.reorderElements(ids) }
        )
    }
    if (creatingElement) {
        NameDialog(
            title = "Add element",
            initialValue = "",
            label = "Element name",
            onDismiss = { creatingElement = false },
            onSave = {
                viewModel.createElement(sectionId, it, periodId)
                creatingElement = false
            }
        )
    }
    editingElement?.let { row ->
        NameDialog(
            title = "Edit element",
            initialValue = row.elementNameSnapshot,
            label = "Element name",
            onDismiss = { editingElement = null },
            onSave = {
                viewModel.renameElement(editingElementId, it)
                editingElement = null
            }
        )
    }
}

@Composable
private fun AdjustmentDialog(
    row: TallyRow,
    onDismiss: () -> Unit,
    onAdjust: (Long, Boolean) -> Unit
) {
    var amountText by remember(row.id) { mutableStateOf("1") }
    val amount = amountText.toLongOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust ${row.elementNameSnapshot}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Current count: ${row.count}")
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        if (input.isEmpty() || input.all(Char::isDigit)) amountText = input
                    },
                    label = { Text("Quantity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                if (amountText.isNotEmpty() && (amount == null || amount <= 0L)) {
                    Text("Enter a positive whole number.", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(
                    enabled = amount != null && amount > 0L && amount <= Long.MAX_VALUE - row.count,
                    onClick = { amount?.let { onAdjust(it, true) } }
                ) { Text("Increment") }
                TextButton(
                    enabled = amount != null && amount > 0L && amount <= row.count,
                    onClick = { amount?.let { onAdjust(it, false) } }
                ) { Text("Decrement") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ElementManagerDialog(
    viewModel: RegisterViewModel,
    sectionId: Long,
    periodId: Long,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (TallyRow) -> Unit,
    onArchive: (Long) -> Unit,
    onReorder: (List<Long>) -> Unit
) {
    val elements by viewModel.elements(sectionId).collectAsState(initial = emptyList())
    val tallies by viewModel.tallies(periodId, sectionId).collectAsState(initial = emptyList())
    val tallyByElement = tallies.associateBy { it.elementId }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage elements") },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                elements.forEachIndexed { index, element ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(element.name, Modifier.weight(1f))
                        IconButton(
                            enabled = index > 0,
                            onClick = {
                                onReorder(elements.toMutableList().apply {
                                    add(index - 1, removeAt(index))
                                }.map { it.id })
                            }
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move ${element.name} up")
                        }
                        IconButton(
                            enabled = index < elements.lastIndex,
                            onClick = {
                                onReorder(elements.toMutableList().apply {
                                    add(index + 1, removeAt(index))
                                }.map { it.id })
                            }
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move ${element.name} down")
                        }
                        IconButton(onClick = {
                            tallyByElement[element.id]?.let(onEdit)
                        }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit ${element.name}")
                        }
                        IconButton(onClick = { onArchive(element.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Archive ${element.name}")
                        }
                    }
                }
                TextButton(onClick = onAdd) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Add element")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}
