package com.example.tallyingregister

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.tallyingregister.data.TallyRepository
import com.example.tallyingregister.data.backup.BackupService
import com.example.tallyingregister.data.export.ReportExportData
import com.example.tallyingregister.data.export.ReportExporter
import com.example.tallyingregister.data.local.PeriodStatus
import com.example.tallyingregister.data.local.ProjectEntity
import com.example.tallyingregister.data.local.ReportingFrequency
import com.example.tallyingregister.data.local.ReportingPeriodEntity
import com.example.tallyingregister.data.local.SectionEntity
import com.example.tallyingregister.data.local.TallyCountEntity
import com.example.tallyingregister.data.local.TallyDatabase
import java.time.LocalDate
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TallyDatabaseTest {
    private lateinit var database: TallyDatabase

    @Before
    fun createDatabase() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            TallyDatabase::class.java
        ).build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun periodAndTallyUniquenessAndZeroInitialization() = runBlocking {
        val dao = database.tallyDao()
        val projectId = dao.insertProject(ProjectEntity(name = "Report", frequency = ReportingFrequency.DAILY))
        val sectionId = dao.insertSection(SectionEntity(projectId = projectId, name = "Section", position = 0))
        val elementId = dao.insertElement(
            com.example.tallyingregister.data.local.ElementEntity(
                sectionId = sectionId,
                name = "Item",
                position = 0
            )
        )
        val period = ReportingPeriodEntity(
            projectId = projectId,
            periodKey = "2027-01-15",
            startDate = "2027-01-15",
            endDate = "2027-01-15"
        )
        val periodId = dao.insertPeriod(period)
        assertTrue(periodId > 0)
        assertEquals(-1L, dao.insertPeriod(period.copy(id = 0)))

        dao.initializeCounts(periodId, projectId, System.currentTimeMillis())
        assertEquals(0L, dao.getTally(periodId, elementId)?.count)
        assertEquals(
            -1L,
            dao.insertTally(
                TallyCountEntity(
                    periodId = periodId,
                    elementId = elementId,
                    sectionNameSnapshot = "Section",
                    elementNameSnapshot = "Item",
                    sectionPositionSnapshot = 0,
                    elementPositionSnapshot = 0
                )
            )
        )
    }

    @Test
    fun repositoryPersistsTallyEventsAndRejectsNegativeCounts() = runBlocking {
        val repository = TallyRepository(database)
        val projectId = repository.createProject("Report", "", ReportingFrequency.DAILY)
        val periodId = repository.ensureCurrentPeriod(projectId)
        val sectionId = repository.createSection(projectId, "Section")
        val elementId = repository.createElement(sectionId, "Item", periodId)

        repository.adjustTally(periodId, elementId, 3, "INCREMENT")
        assertEquals(3L, database.tallyDao().getTally(periodId, elementId)?.count)
        assertEquals(1, repository.observeEvents(periodId).first().size)

        try {
            repository.adjustTally(periodId, elementId, -4, "DECREMENT")
            throw AssertionError("Expected negative adjustment to be rejected")
        } catch (_: IllegalArgumentException) {
            assertEquals(3L, database.tallyDao().getTally(periodId, elementId)?.count)
        }

        @Test
        fun duplicateSectionCopiesElementsWithZeroCountsInTheActivePeriod() = runBlocking {
            val repository = TallyRepository(database)
            val projectId = repository.createProject("Duplicate", "", ReportingFrequency.DAILY)
            val periodId = repository.ensureCurrentPeriod(projectId)
            val sourceId = repository.createSection(projectId, "Source")
            val sourceElementId = repository.createElement(sourceId, "Item", periodId)
            repository.adjustTally(periodId, sourceElementId, 5)

            val duplicateId = repository.duplicateSection(sourceId, "Copy", periodId)
            val duplicateElements = database.tallyDao().getElements(duplicateId)

            assertEquals(1, duplicateElements.size)
            val duplicateTally = database.tallyDao().getTally(periodId, duplicateElements.single().id)
            assertEquals(0L, duplicateTally?.count)
            assertEquals("Copy", duplicateTally?.sectionNameSnapshot)
            assertEquals(5L, database.tallyDao().getTally(periodId, sourceElementId)?.count)
        }

        @Test
        fun reportingPeriodsCanBeEditedAndDeletedWithTheirTallies() = runBlocking {
            val repository = TallyRepository(database)
            val projectId = repository.createProject("Periods", "", ReportingFrequency.DAILY)
            val periodId = repository.ensureCurrentPeriod(projectId)
            val sectionId = repository.createSection(projectId, "Section")
            val elementId = repository.createElement(sectionId, "Item", periodId)

            val editedDate = LocalDate.now().minusDays(1)
            repository.updatePeriod(periodId, editedDate)
            assertEquals(editedDate.toString(), database.tallyDao().getPeriod(periodId)?.startDate)

            repository.deletePeriod(periodId)
            assertEquals(null, database.tallyDao().getPeriod(periodId))
            assertEquals(null, database.tallyDao().getTally(periodId, elementId))
        }

        repository.undoLastTally(periodId)
        assertEquals(0L, database.tallyDao().getTally(periodId, elementId)?.count)
        assertEquals(PeriodStatus.OPEN, database.tallyDao().getPeriod(periodId)?.status)
    }

    @Test
    fun manuallyChosenPeriodsCreateIndependentPeriodsAndInitializeTallies() = runBlocking {
        val repository = TallyRepository(database)
        val projectId = repository.createProject("Manual daily report", "", ReportingFrequency.DAILY)
        val sectionId = repository.createSection(projectId, "Section")
        val elementId = repository.createElement(sectionId, "Item")

        val leapDayId = repository.ensurePeriod(projectId, LocalDate.of(2024, 2, 29))
        val nextDayId = repository.ensurePeriod(projectId, LocalDate.of(2024, 3, 1))

        assertTrue(leapDayId != nextDayId)
        assertEquals(leapDayId, repository.ensurePeriod(projectId, LocalDate.of(2024, 2, 29)))
        assertEquals(0L, database.tallyDao().getTally(leapDayId, elementId)?.count)
        assertEquals(0L, database.tallyDao().getTally(nextDayId, elementId)?.count)
        assertEquals("2024-02-29", database.tallyDao().getPeriod(leapDayId)?.periodKey)
    }

    @Test
    fun projectFrequencyCanChangeOnlyBeforeItsFirstReportingPeriod() = runBlocking {
        val repository = TallyRepository(database)
        val projectId = repository.createProject("Frequency", "", ReportingFrequency.DAILY)
        repository.updateProject(projectId, "Frequency", "", ReportingFrequency.MONTHLY)
        repository.ensureCurrentPeriod(projectId)

        try {
            repository.updateProject(projectId, "Frequency", "", ReportingFrequency.WEEKLY)
            throw AssertionError("A project with saved periods must keep its reporting frequency")
        } catch (_: IllegalArgumentException) {
            assertEquals(
                ReportingFrequency.MONTHLY,
                database.tallyDao().getProject(projectId)?.frequency
            )
        }
    }

    @Test
    fun foreignKeysRejectSectionsWithoutProjects() = runBlocking {
        try {
            database.tallyDao().insertSection(
                SectionEntity(projectId = 987654, name = "Orphan", position = 0)
            )
            throw AssertionError("Expected foreign key constraint")
        } catch (_: SQLiteConstraintException) {
            assertTrue(true)
        }
    }

    @Test
    fun encryptedBackupRestoresTransactionallyAndRejectsWrongPassword() = runBlocking {
        val repository = TallyRepository(database)
        val originalId = repository.createProject("Original", "keep", ReportingFrequency.MONTHLY)
        val periodId = repository.ensureCurrentPeriod(originalId)
        val sectionId = repository.createSection(originalId, "Overview")
        val elementId = repository.createElement(sectionId, "Count", periodId)
        repository.adjustTally(periodId, elementId, 17, "INCREMENT")
        val service = BackupService(database)
        val backupOutput = ByteArrayOutputStream()
        service.writeBackup(backupOutput, "correct horse".toCharArray())
        val backup = backupOutput.toByteArray()

        repository.createProject("Temporary", "", ReportingFrequency.DAILY)
        try {
            service.restoreBackup(backup, "wrong password".toCharArray())
            throw AssertionError("Wrong password should not restore the backup")
        } catch (_: IllegalStateException) {
            assertEquals(2, database.tallyDao().allProjects().size)
        }

        @Test
        fun allReportFormatsWriteToCallerOwnedOutputStreams() {
            val report = ReportExportData(
                projectName = "Report",
                frequency = "DAILY",
                periodKey = "29 Nov 2026",
                status = "OPEN",
                sections = emptyList(),
                elements = emptyList(),
                overallTotal = 0
            )
            val csv = ByteArrayOutputStream()
            ReportExporter.writeCsv(report, csv)
            assertTrue(csv.toByteArray().isNotEmpty())

            val xlsx = ByteArrayOutputStream()
            ReportExporter.writeXlsx(report, xlsx)
            assertTrue(xlsx.toByteArray().isNotEmpty())

            val pdf = ByteArrayOutputStream()
            ReportExporter.writePdf(report, pdf)
            assertTrue(pdf.toByteArray().toString(Charsets.US_ASCII).startsWith("%PDF"))
        }

        service.restoreBackup(backup, "correct horse".toCharArray())
        assertEquals(listOf("Original"), database.tallyDao().allProjects().map { it.name })
        assertEquals(17L, database.tallyDao().getTally(periodId, elementId)?.count)
    }

    @Test
    fun completedPeriodsAreReadOnlyAndHistoricalNamesRemainSnapshot() = runBlocking {
        val repository = TallyRepository(database)
        val projectId = repository.createProject("Snapshot report", "", ReportingFrequency.WEEKLY)
        val periodId = repository.ensureCurrentPeriod(projectId)
        val sectionId = repository.createSection(projectId, "Initial section")
        val elementId = repository.createElement(sectionId, "Initial element", periodId)
        repository.adjustTally(periodId, elementId, 4, "INCREMENT")
        repository.renameSection(sectionId, "Renamed section")
        repository.renameElement(elementId, "Renamed element")

        val historicalRow = repository.observePeriodTallies(periodId).first().single()
        assertEquals("Initial section", historicalRow.sectionNameSnapshot)
        assertEquals("Initial element", historicalRow.elementNameSnapshot)

        repository.setPeriodStatus(periodId, PeriodStatus.COMPLETED)
        try {
            repository.adjustTally(periodId, elementId, 1, "INCREMENT")
            throw AssertionError("Completed reports must be read-only")
        } catch (_: IllegalStateException) {
            assertEquals(4L, database.tallyDao().getTally(periodId, elementId)?.count)
        }
    }

    @Test
    fun undoReversesOnlyTheNewestUnreversedEvent() = runBlocking {
        val repository = TallyRepository(database)
        val projectId = repository.createProject("Undo report", "", ReportingFrequency.DAILY)
        val periodId = repository.ensureCurrentPeriod(projectId)
        val sectionId = repository.createSection(projectId, "Section")
        val elementId = repository.createElement(sectionId, "Item", periodId)

        repository.adjustTally(periodId, elementId, 5, "INCREMENT")
        repository.adjustTally(periodId, elementId, 2, "BULK_ADJUST")
        repository.adjustTally(periodId, elementId, 3, "INCREMENT")
        repository.undoLastTally(periodId)
        assertEquals(7L, database.tallyDao().getTally(periodId, elementId)?.count)
        repository.undoLastTally(periodId)
        assertEquals(5L, database.tallyDao().getTally(periodId, elementId)?.count)
    }

    @Test
    fun summaryAggregatesSectionsAndResetDoesNotTouchOtherSections() = runBlocking {
        val repository = TallyRepository(database)
        val projectId = repository.createProject("Summary report", "", ReportingFrequency.MONTHLY)
        val periodId = repository.ensureCurrentPeriod(projectId)
        val firstSection = repository.createSection(projectId, "First")
        val secondSection = repository.createSection(projectId, "Second")
        val firstElement = repository.createElement(firstSection, "A", periodId)
        repository.createElement(firstSection, "B", periodId)
        val secondElement = repository.createElement(secondSection, "C", periodId)
        repository.adjustTally(periodId, firstElement, 2, "INCREMENT")
        repository.adjustTally(periodId, secondElement, 4, "INCREMENT")

        assertEquals(6L, repository.observePeriodTotal(periodId).first())
        val summaries = repository.observeReportSectionTotals(periodId).first()
        assertEquals(2, summaries[0].elementCount)
        assertEquals(2L, summaries[0].total)
        assertEquals(4L, summaries[1].total)

        repository.resetSection(periodId, firstSection)
        assertEquals(0L, database.tallyDao().getTally(periodId, firstElement)?.count)
        assertEquals(4L, database.tallyDao().getTally(periodId, secondElement)?.count)
        assertEquals(4L, repository.observePeriodTotal(periodId).first())
    }

    @Test
    fun keystoreAutomaticBackupIsEncryptedAndRestorableOnDevice() = runBlocking {
        val repository = TallyRepository(database)
        val projectId = repository.createProject("Private name", "", ReportingFrequency.DAILY)
        val periodId = repository.ensureCurrentPeriod(projectId)
        val backupService = BackupService(database)
        val output = ByteArrayOutputStream()
        backupService.writeAutomaticBackup(output)
        val serializedBackup = output.toByteArray()
        assertTrue(!String(serializedBackup, Charsets.UTF_8).contains("Private name"))

        repository.createProject("Temporary", "", ReportingFrequency.MONTHLY)
        backupService.restoreBackup(serializedBackup)
        assertEquals(listOf("Private name"), database.tallyDao().allProjects().map { it.name })
        assertEquals(periodId, database.tallyDao().allPeriods().single().id)
    }
}
