package com.example.tallyingregister.presentation.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.documentfile.provider.DocumentFile
import com.example.tallyingregister.data.preferences.ThemePreference
import com.example.tallyingregister.data.security.PIN_RECOVERY_QUESTIONS
import com.example.tallyingregister.presentation.RegisterViewModel
import androidx.compose.material3.OutlinedTextField

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: RegisterViewModel,
    onBack: () -> Unit,
    onBackup: () -> Unit,
    onUnlocked: () -> Unit,
    onRecoveryCode: (String) -> Unit
) {
    val preferences by viewModel.preferences.collectAsState()
    val context = LocalContext.current
    var pinDialog by remember { mutableStateOf<PinDialogMode?>(null) }
    val biometricAvailable = BiometricManager.from(context).canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_STRONG
    ) == BiometricManager.BIOMETRIC_SUCCESS
    val backupFolderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                viewModel.setAutomaticBackup(
                    preferences.automaticBackupEnabled,
                    preferences.automaticBackupIntervalDays,
                    uri.toString(),
                    updateLocation = true
                )
            } catch (exception: Exception) {
                viewModel.reportMessage(exception.message ?: "Could not save access to this folder.")
            }
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item {
                Text("Appearance", style = MaterialTheme.typography.titleMedium)
                ThemePreference.entries.forEach { theme ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = preferences.theme == theme,
                            onClick = { viewModel.setTheme(theme) }
                        )
                        Text(
                            when (theme) {
                                ThemePreference.SYSTEM -> "System default"
                                ThemePreference.LIGHT -> "Light"
                                ThemePreference.DARK -> "Dark"
                            }
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
            }
            item {
                SettingSwitch(
                    title = "Haptic feedback",
                    detail = "Vibrate lightly when recording a tally.",
                    checked = preferences.vibrationEnabled,
                    onCheckedChange = viewModel::setVibration
                )
                SettingSwitch(
                    title = "Confirm decrements",
                    detail = "Ask before a double-tap reduces a count.",
                    checked = preferences.confirmDecrement,
                    onCheckedChange = viewModel::setConfirmDecrement
                )
                SettingSwitch(
                    title = "Confirm section resets",
                    detail = "Require confirmation before resetting counts.",
                    checked = preferences.confirmReset,
                    onCheckedChange = viewModel::setConfirmReset
                )
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Text("Accessibility", style = MaterialTheme.typography.titleMedium)
                Text("Text size: ${(preferences.fontScale * 100).toInt()}%")
                Slider(
                    value = preferences.fontScale,
                    onValueChange = viewModel::setFontScale,
                    valueRange = 0.85f..1.3f,
                    steps = 8
                )
                TextButton(onClick = { viewModel.setFontScale(1f) }) {
                    Text("Reset text size")
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Text("Security", style = MaterialTheme.typography.titleMedium)
                SettingSwitch(
                    title = "PIN lock",
                    detail = "Protect this app with a device-local PIN.",
                    checked = preferences.pinLockEnabled,
                    onCheckedChange = { enabled ->
                        pinDialog = if (enabled) PinDialogMode.SET else PinDialogMode.REMOVE
                    }
                )
                SettingSwitch(
                    title = "Biometric unlock",
                    detail = if (biometricAvailable) "Use enrolled biometrics as an alternative to your PIN."
                    else "Enroll a strong biometric on this device to enable this option.",
                    checked = preferences.biometricEnabled,
                    onCheckedChange = { enabled ->
                        if (!enabled) {
                            viewModel.setBiometricEnabled(false)
                        } else if (!preferences.pinLockEnabled) {
                            viewModel.reportMessage("Set a PIN before enabling biometric unlock.")
                        } else if (!biometricAvailable) {
                            viewModel.reportMessage("Strong biometric authentication is not available.")
                        } else {
                            val activity = context as? FragmentActivity
                            if (activity == null) {
                                viewModel.reportMessage("Biometric authentication is unavailable here.")
                            } else {
                                val prompt = BiometricPrompt(
                                    activity,
                                    ContextCompat.getMainExecutor(activity),
                                    object : BiometricPrompt.AuthenticationCallback() {
                                        override fun onAuthenticationSucceeded(
                                            result: BiometricPrompt.AuthenticationResult
                                        ) {
                                            viewModel.setBiometricEnabled(true)
                                        }
                                    }
                                )
                                prompt.authenticate(
                                    BiometricPrompt.PromptInfo.Builder()
                                        .setTitle("Enable biometric unlock")
                                        .setSubtitle("Confirm your identity to enable biometric unlock")
                                        .setAllowedAuthenticators(
                                            BiometricManager.Authenticators.BIOMETRIC_STRONG
                                        )
                                        .setNegativeButtonText("Cancel")
                                        .build()
                                )
                            }
                        }
                    },
                    enabled = preferences.pinLockEnabled && biometricAvailable
                )
                TextButton(onClick = onBackup) {
                    Icon(Icons.Default.Backup, contentDescription = null)
                    Text("Backup and restore", Modifier.padding(start = 8.dp))
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Text("Automatic backup", style = MaterialTheme.typography.titleMedium)
                SettingSwitch(
                    title = "Enable automatic backups",
                    detail = "Encrypted daily or weekly copies in private app storage; keeps the 5 latest.",
                    checked = preferences.automaticBackupEnabled,
                    onCheckedChange = {
                        viewModel.setAutomaticBackup(it, preferences.automaticBackupIntervalDays)
                    }
                )
                if (preferences.automaticBackupEnabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = preferences.automaticBackupIntervalDays == 1,
                            onClick = { viewModel.setAutomaticBackup(true, 1) }
                        )
                        Text("Daily")
                        RadioButton(
                            selected = preferences.automaticBackupIntervalDays == 7,
                            onClick = { viewModel.setAutomaticBackup(true, 7) }
                        )
                        Text("Weekly")
                    }
                    Text(
                        if (preferences.automaticBackupLocation == null)
                            "Saved under this app's private files. Automatic backups are encrypted using Android Keystore and can only be restored on this device."
                        else "Saved to ${DocumentFile.fromTreeUri(context, android.net.Uri.parse(preferences.automaticBackupLocation))?.name ?: "the selected folder"}. Encryption uses Android Keystore; restore is only possible on this device.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(onClick = { backupFolderPicker.launch(null) }) {
                        Text("Choose backup folder")
                    }
                    TextButton(onClick = {
                        viewModel.setAutomaticBackup(
                            true,
                            preferences.automaticBackupIntervalDays,
                            location = null,
                            updateLocation = true
                        )
                    }) { Text("Use private app storage instead") }
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Text("About Tally Register", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Offline reporting register · Version 1.0",
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "Developer: Josephy Ng'omba\nOsphyncodes Digital Solutions\nStatistical cleark at Malombe Health Centre\nPO Box 42, Mangochi",
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
                androidx.compose.material3.TextButton(onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_DIAL).apply {
                            data = android.net.Uri.parse("tel:+265888078808")
                        })
                    } catch (exception: Exception) {
                        viewModel.reportMessage(exception.message ?: "Could not open the phone app.")
                    }
                }) {
                    Icon(Icons.Default.Phone, contentDescription = null)
                    Text("+265 888 078 808", Modifier.padding(start = 8.dp))
                }
                androidx.compose.material3.TextButton(onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_SENDTO).apply {
                            data = android.net.Uri.parse("mailto:ngombajosephy@gmail.com")
                        })
                    } catch (exception: Exception) {
                        viewModel.reportMessage(exception.message ?: "Could not open an email app.")
                    }
                }) {
                    Icon(Icons.Default.Email, contentDescription = null)
                    Text("ngombajosephy@gmail.com", Modifier.padding(start = 8.dp))
                }
            }
        }
    }
    pinDialog?.let { mode ->
        PinDialog(
            mode = mode,
            pinAlreadySet = preferences.pinLockEnabled,
            onDismiss = { pinDialog = null },
            onSetPin = { pin, confirmation, current, questionIds, answers ->
                viewModel.setPin(pin, confirmation, current, questionIds, answers) { code ->
                    pinDialog = null
                    onUnlocked()
                    code?.let(onRecoveryCode)
                }
            },
            onRemovePin = { pin ->
                viewModel.removePin(pin) {
                    pinDialog = null
                    onUnlocked()
                }
            },
            onRecoveryCode = { code ->
                pinDialog = null
                onRecoveryCode(code)
            }
        )
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        Modifier.fillMaxWidth()
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                enabled = enabled,
                role = Role.Switch
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled
        )
    }
}

private enum class PinDialogMode { SET, REMOVE }

@Composable
private fun PinDialog(
    mode: PinDialogMode,
    pinAlreadySet: Boolean,
    onDismiss: () -> Unit,
    onSetPin: (
        CharArray,
        CharArray,
        CharArray?,
        List<String>?,
        List<String>?
    ) -> Unit,
    onRemovePin: (CharArray) -> Unit,
    onRecoveryCode: (String) -> Unit
) {
    var currentPin by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var questionIds by remember {
        mutableStateOf(PIN_RECOVERY_QUESTIONS.take(3).map { it.id })
    }
    var answers by remember { mutableStateOf(listOf("", "", "")) }
    var expandedQuestion by remember { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (mode == PinDialogMode.SET) "Set PIN lock" else "Turn off PIN lock") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (mode == PinDialogMode.SET && pinAlreadySet) {
                    PinInput("Current PIN", currentPin) { currentPin = it }
                }
                PinInput(
                    if (mode == PinDialogMode.SET) "New PIN (6–12 digits)" else "Current PIN",
                    pin
                ) { pin = it }
                if (mode == PinDialogMode.SET) {
                    PinInput("Confirm new PIN", confirmation) { confirmation = it }
                    if (!pinAlreadySet) {
                        Text(
                            "Choose three recovery questions and remember your answers. Answers are not case-sensitive.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        questionIds.forEachIndexed { index, selectedId ->
                            val selected = PIN_RECOVERY_QUESTIONS.first { it.id == selectedId }
                            androidx.compose.foundation.layout.Box {
                                TextButton(onClick = { expandedQuestion = index }) {
                                    Text("Question ${index + 1}: ${selected.prompt}")
                                }
                                DropdownMenu(
                                    expanded = expandedQuestion == index,
                                    onDismissRequest = { expandedQuestion = null }
                                ) {
                                    PIN_RECOVERY_QUESTIONS
                                        .filter { it.id == selectedId || it.id !in questionIds }
                                        .forEach { option ->
                                            DropdownMenuItem(
                                                text = { Text(option.prompt) },
                                                onClick = {
                                                    questionIds = questionIds.toMutableList()
                                                        .also { it[index] = option.id }
                                                    expandedQuestion = null
                                                }
                                            )
                                        }
                                }
                            }
                            OutlinedTextField(
                                value = answers[index],
                                onValueChange = { value ->
                                    answers = answers.toMutableList().also { it[index] = value }
                                },
                                label = { Text("Answer ${index + 1}") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (mode == PinDialogMode.SET) {
                    onSetPin(
                        pin.toCharArray(),
                        confirmation.toCharArray(),
                        currentPin.takeIf { pinAlreadySet }?.toCharArray(),
                        if (pinAlreadySet) null else questionIds,
                        if (pinAlreadySet) null else answers
                    )
                } else onRemovePin(pin.toCharArray())
            }) { Text(if (mode == PinDialogMode.SET) "Save PIN" else "Turn off") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PinInput(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            if (input.length <= 12 && input.all(Char::isDigit)) onChange(input)
        },
        label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        singleLine = true,
        modifier = Modifier
    )
}
