package com.example.tallyingregister.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.tallyingregister.data.local.ReportingFrequency
import com.example.tallyingregister.domain.formatReportingPeriod
import com.example.tallyingregister.domain.reportingPeriodFor
import com.example.tallyingregister.domain.validateReportingPeriodStart
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportingPeriodFields(
    frequency: ReportingFrequency,
    initialDate: LocalDate,
    onDateChange: (LocalDate?) -> Unit
) {
    val today = remember { LocalDate.now() }
    var datePickerOpen by remember(frequency, initialDate) { mutableStateOf(false) }
    val normalizedInitialDate = remember(frequency, initialDate) {
        when (frequency) {
            ReportingFrequency.WEEKLY -> reportingPeriodFor(initialDate, frequency).start
            ReportingFrequency.MONTHLY -> initialDate.withDayOfMonth(1)
            ReportingFrequency.DAILY -> initialDate
        }
    }
    var date by remember(frequency, initialDate) { mutableStateOf(normalizedInitialDate) }
    var month by remember(frequency, initialDate) { mutableStateOf(normalizedInitialDate.month) }
    var year by remember(frequency, initialDate) { mutableStateOf(normalizedInitialDate.year.toString()) }
    var monthMenuOpen by remember { mutableStateOf(false) }
    var monthlyError by remember(frequency, initialDate) { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (frequency) {
            ReportingFrequency.DAILY, ReportingFrequency.WEEKLY -> {
                OutlinedTextField(
                    value = date.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault())),
                    onValueChange = {},
                    readOnly = true,
                    label = {
                        Text(if (frequency == ReportingFrequency.WEEKLY) "Week starting Monday" else "Report date")
                    },
                    trailingIcon = {
                        IconButton(onClick = { datePickerOpen = true }) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = "Choose date")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Text(
                    if (frequency == ReportingFrequency.WEEKLY) {
                        "Select a Monday. The week may continue beyond today."
                    } else "Future dates are not available.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ReportingFrequency.MONTHLY -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(
                        expanded = monthMenuOpen,
                        onExpandedChange = { monthMenuOpen = it },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = month.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Month") },
                            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = monthMenuOpen,
                            onDismissRequest = { monthMenuOpen = false }
                        ) {
                            Month.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(option.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()))
                                    },
                                    onClick = {
                                        month = option
                                        monthMenuOpen = false
                                        monthlyError = null
                                        val selected = year.toIntOrNull()?.let { runCatching {
                                            LocalDate.of(it, option, 1)
                                        }.getOrNull() }
                                        val valid = selected?.takeIf {
                                            runCatching { validateReportingPeriodStart(it, frequency, today) }
                                                .isSuccess
                                        }
                                        monthlyError = if (selected == null) "Enter a valid year."
                                        else if (valid == null) "Select a month that has started and is not in the future."
                                        else null
                                        onDateChange(valid)
                                    }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = year,
                        onValueChange = { value ->
                            if (value.length <= 4 && value.all(Char::isDigit)) {
                                year = value
                                val selected = value.toIntOrNull()?.let { runCatching {
                                    LocalDate.of(it, month, 1)
                                }.getOrNull() }
                                val valid = selected?.takeIf {
                                    runCatching { validateReportingPeriodStart(it, frequency, today) }
                                        .isSuccess
                                }
                                monthlyError = when {
                                    selected == null -> "Enter a valid year."
                                    valid == null -> "Select a month that has started and is not in the future."
                                    else -> null
                                }
                                onDateChange(valid)
                            }
                        },
                        label = { Text("Year") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        isError = monthlyError != null
                    )
                }
                monthlyError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        val selected = when (frequency) {
            ReportingFrequency.DAILY, ReportingFrequency.WEEKLY -> {
                date.takeIf {
                    runCatching { validateReportingPeriodStart(it, frequency, today) }.isSuccess
                }
            }
            ReportingFrequency.MONTHLY -> year.toIntOrNull()?.let {
                runCatching { LocalDate.of(it, month, 1) }.getOrNull()
            }?.takeIf {
                runCatching { validateReportingPeriodStart(it, frequency, today) }.isSuccess
            }
        }
        if (selected != null) {
            Text(
                "Period: ${formatReportingPeriod(selected, frequency)}",
                style = MaterialTheme.typography.labelLarge
            )
        }
    }

    if (datePickerOpen) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.toEpochDay() * MILLIS_PER_DAY,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val date = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                    return !date.isAfter(today) &&
                        (frequency != ReportingFrequency.WEEKLY || date.dayOfWeek.value == 1)
                }

                override fun isSelectableYear(year: Int): Boolean = year <= today.year
            }
        )
        DatePickerDialog(
            onDismissRequest = { datePickerOpen = false },
            confirmButton = {
                TextButton(
                    enabled = pickerState.selectedDateMillis != null,
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                        val selectedDate = Instant.ofEpochMilli(millis)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                        date = selectedDate
                        onDateChange(selectedDate)
                        }
                        datePickerOpen = false
                    }
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { datePickerOpen = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

private const val MILLIS_PER_DAY = 86_400_000L
