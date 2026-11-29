package com.example.tallyingregister.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.tallyingregister.data.security.PinRecoveryQuestion

@Composable
fun PinLockScreen(
    biometricAvailable: Boolean,
    biometricEnabled: Boolean,
    isUnlocking: Boolean,
    recoveryQuestions: List<PinRecoveryQuestion>,
    onSubmitPin: (CharArray) -> Unit,
    onBiometric: () -> Unit,
    onRecoverWithQuestions: (List<String>, CharArray, CharArray) -> Unit,
    onRecoverWithCode: (CharArray, CharArray, CharArray) -> Unit,
    onEraseLocalData: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var recoveryMode by remember { mutableStateOf<RecoveryMode?>(null) }
    var confirmErase by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text("Tally Register is locked", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Enter your PIN to access the reports stored on this device.",
            modifier = Modifier.padding(vertical = 12.dp),
            style = MaterialTheme.typography.bodyMedium
        )
        OutlinedTextField(
            value = pin,
            onValueChange = { input ->
                if (input.length <= 12 && input.all(Char::isDigit)) pin = input
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("PIN") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true
        )
        Button(
            onClick = {
                if (isUnlocking) return@Button
                onSubmitPin(pin.toCharArray())
                pin = ""
            },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            enabled = pin.length in 6..12 && !isUnlocking
        ) {
            if (isUnlocking) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(end = 8.dp),
                    strokeWidth = 2.dp
                )
                Text("Unlocking…")
            } else Text("Unlock")
        }
        if (biometricAvailable && biometricEnabled) {
            Button(
                onClick = onBiometric,
                enabled = !isUnlocking,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                Icon(Icons.Default.Fingerprint, contentDescription = null)
                Text("Use biometrics", Modifier.padding(start = 8.dp))
            }
        }
        TextButton(onClick = { recoveryMode = RecoveryMode.OPTIONS }) {
            Text("Forgot PIN?")
        }
    }

    when (recoveryMode) {
        RecoveryMode.OPTIONS -> AlertDialog(
            onDismissRequest = { recoveryMode = null },
            title = { Text("Recover or reset access") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (recoveryQuestions.size == RECOVERY_QUESTION_COUNT) {
                        TextButton(onClick = { recoveryMode = RecoveryMode.QUESTIONS }) {
                            Text("Answer recovery questions")
                        }
                    }
                    TextButton(onClick = { recoveryMode = RecoveryMode.CODE }) {
                        Text("Use one-time recovery code")
                    }
                    TextButton(onClick = { recoveryMode = RecoveryMode.ERASE_CONFIRMATION }) {
                        Text("Erase all app data (last resort)")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { recoveryMode = null }) { Text("Cancel") }
            }
        )
        RecoveryMode.QUESTIONS -> QuestionRecoveryDialog(
            questions = recoveryQuestions,
            onDismiss = { recoveryMode = RecoveryMode.OPTIONS },
            onRecover = { answers, newPin, confirmation ->
                onRecoverWithQuestions(answers, newPin, confirmation)
            }
        )
        RecoveryMode.CODE -> CodeRecoveryDialog(
            onDismiss = { recoveryMode = RecoveryMode.OPTIONS },
            onRecover = { code, newPin, confirmation ->
                onRecoverWithCode(code, newPin, confirmation)
            }
        )
        RecoveryMode.ERASE_CONFIRMATION -> AlertDialog(
            onDismissRequest = { recoveryMode = RecoveryMode.OPTIONS },
            title = { Text("Erase all Tally Register data?") },
            text = {
                Text(
                    "This permanently deletes every project, report, tally, template, backup preference, and PIN stored by this app on this device. This cannot be undone. Export a backup first if you still have access to one."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmErase = true
                    recoveryMode = null
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { recoveryMode = RecoveryMode.OPTIONS }) { Text("Cancel") }
            }
        )
        null -> Unit
    }
    if (confirmErase) {
        AlertDialog(
            onDismissRequest = { confirmErase = false },
            title = { Text("Confirm permanent deletion") },
            text = { Text("There is no way to recover this local data. Delete everything now?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmErase = false
                    onEraseLocalData()
                }) { Text("Erase everything") }
            },
            dismissButton = {
                TextButton(onClick = { confirmErase = false }) { Text("Keep my data") }
            }
        )
    }
}

@Composable
private fun QuestionRecoveryDialog(
    questions: List<PinRecoveryQuestion>,
    onDismiss: () -> Unit,
    onRecover: (List<String>, CharArray, CharArray) -> Unit
) {
    val answers = remember(questions) { mutableStateListOf("", "", "") }
    var newPin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Answer your recovery questions") },
        text = {
            Column(
                Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                questions.forEachIndexed { index, question ->
                    OutlinedTextField(
                        value = answers[index],
                        onValueChange = { answers[index] = it },
                        label = { Text(question.prompt) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                RecoveryPinInput("New PIN", newPin) { newPin = it }
                RecoveryPinInput("Confirm new PIN", confirmation) { confirmation = it }
            }
        },
        confirmButton = {
            TextButton(
                enabled = answers.all { it.isNotBlank() } &&
                    newPin.length in 6..12 && confirmation.length in 6..12,
                onClick = { onRecover(answers.toList(), newPin.toCharArray(), confirmation.toCharArray()) }
            ) { Text("Reset PIN") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CodeRecoveryDialog(
    onDismiss: () -> Unit,
    onRecover: (CharArray, CharArray, CharArray) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Use your one-time recovery code") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Recovery code") },
                    singleLine = true
                )
                RecoveryPinInput("New PIN", newPin) { newPin = it }
                RecoveryPinInput("Confirm new PIN", confirmation) { confirmation = it }
            }
        },
        confirmButton = {
            TextButton(
                enabled = code.isNotBlank() && newPin.length in 6..12 && confirmation.length in 6..12,
                onClick = {
                    onRecover(code.toCharArray(), newPin.toCharArray(), confirmation.toCharArray())
                }
            ) { Text("Reset PIN") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RecoveryPinInput(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            if (input.length <= 12 && input.all(Char::isDigit)) onChange(input)
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        visualTransformation = PasswordVisualTransformation(),
        singleLine = true
    )
}

private enum class RecoveryMode { OPTIONS, QUESTIONS, CODE, ERASE_CONFIRMATION }

private const val RECOVERY_QUESTION_COUNT = 3
