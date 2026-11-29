package com.example.tallyingregister.presentation.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalContext
import com.example.tallyingregister.data.backup.BackupService
import com.example.tallyingregister.presentation.RegisterViewModel
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(viewModel: RegisterViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportDialog by remember { mutableStateOf(false) }
    var encrypted by remember { mutableStateOf(true) }
    var exportPassword by remember { mutableStateOf("") }
    var pendingPassword by remember { mutableStateOf<CharArray?>(null) }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var restorePassword by remember { mutableStateOf("") }
    var operationInProgress by remember { mutableStateOf(false) }

    val createBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val password = pendingPassword
        pendingPassword = null
        if (uri != null) {
            operationInProgress = true
            scope.launch {
                try {
                    val output = withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri, "w")
                            ?: error("Unable to open the selected backup location.")
                    }
                    viewModel.createBackup(
                        output = output,
                        password = password,
                        onSuccess = { viewModel.reportMessage("Backup created successfully.") },
                        onFinished = { operationInProgress = false }
                    )
                } catch (exception: Exception) {
                    password?.fill('\u0000')
                    operationInProgress = false
                    viewModel.reportMessage(exception.message ?: "Backup export failed.")
                }
            }
        } else {
            password?.fill('\u0000')
        }
    }

    val chooseBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        restoreUri = uri
        restorePassword = ""
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Backup and restore") },
                navigationIcon = {
                    androidx.compose.material3.IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                "Back up projects, report periods, tally history, and templates to a location you choose.",
                style = MaterialTheme.typography.bodyLarge
            )
            Button(
                onClick = { exportDialog = true },
                modifier = Modifier.fillMaxWidth(),
                enabled = !operationInProgress
            ) {
                Icon(Icons.Default.CloudDownload, contentDescription = null)
                Text("Create backup", Modifier.padding(start = 8.dp))
            }
            Button(
                onClick = { chooseBackup.launch(arrayOf("application/json", "application/*")) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !operationInProgress
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null)
                Text("Restore backup", Modifier.padding(start = 8.dp))
            }
            if (operationInProgress) {
                androidx.compose.foundation.layout.Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    CircularProgressIndicator()
                    Text("Processing backup…")
                }
            }
            Text(
                "Restore replaces all existing local register data after confirmation. Encrypted backups use AES-GCM with a password that is never stored by the app.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    if (exportDialog) {
        AlertDialog(
            onDismissRequest = { if (!operationInProgress) exportDialog = false },
            title = { Text("Create local backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.foundation.layout.Row {
                        Checkbox(checked = encrypted, onCheckedChange = { encrypted = it })
                        Text("Encrypt backup with a password", Modifier.padding(top = 12.dp))
                    }
                    if (encrypted) {
                        OutlinedTextField(
                            value = exportPassword,
                            onValueChange = { exportPassword = it },
                            label = { Text("Backup password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            supportingText = { Text("Use at least 8 characters. Keep it safe; it cannot be recovered.") }
                        )
                    } else {
                        Text("This backup will not be encrypted.")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (encrypted && exportPassword.length < 8) {
                        viewModel.reportMessage("Backup password must contain at least 8 characters.")
                    } else {
                        pendingPassword = if (encrypted) exportPassword.toCharArray() else null
                        exportPassword = ""
                        exportDialog = false
                        createBackup.launch("tally-register-backup.tallybackup")
                    }
                }) { Text("Choose location") }
            },
            dismissButton = {
                TextButton(onClick = { exportDialog = false; exportPassword = "" }) { Text("Cancel") }
            }
        )
    }

    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = {
                if (!operationInProgress) {
                    restoreUri = null
                    restorePassword = ""
                }
            },
            title = { Text("Replace local data?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Restoring replaces all projects, reports, tally history, and templates currently on this device. This cannot be undone.")
                    OutlinedTextField(
                        value = restorePassword,
                        onValueChange = { restorePassword = it },
                        label = { Text("Backup password (if encrypted)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val pass = restorePassword.takeIf { it.isNotEmpty() }?.toCharArray()
                    restorePassword = ""
                    operationInProgress = true
                    restoreUri = null
                    scope.launch {
                        try {
                            val bytes = withContext(Dispatchers.IO) {
                                val input = context.contentResolver.openInputStream(uri)
                                    ?: error("Unable to read the selected backup.")
                                input.use { readLimited(it, BackupService.MAX_BACKUP_SIZE) }
                            }
                            viewModel.restoreBackup(
                                input = bytes,
                                password = pass,
                                onSuccess = { viewModel.reportMessage("Backup restored successfully.") },
                                onFinished = { operationInProgress = false }
                            )
                        } catch (exception: Exception) {
                            pass?.fill('\u0000')
                            operationInProgress = false
                            viewModel.reportMessage(exception.message ?: "Backup restore failed.")
                        }
                    }
                }) { Text("Replace data") }
            },
            dismissButton = {
                TextButton(
                    enabled = !operationInProgress,
                    onClick = { restoreUri = null; restorePassword = "" }
                ) { Text("Cancel") }
            }
        )
    }
}

private fun readLimited(input: java.io.InputStream, maximumBytes: Int): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8_192)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        require(output.size() + count <= maximumBytes) {
            "Backup file exceeds the supported size."
        }
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}
