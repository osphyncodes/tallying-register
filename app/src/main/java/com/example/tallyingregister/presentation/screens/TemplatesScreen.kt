package com.example.tallyingregister.presentation.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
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
import com.example.tallyingregister.data.local.ProjectTemplateEntity
import com.example.tallyingregister.data.local.ReportingFrequency
import com.example.tallyingregister.presentation.RegisterViewModel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesScreen(
    viewModel: RegisterViewModel,
    onBack: () -> Unit,
    onProjectCreated: (Long) -> Unit
) {
    val templates by viewModel.templates.collectAsState()
    var editing by remember { mutableStateOf<ProjectTemplateEntity?>(null) }
    var creatingFrom by remember { mutableStateOf<ProjectTemplateEntity?>(null) }
    var deleting by remember { mutableStateOf<ProjectTemplateEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Project templates") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (templates.isEmpty()) {
            EmptyState(
                "No templates yet",
                "Save a project's sections and elements as a reusable template.",
                Modifier.fillMaxSize().padding(padding)
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(templates, key = { it.id }) { template ->
                    var menuOpen by remember { mutableStateOf(false) }
                    Card(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                Modifier.weight(1f)
                                    .clickable { creatingFrom = template }
                            ) {
                                Text(
                                    template.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (template.description.isNotBlank()) Text(template.description)
                                Text(
                                    "Tap to create a project",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Template actions")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Create project") },
                                    onClick = { menuOpen = false; creatingFrom = template }
                                )
                                DropdownMenuItem(
                                    text = { Text("Rename") },
                                    leadingIcon = { Icon(Icons.Default.Edit, null) },
                                    onClick = { menuOpen = false; editing = template }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete") },
                                    leadingIcon = { Icon(Icons.Default.Delete, null) },
                                    onClick = { menuOpen = false; deleting = template }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { template ->
        NameDialog(
            title = "Rename template",
            initialValue = template.name,
            label = "Template name",
            onDismiss = { editing = null },
            onSave = {
                viewModel.updateTemplate(template.id, it, template.description)
                editing = null
            }
        )
    }
    creatingFrom?.let { template ->
        CreateFromTemplateDialog(
            template = template,
            onDismiss = { creatingFrom = null },
            onCreate = { name, frequency, periodStart ->
                viewModel.createFromTemplate(template.id, name, frequency, periodStart) {
                    onProjectCreated(it)
                }
                creatingFrom = null
            }
        )
    }
    deleting?.let { template ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${template.name}?") },
            text = { Text("Projects already created from this template will not be affected.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteTemplate(template.id)
                    deleting = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateFromTemplateDialog(
    template: ProjectTemplateEntity,
    onDismiss: () -> Unit,
    onCreate: (String, ReportingFrequency, LocalDate) -> Unit
) {
    var name by remember(template) { mutableStateOf(template.name) }
    var frequency by remember { mutableStateOf(ReportingFrequency.DAILY) }
    var periodStart by remember(template) { mutableStateOf<LocalDate?>(LocalDate.now()) }
    var periodInputInitial by remember(template) { mutableStateOf(LocalDate.now()) }
    var expanded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create project from template") },
        text = {
            Column(
                Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = false },
                    label = { Text("Project name") },
                    isError = error,
                    singleLine = true
                )
                androidx.compose.material3.ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = it }
                ) {
                    OutlinedTextField(
                        value = frequency.name.lowercase().replaceFirstChar(Char::uppercase),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Reporting frequency") },
                        modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        ReportingFrequency.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.name.lowercase().replaceFirstChar(Char::uppercase)) },
                                onClick = {
                                    frequency = option
                                    val today = LocalDate.now()
                                    val defaultStart = when (option) {
                                        ReportingFrequency.DAILY -> today
                                        ReportingFrequency.WEEKLY ->
                                            today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                                        ReportingFrequency.MONTHLY -> today.withDayOfMonth(1)
                                    }
                                    periodStart = defaultStart
                                    periodInputInitial = defaultStart
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                ReportingPeriodFields(
                    frequency = frequency,
                    initialDate = periodInputInitial,
                    onDateChange = { periodStart = it }
                )
                if (error) Text("Project name is required.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isBlank()) error = true
                else periodStart?.let { onCreate(name.trim(), frequency, it) }
            }, enabled = name.isNotBlank() && periodStart != null) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
