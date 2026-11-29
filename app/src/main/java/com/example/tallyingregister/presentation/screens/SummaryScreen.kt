package com.example.tallyingregister.presentation.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tallyingregister.data.local.ProjectEntity
import com.example.tallyingregister.data.local.ReportingPeriodEntity
import com.example.tallyingregister.data.export.ReportExportData
import com.example.tallyingregister.data.export.ReportExporter
import com.example.tallyingregister.domain.formatReportingPeriod
import com.example.tallyingregister.presentation.RegisterViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(
    viewModel: RegisterViewModel,
    periodId: Long,
    onBack: () -> Unit
) {
    val period by produceState<ReportingPeriodEntity?>(null, periodId) {
        value = viewModel.getPeriod(periodId)
    }
    val project by produceState<ProjectEntity?>(null, period?.projectId) {
        value = period?.let { viewModel.getProject(it.projectId) }
    }
    val elements by viewModel.periodTallies(periodId).collectAsState(initial = emptyList())
    val sectionTotals by viewModel.reportSectionTotals(periodId).collectAsState(initial = emptyList())
    val overall by viewModel.periodTotal(periodId).collectAsState(initial = 0L)
    val expanded = androidx.compose.runtime.remember { mutableStateMapOf<String, Boolean>() }
    val context = LocalContext.current
    val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
    val scope = rememberCoroutineScope()
    var exportMenu by remember { mutableStateOf(false) }

    fun writeAndShare(uri: android.net.Uri?, fileName: String, mimeType: String, writer: (java.io.OutputStream) -> Unit) {
        if (uri == null) return
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val output = context.contentResolver.openOutputStream(uri)
                        ?: error("Unable to open the selected export location.")
                    output.use(writer)
                }
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share $fileName"))
            } catch (exception: Exception) {
                viewModel.reportMessage(exception.message ?: "Report export failed.")
            }
        }
    }

    val exportData = if (project != null && period != null) {
        ReportExportData(
            projectName = project!!.name,
            frequency = project!!.frequency.name,
            periodKey = formatReportingPeriod(
                java.time.LocalDate.parse(period!!.startDate),
                project!!.frequency
            ),
            status = period!!.status.name,
            sections = sectionTotals,
            elements = elements,
            overallTotal = overall
        )
    } else null
    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        exportData?.let { data ->
            writeAndShare(uri, "report.csv", "text/csv") { stream ->
                ReportExporter.writeCsv(data, stream)
            }
        }
    }
    val xlsxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        exportData?.let {
            writeAndShare(uri, "report.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") { stream ->
                ReportExporter.writeXlsx(it, stream)
            }
        }
    }
    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        exportData?.let { data ->
            writeAndShare(uri, "report.pdf", "application/pdf") { stream ->
                ReportExporter.writePdf(data, stream)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Report summary") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { exportMenu = true }, enabled = exportData != null) {
                        Icon(Icons.Default.FileDownload, contentDescription = "Export report")
                    }
                    DropdownMenu(expanded = exportMenu, onDismissRequest = { exportMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Export CSV") },
                            onClick = {
                                exportMenu = false
                                csvLauncher.launch(exportFileName(project?.name, period?.periodKey, "csv"))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Export Excel (.xlsx)") },
                            onClick = {
                                exportMenu = false
                                xlsxLauncher.launch(exportFileName(project?.name, period?.periodKey, "xlsx"))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Export PDF") },
                            onClick = {
                                exportMenu = false
                                pdfLauncher.launch(exportFileName(project?.name, period?.periodKey, "pdf"))
                            }
                        )
                    }
                    IconButton(onClick = {
                        clipboard.setPrimaryClip(
                            android.content.ClipData.newPlainText(
                                "Report summary",
                                summaryText(project, period, sectionTotals, elements, overall)
                            )
                        )
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy summary")
                    }
                }
            )
        }
    ) { padding ->
        if (period == null) {
            EmptyState("Report unavailable", "This reporting period could not be found.")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                        Text(
                            project?.name ?: "Report",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "${project?.let {
                                formatReportingPeriod(
                                    java.time.LocalDate.parse(period!!.startDate),
                                    it.frequency
                                )
                            } ?: period!!.periodKey} · ${period!!.status.name.lowercase()} · ${project?.frequency?.name?.lowercase() ?: ""}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                items(sectionTotals, key = { "${it.sectionPosition}:${it.sectionName}" }) { section ->
                    val key = "${section.sectionPosition}:${section.sectionName}"
                    val isExpanded = expanded[key] ?: true
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Row(
                                Modifier.fillMaxWidth().clickable { expanded[key] = !isExpanded },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    section.sectionName,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text("Total: ${section.total}", fontWeight = FontWeight.Bold)
                            }
                            if (isExpanded) {
                                elements.filter {
                                    it.sectionNameSnapshot == section.sectionName &&
                                        it.sectionPositionSnapshot == section.sectionPosition
                                }.forEach { element ->
                                    Row(
                                        Modifier.fillMaxWidth().padding(top = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(element.elementNameSnapshot)
                                        Text(element.count.toString(), fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Overall tally sum", style = MaterialTheme.typography.titleMedium)
                            Text(overall.toString(), style = MaterialTheme.typography.headlineMedium)
                            Text(
                                "This sums tallies across report sections. Sections may represent different dimensions, so this is not a unique-person count.",
                                modifier = Modifier.padding(top = 6.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun exportFileName(project: String?, period: String?, extension: String): String {
    val cleanProject = project.orEmpty().replace(Regex("[^A-Za-z0-9._-]+"), "_").trim('_')
    return "${cleanProject.ifBlank { "tally-report" }}_${period ?: "period"}.$extension"
}

private fun summaryText(
    project: ProjectEntity?,
    period: ReportingPeriodEntity?,
    sections: List<com.example.tallyingregister.data.local.ReportSectionTotal>,
    elements: List<com.example.tallyingregister.data.local.TallyRow>,
    overall: Long
): String = buildString {
    val periodLabel = if (project != null && period != null) {
        formatReportingPeriod(java.time.LocalDate.parse(period.startDate), project.frequency)
    } else period?.periodKey.orEmpty()
    appendLine("${project?.name ?: "Report"} - $periodLabel")
    sections.forEach { section ->
        appendLine()
        appendLine("${section.sectionName}:")
        elements.filter {
            it.sectionNameSnapshot == section.sectionName &&
                it.sectionPositionSnapshot == section.sectionPosition
        }.forEach { appendLine("- ${it.elementNameSnapshot}: ${it.count}") }
        appendLine("Total: ${section.total}")
    }
    appendLine()
    appendLine("Overall tally sum: $overall")
}
