package com.example.tallyingregister.presentation.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tallyingregister.data.local.PeriodStatus
import com.example.tallyingregister.data.local.ReportingFrequency
import com.example.tallyingregister.data.local.ReportingPeriodEntity
import com.example.tallyingregister.data.local.SectionEntity
import com.example.tallyingregister.data.local.SectionTotalRow
import com.example.tallyingregister.presentation.RegisterViewModel
import java.time.LocalDate
import com.example.tallyingregister.domain.formatReportingPeriod

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionsScreen(
    viewModel: RegisterViewModel,
    projectId: Long,
    periodId: Long,
    onPeriodSelected: (Long) -> Unit,
    onOpenSection: (Long) -> Unit,
    onShowSummary: () -> Unit,
    onShowHistory: () -> Unit,
    onBack: () -> Unit
) {
    val projects by viewModel.projects.collectAsState()
    val project = projects.firstOrNull { it.id == projectId }
    val sections by viewModel.sections(projectId).collectAsState(initial = emptyList())
    val periods by viewModel.periods(projectId).collectAsState(initial = emptyList())
    val totals by viewModel.sectionTotals(projectId, periodId).collectAsState(initial = emptyList())
    val period = periods.firstOrNull { it.id == periodId }
    var periodMenu by remember { mutableStateOf(false) }
    var actionsMenu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SectionEntity?>(null) }
    var duplicating by remember { mutableStateOf<SectionEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var creatingPeriod by remember { mutableStateOf(false) }
    var editingPeriod by remember { mutableStateOf<ReportingPeriodEntity?>(null) }
    var deletingPeriod by remember { mutableStateOf<ReportingPeriodEntity?>(null) }
    var pendingStatus by remember { mutableStateOf<PeriodStatus?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(project?.name ?: "Project")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                period?.let {
                                    "${formatReportingPeriod(LocalDate.parse(it.startDate), project?.frequency ?: ReportingFrequency.DAILY)} · ${it.status.name}"
                                } ?: "Loading period",
                                style = MaterialTheme.typography.labelMedium
                            )
                            if (periods.isNotEmpty()) {
                                TextButton(onClick = { periodMenu = true }) { Text("Change") }
                                DropdownMenu(
                                    expanded = periodMenu,
                                    onDismissRequest = { periodMenu = false }
                                ) {
                                    periods.forEach { option ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    "${formatReportingPeriod(LocalDate.parse(option.startDate), project?.frequency ?: ReportingFrequency.DAILY)} · ${option.status.name.lowercase()}"
                                                )
                                            },
                                            onClick = {
                                                periodMenu = false
                                                if (option.id != periodId) onPeriodSelected(option.id)
                                            }
                                        )
                                    }
                                }
                            }
                            if (project != null) {
                                TextButton(onClick = { creatingPeriod = true }) {
                                    Text("New period")
                                }
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { actionsMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Report actions")
                    }
                    DropdownMenu(
                        expanded = actionsMenu,
                        onDismissRequest = { actionsMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Show summary") },
                            leadingIcon = { Icon(Icons.Default.Assessment, null) },
                            onClick = { actionsMenu = false; onShowSummary() }
                        )
                        DropdownMenuItem(
                            text = { Text("Tally history") },
                            leadingIcon = { Icon(Icons.Default.History, null) },
                            onClick = { actionsMenu = false; onShowHistory() }
                        )
                        if (period != null) {
                            DropdownMenuItem(
                                text = { Text("Edit reporting period") },
                                leadingIcon = { Icon(Icons.Default.Edit, null) },
                                onClick = { actionsMenu = false; editingPeriod = period }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete reporting period") },
                                leadingIcon = { Icon(Icons.Default.Delete, null) },
                                onClick = { actionsMenu = false; deletingPeriod = period }
                            )
                        }
                        if (period?.status == PeriodStatus.OPEN) {
                            DropdownMenuItem(
                                text = { Text("Complete report") },
                                leadingIcon = { Icon(Icons.Default.CheckCircle, null) },
                                onClick = {
                                    actionsMenu = false
                                    pendingStatus = PeriodStatus.COMPLETED
                                }
                            )
                        } else if (period?.status == PeriodStatus.COMPLETED) {
                            DropdownMenuItem(
                                text = { Text("Reopen report") },
                                leadingIcon = { Icon(Icons.Default.Restore, null) },
                                onClick = {
                                    actionsMenu = false
                                    pendingStatus = PeriodStatus.OPEN
                                }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (period?.status == PeriodStatus.OPEN) {
                ExtendedFloatingActionButton(
                    onClick = { creating = true },
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text("Add section") }
                )
            }
        }
    ) { padding ->
        if (sections.isEmpty()) {
            EmptyState(
                title = "No sections yet",
                detail = "Add sections to organize the items in this report.",
                modifier = Modifier.fillMaxSize().padding(padding)
            )
        } else {
            val totalsById = totals.associateBy { it.sectionId }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(sections, key = { it.id }) { section ->
                    val index = sections.indexOf(section)
                    SectionCard(
                        section = section,
                        total = totalsById[section.id],
                        editable = period?.status == PeriodStatus.OPEN,
                        onOpen = { onOpenSection(section.id) },
                        onEdit = { editing = section },
                        onDuplicate = { duplicating = section },
                        onArchive = { viewModel.archiveSection(section.id, true) },
                        onMoveUp = {
                            if (index > 0) viewModel.reorderSections(
                                sections.toMutableList().apply {
                                    add(index - 1, removeAt(index))
                                }.map { it.id }
                            )
                        },
                        onMoveDown = {
                            if (index < sections.lastIndex) viewModel.reorderSections(
                                sections.toMutableList().apply {
                                    add(index + 1, removeAt(index))
                                }.map { it.id }
                            )
                        }
                    )
                }
            }
        }
    }

    if (creating || editing != null) {
        NameDialog(
            title = if (editing == null) "New section" else "Edit section",
            initialValue = editing?.name.orEmpty(),
            label = "Section name",
            onDismiss = { creating = false; editing = null },
            onSave = { name ->
                val old = editing
                if (old == null) viewModel.createSection(projectId, name)
                else viewModel.renameSection(old.id, name)
                creating = false
                editing = null
            }
        )
    }
    duplicating?.let { source ->
        NameDialog(
            title = "Duplicate section",
            initialValue = "${source.name} copy",
            label = "New section name",
            onDismiss = { duplicating = null },
            onSave = { name ->
                viewModel.duplicateSection(source.id, name, periodId)
                duplicating = null
            }
        )
    }
    if ((creatingPeriod || editingPeriod != null) && project != null) {
        PeriodEntryDialog(
            frequency = project.frequency,
            initialDate = editingPeriod?.let { LocalDate.parse(it.startDate) } ?: LocalDate.now(),
            editing = editingPeriod != null,
            onDismiss = { creatingPeriod = false; editingPeriod = null },
            onSave = { date ->
                val target = editingPeriod
                creatingPeriod = false
                editingPeriod = null
                if (target == null) viewModel.openPeriod(projectId, date, onPeriodSelected)
                else viewModel.updatePeriod(target.id, date)
            }
        )
    }
    deletingPeriod?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingPeriod = null },
            title = { Text("Delete reporting period?") },
            text = {
                Text(
                    "This permanently deletes ${
                        formatReportingPeriod(
                            LocalDate.parse(target.startDate),
                            project?.frequency ?: ReportingFrequency.DAILY
                        )
                    } and all of its tally counts and history."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val nextPeriod = periods.firstOrNull { it.id != target.id }
                    viewModel.deletePeriod(target.id) {
                        if (target.id == periodId) {
                            if (nextPeriod != null) onPeriodSelected(nextPeriod.id) else onBack()
                        }
                    }
                    deletingPeriod = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingPeriod = null }) { Text("Cancel") }
            }
        )
    }
    pendingStatus?.let { status ->
        AlertDialog(
            onDismissRequest = { pendingStatus = null },
            title = { Text(if (status == PeriodStatus.COMPLETED) "Complete report?" else "Reopen report?") },
            text = {
                Text(
                    if (status == PeriodStatus.COMPLETED)
                        "The report will become read-only. You can reopen it later after confirmation."
                    else "This allows tally changes to this historical report."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setPeriodStatus(periodId, status)
                    pendingStatus = null
                }) { Text(if (status == PeriodStatus.COMPLETED) "Complete" else "Reopen") }
            },
            dismissButton = { TextButton(onClick = { pendingStatus = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun PeriodEntryDialog(
    frequency: ReportingFrequency,
    initialDate: LocalDate,
    editing: Boolean,
    onDismiss: () -> Unit,
    onSave: (LocalDate) -> Unit
) {
    val normalizedDate = remember(frequency, initialDate) {
        if (frequency == ReportingFrequency.WEEKLY) {
            com.example.tallyingregister.domain.reportingPeriodFor(initialDate, frequency).start
        } else initialDate
    }
    var selectedDate by remember(frequency, normalizedDate) { mutableStateOf<LocalDate?>(normalizedDate) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing) "Edit reporting period" else "Create reporting period") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportingPeriodFields(frequency, normalizedDate) { selectedDate = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                selectedDate?.let(onSave)
            }, enabled = selectedDate != null) { Text(if (editing) "Save" else "Open period") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SectionCard(
    section: SectionEntity,
    total: SectionTotalRow?,
    editable: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onArchive: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(section.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("${total?.elementCount ?: 0} elements · ${total?.total ?: 0L} tallies")
            }
            if (editable) {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Section actions")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = { Icon(Icons.Default.Edit, null) },
                        onClick = { menuOpen = false; onEdit() }
                    )
                    DropdownMenuItem(
                        text = { Text("Duplicate") },
                        leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                        onClick = { menuOpen = false; onDuplicate() }
                    )
                    DropdownMenuItem(
                        text = { Text("Move up") },
                        leadingIcon = { Icon(Icons.Default.ArrowUpward, null) },
                        onClick = { menuOpen = false; onMoveUp() }
                    )
                    DropdownMenuItem(
                        text = { Text("Move down") },
                        leadingIcon = { Icon(Icons.Default.ArrowDownward, null) },
                        onClick = { menuOpen = false; onMoveDown() }
                    )
                    DropdownMenuItem(
                        text = { Text("Archive") },
                        leadingIcon = { Icon(Icons.Default.Archive, null) },
                        onClick = { menuOpen = false; onArchive() }
                    )
                }
            }
        }
    }
}

@Composable
internal fun NameDialog(
    title: String,
    initialValue: String,
    label: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var value by remember(title, initialValue) { mutableStateOf(initialValue) }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it; error = false },
                    label = { Text(label) },
                    singleLine = true,
                    isError = error
                )
                if (error) Text("A name is required.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (value.isBlank()) error = true else onSave(value.trim())
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
