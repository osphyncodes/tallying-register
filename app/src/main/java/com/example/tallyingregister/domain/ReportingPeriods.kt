package com.example.tallyingregister.domain

import com.example.tallyingregister.data.local.ReportingFrequency
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters
import java.time.format.DateTimeFormatter
import java.util.Locale

data class PeriodRange(
    val key: String,
    val start: LocalDate,
    val end: LocalDate
)

fun reportingPeriodFor(date: LocalDate, frequency: ReportingFrequency): PeriodRange =
    when (frequency) {
        ReportingFrequency.DAILY ->
            PeriodRange(date.toString(), date, date)
        ReportingFrequency.WEEKLY -> {
            val start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val end = start.plusDays(6)
            val weekYear = date.get(IsoFields.WEEK_BASED_YEAR)
            val week = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
            PeriodRange("%04d-W%02d".format(weekYear, week), start, end)
        }
        ReportingFrequency.MONTHLY -> {
            val start = date.withDayOfMonth(1)
            PeriodRange(start.toString().substring(0, 7), start, start.plusMonths(1).minusDays(1))
        }
    }

fun reportingPeriodForIsoWeek(weekBasedYear: Int, week: Int): PeriodRange {
    require(weekBasedYear in 1..9999) { "ISO week-year must be between 1 and 9999." }
    val weeksInYear = LocalDate.of(weekBasedYear, 12, 28)
        .get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
    require(week in 1..weeksInYear) {
        "Week must be between 1 and $weeksInYear for $weekBasedYear."
    }
    val monday = LocalDate.of(weekBasedYear, 1, 4)
        .with(IsoFields.WEEK_OF_WEEK_BASED_YEAR, week.toLong())
        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    require(
        monday.get(IsoFields.WEEK_BASED_YEAR) == weekBasedYear &&
            monday.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) == week
    ) { "That is not a valid ISO week." }
    return reportingPeriodFor(monday, ReportingFrequency.WEEKLY)
}

fun validateReportingPeriodStart(
    date: LocalDate,
    frequency: ReportingFrequency,
    today: LocalDate = LocalDate.now()
) {
    require(date <= today) { "Future reporting periods are not allowed." }
    when (frequency) {
        ReportingFrequency.DAILY -> Unit
        ReportingFrequency.WEEKLY -> require(date.dayOfWeek == DayOfWeek.MONDAY) {
            "Weekly reporting periods must start on a Monday."
        }
        ReportingFrequency.MONTHLY -> require(
            date.withDayOfMonth(1) <= today.withDayOfMonth(1)
        ) { "Select a month that has started and is not in the future." }
    }
}

fun formatReportingPeriod(date: LocalDate, frequency: ReportingFrequency): String =
    when (frequency) {
        ReportingFrequency.DAILY ->
            date.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault()))
        ReportingFrequency.WEEKLY -> {
            val range = reportingPeriodFor(date, frequency)
            "${range.start.dayOfMonth} - ${
                range.end.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault()))
            }"
        }
        ReportingFrequency.MONTHLY ->
            date.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault()))
    }
