package com.example.tallyingregister.presentation.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tallyingregister.data.local.ProjectEntity
import com.example.tallyingregister.data.local.ReportingFrequency
import com.example.tallyingregister.data.local.ReportingPeriodEntity
import com.example.tallyingregister.domain.formatReportingPeriod
import com.example.tallyingregister.presentation.RegisterViewModel
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(
    viewModel: RegisterViewModel,
    onOpenProject: (Long) -> Unit,
    onOpenPeriod: (Long, Long) -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val activeProjects by viewModel.projects.collectAsState()
    val archivedProjects by viewModel.archivedProjects.collectAsState()
    var archivedVisible by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var editorProject by remember { mutableStateOf<ProjectEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var projectToDelete by remember { mutableStateOf<ProjectEntity?>(null) }
    var templateProject by remember { mutableStateOf<ProjectEntity?>(null) }
    var editingFrequencyLocked by remember { mutableStateOf(false) }
    var frequencyFilter by remember { mutableStateOf<ReportingFrequency?>(null) }
    val projects = (if (archivedVisible) archivedProjects else activeProjects)
        .filter { it.name.contains(query.trim(), ignoreCase = true) }
        .filter { frequencyFilter == null || it.frequency == frequencyFilter }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tally Register") },
                actions = {
                    IconButton(onClick = { searchVisible = !searchVisible }) {
                        Icon(Icons.Default.Search, contentDescription = "Search projects")
                    }
                    var menuOpen by remember { mutableStateOf(false) }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(if (archivedVisible) "Active projects" else "Archived projects") },
                            onClick = {
                                archivedVisible = !archivedVisible
                                menuOpen = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Project templates") },
                            onClick = { menuOpen = false; onOpenTemplates() }
                        )
                        DropdownMenuItem(
                            text = { Text("Settings") },
                            onClick = { menuOpen = false; onOpenSettings() }
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (!archivedVisible) {
                ExtendedFloatingActionButton(
                    onClick = { creating = true },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("New project") }
                )
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (searchVisible) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    label = { Text("Search projects") },
                    singleLine = true
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = frequencyFilter == null,
                    onClick = { frequencyFilter = null },
                    label = { Text("All frequencies") },
                    modifier = Modifier.semantics {
                        contentDescription = "Filter projects by all frequencies"
                    }
                )
                ReportingFrequency.entries.forEach { frequency ->
                    FilterChip(
                        selected = frequencyFilter == frequency,
                        onClick = { frequencyFilter = frequency },
                        label = { Text(frequency.label()) },
                        modifier = Modifier.semantics {
                            contentDescription = "Filter projects by ${frequency.label().lowercase()}"
                        }
                    )
                }
            }
            if (projects.isEmpty()) {
                EmptyState(
                    title = if (archivedVisible) "No archived projects"
                    else if (activeProjects.isEmpty()) "No projects yet" else "No matching projects",
                    detail = if (archivedVisible) "Archived projects will appear here."
                    else if (activeProjects.isEmpty()) "Create a project to start a new report."
                    else "Try another reporting frequency or search term."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(projects, key = { it.id }) { project ->
                        ProjectCard(
                            project = project,
                            viewModel = viewModel,
                            archived = archivedVisible,
                            onOpen = { onOpenProject(project.id) },
                            onOpenPeriod = { periodId -> onOpenPeriod(project.id, periodId) },
                            onEdit = { hasSavedPeriods ->
                                editingFrequencyLocked = hasSavedPeriods
                                editorProject = project
                            },
                            onArchive = { viewModel.archiveProject(project.id, !archivedVisible) },
                            onSaveTemplate = { templateProject = project },
                            onDelete = { projectToDelete = project }
                        )
                    }
                }
            }
        }
    }

    if (creating || editorProject != null) {
        ProjectEditorDialog(
            project = editorProject,
            onDismiss = {
                creating = false
                editorProject = null
                editingFrequencyLocked = false
            },
            frequencyLocked = editorProject != null && editingFrequencyLocked,
            onSave = { name, description, frequency, periodStart ->
                val editing = editorProject
                if (editing == null) {
                    viewModel.createProject(name, description, frequency, periodStart) { onOpenProject(it) }
                } else {
                    viewModel.updateProject(editing.id, name, description, frequency)
                }
                creating = false
                editorProject = null
                editingFrequencyLocked = false
            }
        )
    }
    projectToDelete?.let { project ->
        AlertDialog(
            onDismissRequest = { projectToDelete = null },
            title = { Text("Delete ${project.name}?") },
            text = { Text("This permanently removes the project and its reports. Archive it instead to keep its data.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteProject(project.id)
                    projectToDelete = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { projectToDelete = null }) { Text("Cancel") }
            }
        )
    }
    templateProject?.let { project ->
        NameDialog(
            title = "Save project as template",
            initialValue = project.name,
            label = "Template name",
            onDismiss = { templateProject = null },
            onSave = {
                viewModel.saveTemplate(project.id, it)
                templateProject = null
            }
        )
    }
}

@Composable
private fun ProjectCard(
    project: ProjectEntity,
    viewModel: RegisterViewModel,
    archived: Boolean,
    onOpen: () -> Unit,
    onOpenPeriod: (Long) -> Unit,
    onEdit: (Boolean) -> Unit,
    onArchive: () -> Unit,
    onSaveTemplate: () -> Unit,
    onDelete: () -> Unit
) {
    val sectionCount by viewModel.sectionCount(project.id).collectAsState(initial = 0)
    val periods by viewModel.periods(project.id).collectAsState(initial = emptyList())
    val latestPeriod = periods.firstOrNull()
    val total by viewModel.periodTotal(latestPeriod?.id ?: 0L).collectAsState(initial = 0L)
    var menuOpen by remember { mutableStateOf(false) }
    var showPeriods by remember { mutableStateOf(false) }

    val cardModifier = if (archived) Modifier.fillMaxWidth()
    else Modifier.fillMaxWidth().clickable(onClick = onOpen)
    Card(cardModifier) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(project.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(project.frequency.label(), style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Project actions")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (!archived) {
                        DropdownMenuItem(
                            text = { Text("Save as template") },
                            onClick = { menuOpen = false; onSaveTemplate() }
                        )
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            leadingIcon = { Icon(Icons.Default.Edit, null) },
                            onClick = { menuOpen = false; onEdit(periods.isNotEmpty()) }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(if (archived) "Restore" else "Archive") },
                        leadingIcon = {
                            Icon(if (archived) Icons.Default.Unarchive else Icons.Default.Archive, null)
                        },
                        onClick = { menuOpen = false; onArchive() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        leadingIcon = { Icon(Icons.Default.Delete, null) },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
            if (project.description.isNotBlank()) {
                Text(project.description, modifier = Modifier.padding(top = 8.dp))
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("$sectionCount sections", style = MaterialTheme.typography.bodyMedium)
                Text(
                    latestPeriod?.let {
                        "${formatReportingPeriod(LocalDate.parse(it.startDate), project.frequency)} · ${it.status.name.lowercase()}"
                    } ?: "No reporting periods",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (latestPeriod != null) {
                Text("Latest period total: $total", modifier = Modifier.padding(top = 4.dp))
            }
            if (!archived) {
                TextButton(
                    onClick = { showPeriods = true },
                    modifier = Modifier.padding(top = 4.dp).semantics {
                        contentDescription = "View saved periods for ${project.name}"
                    }
                ) {
                    Text("View saved periods (${periods.size})")
                }
            }
        }
    }
    if (showPeriods) {
        SavedPeriodsDialog(
            project = project,
            periods = periods,
            viewModel = viewModel,
            onDismiss = { showPeriods = false },
            onOpenPeriod = { periodId ->
                showPeriods = false
                onOpenPeriod(periodId)
            }
        )
    }
}

@Composable
private fun SavedPeriodsDialog(
    project: ProjectEntity,
    periods: List<ReportingPeriodEntity>,
    viewModel: RegisterViewModel,
    onDismiss: () -> Unit,
    onOpenPeriod: (Long) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${project.name} · ${project.frequency.label()} periods") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Each period has its own saved tallies. Choose a month, week, or date to reopen it.",
                    style = MaterialTheme.typography.bodySmall
                )
                if (periods.isEmpty()) {
                    Text("No reporting periods have been opened yet.")
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(periods, key = { it.id }) { period ->
                            val total by viewModel.periodTotal(period.id)
                                .collectAsState(initial = 0L)
                            TextButton(
                                onClick = { onOpenPeriod(period.id) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(
                                        formatReportingPeriod(
                                            LocalDate.parse(period.startDate),
                                            project.frequency
                                        ),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        "$total tallies · ${period.status.name.lowercase()}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProjectEditorDialog(
    project: ProjectEntity?,
    frequencyLocked: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, ReportingFrequency, LocalDate) -> Unit
) {
    var name by remember(project) { mutableStateOf(project?.name.orEmpty()) }
    var description by remember(project) { mutableStateOf(project?.description.orEmpty()) }
    var frequency by remember(project) {
        mutableStateOf(project?.frequency ?: ReportingFrequency.DAILY)
    }
    var periodStart by remember(project) { mutableStateOf<LocalDate?>(if (project == null) LocalDate.now() else null) }
    var periodInputInitial by remember(project) { mutableStateOf(LocalDate.now()) }
    var frequencyMenu by remember { mutableStateOf(false) }
    var validation by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (project == null) "New project" else "Edit project") },
        text = {
            Column(
                Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; validation = null },
                    label = { Text("Project name") },
                    singleLine = true,
                    isError = validation != null
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") }
                )
                androidx.compose.material3.ExposedDropdownMenuBox(
                    expanded = frequencyMenu,
                    onExpandedChange = { if (!frequencyLocked) frequencyMenu = it }
                ) {
                    OutlinedTextField(
                        value = frequency.label(),
                        onValueChange = {},
                        readOnly = true,
                        enabled = !frequencyLocked,
                        label = { Text("Reporting frequency") },
                        modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = frequencyMenu && !frequencyLocked,
                        onDismissRequest = { frequencyMenu = false }
                    ) {
                        ReportingFrequency.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label()) },
                                modifier = Modifier.semantics {
                                    contentDescription = "Select reporting frequency ${option.label().lowercase()}"
                                },
                                onClick = {
                                    frequency = option
                                    if (project == null) {
                                        val defaultStart = when (option) {
                                            ReportingFrequency.WEEKLY ->
                                                LocalDate.now().with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
                                            ReportingFrequency.MONTHLY -> LocalDate.now().withDayOfMonth(1)
                                            ReportingFrequency.DAILY -> LocalDate.now()
                                        }
                                        periodStart = defaultStart
                                        periodInputInitial = defaultStart
                                    }
                                    frequencyMenu = false
                                }
                            )
                        }
                    }
                }
                if (frequencyLocked) {
                    Text(
                        "This project already has saved periods. Create another project to report at a different frequency.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (project == null) {
                    ReportingPeriodFields(
                        frequency = frequency,
                        initialDate = periodInputInitial,
                        onDateChange = { periodStart = it }
                    )
                }
                validation?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isBlank()) validation = "Project name is required."
                else if (project == null && periodStart == null) {
                    validation = "Select a valid reporting period."
                } else onSave(name, description, frequency, periodStart ?: LocalDate.now())
            }, enabled = project != null || periodStart != null) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun ReportingFrequency.label(): String = when (this) {
    ReportingFrequency.DAILY -> "Daily"
    ReportingFrequency.WEEKLY -> "Weekly"
    ReportingFrequency.MONTHLY -> "Monthly"
}
