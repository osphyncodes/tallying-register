package com.example.tallyingregister

import com.example.tallyingregister.data.local.ReportingFrequency
import com.example.tallyingregister.domain.reportingPeriodFor
import com.example.tallyingregister.domain.reportingPeriodForIsoWeek
import com.example.tallyingregister.domain.formatReportingPeriod
import com.example.tallyingregister.domain.validateReportingPeriodStart
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportingPeriodsTest {
    @Test
    fun dailyPeriodUsesSingleDate() {
        val date = LocalDate.of(2027, 1, 15)
        val period = reportingPeriodFor(date, ReportingFrequency.DAILY)

        assertEquals("2027-01-15", period.key)
        assertEquals(date, period.start)
        assertEquals(date, period.end)
    }

    @Test
    fun weeklyPeriodUsesIsoWeekAtYearBoundary() {
        val period = reportingPeriodFor(
            LocalDate.of(2021, 1, 1),
            ReportingFrequency.WEEKLY
        )

        assertEquals("2020-W53", period.key)
        assertEquals(LocalDate.of(2020, 12, 28), period.start)
        assertEquals(LocalDate.of(2021, 1, 3), period.end)
    }

    @Test
    fun monthlyPeriodUsesCalendarMonthBounds() {
        val period = reportingPeriodFor(
            LocalDate.of(2024, 2, 18),
            ReportingFrequency.MONTHLY
        )

        assertEquals("2024-02", period.key)
        assertEquals(LocalDate.of(2024, 2, 1), period.start)
        assertEquals(LocalDate.of(2024, 2, 29), period.end)
    }

    @Test
    fun manuallyChosenIsoWeekUsesCorrectMondayThroughSundayRange() {
        val period = reportingPeriodForIsoWeek(2020, 53)

        assertEquals("2020-W53", period.key)
        assertEquals(LocalDate.of(2020, 12, 28), period.start)
        assertEquals(LocalDate.of(2021, 1, 3), period.end)
    }

    @Test
    fun periodLabelsUseReadableWeeklyAndMonthlyFormats() {
        val originalLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            assertEquals(
                "30 - 06 Dec 2026",
                formatReportingPeriod(LocalDate.of(2026, 11, 30), ReportingFrequency.WEEKLY)
            )
            assertEquals(
                "Dec 2026",
                formatReportingPeriod(LocalDate.of(2026, 12, 1), ReportingFrequency.MONTHLY)
            )
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun startedMondayIsValidEvenWhenItsWeekHasNotFinished() {
        validateReportingPeriodStart(
            LocalDate.of(2026, 11, 23),
            ReportingFrequency.WEEKLY,
            LocalDate.of(2026, 11, 25)
        )
    }

    @Test
    fun weeklyPeriodsMustStartOnMonday() {
        val exception = runCatching {
            validateReportingPeriodStart(
                LocalDate.of(2026, 11, 24),
                ReportingFrequency.WEEKLY,
                LocalDate.of(2026, 11, 25)
            )
        }.exceptionOrNull()
        assertTrue(exception is IllegalArgumentException)
    }

    @Test
    fun dailyAndMonthlyPeriodsRejectFutureDates() {
        assertTrue(runCatching {
            validateReportingPeriodStart(
                LocalDate.of(2026, 11, 26),
                ReportingFrequency.DAILY,
                LocalDate.of(2026, 11, 25)
            )
        }.isFailure)
        assertTrue(runCatching {
            validateReportingPeriodStart(
                LocalDate.of(2026, 12, 1),
                ReportingFrequency.MONTHLY,
                LocalDate.of(2026, 11, 25)
            )
        }.isFailure)
    }

    @Test(expected = IllegalArgumentException::class)
    fun manuallyChosenIsoWeekRejectsWeekNotPresentInYear() {
        reportingPeriodForIsoWeek(2021, 53)
    }
}
