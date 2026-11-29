package com.example.tallyingregister.data

import androidx.room.withTransaction
import com.example.tallyingregister.data.local.ElementEntity
import com.example.tallyingregister.data.local.PeriodStatus
import com.example.tallyingregister.data.local.ProjectEntity
import com.example.tallyingregister.data.local.ProjectTemplateEntity
import com.example.tallyingregister.data.local.ReportingFrequency
import com.example.tallyingregister.data.local.ReportingPeriodEntity
import com.example.tallyingregister.data.local.SectionEntity
import com.example.tallyingregister.data.local.TallyCountEntity
import com.example.tallyingregister.data.local.TallyDatabase
import com.example.tallyingregister.data.local.TallyEventEntity
import com.example.tallyingregister.data.local.TemplateElementEntity
import com.example.tallyingregister.data.local.TemplateSectionEntity
import com.example.tallyingregister.domain.reportingPeriodFor
import com.example.tallyingregister.domain.validateReportingPeriodStart
import java.time.LocalDate
class TallyRepository(private val database: TallyDatabase) {
    private val dao = database.tallyDao()

    fun observeProjects() = dao.observeActiveProjects()
    fun observeArchivedProjects() = dao.observeArchivedProjects()
    fun observeSectionCount(projectId: Long) = dao.observeSectionCount(projectId)
    fun observeCurrentPeriodTotal(projectId: Long, periodKey: String) =
        dao.observeCurrentPeriodTotal(projectId, periodKey)
    fun observePeriodStatus(projectId: Long, periodKey: String) =
        dao.observePeriodStatus(projectId, periodKey)
    fun observeSections(projectId: Long) = dao.observeSections(projectId)
    fun observeSectionsWithElements(projectId: Long) = dao.observeSectionsWithElements(projectId)
    fun observeElements(sectionId: Long) = dao.observeElements(sectionId)
    fun observePeriods(projectId: Long) = dao.observePeriods(projectId)
    fun observeSectionTallies(periodId: Long, sectionId: Long) =
        dao.observeSectionTallies(periodId, sectionId)
    fun observePeriodTallies(periodId: Long) = dao.observePeriodTallies(periodId)
    fun observeSectionTotals(projectId: Long, periodId: Long) =
        dao.observeSectionTotals(projectId, periodId)
    fun observeReportSectionTotals(periodId: Long) = dao.observeReportSectionTotals(periodId)
    fun observePeriodTotal(periodId: Long) = dao.observePeriodTotal(periodId)
    fun observeEvents(periodId: Long) = dao.observeEvents(periodId)
    fun observeTemplates() = dao.observeTemplates()
    suspend fun getProject(id: Long) = dao.getProject(id)
    suspend fun getPeriod(id: Long) = dao.getPeriod(id)
    suspend fun getSection(id: Long) = dao.getSection(id)

    suspend fun createProject(
        name: String,
        description: String,
        frequency: ReportingFrequency
    ): Long {
        val validName = name.trim().requireName("Project")
        val now = System.currentTimeMillis()
        return dao.insertProject(ProjectEntity(
            name = validName,
            description = description.trim(),
            frequency = frequency,
            createdAt = now,
            updatedAt = now
        ))
    }

    suspend fun createProject(
        name: String,
        description: String,
        frequency: ReportingFrequency,
        periodStart: LocalDate
    ): Long = database.withTransaction {
        validateReportingPeriodStart(periodStart, frequency)
        val validName = name.trim().requireName("Project")
        val now = System.currentTimeMillis()
        val projectId = dao.insertProject(ProjectEntity(
            name = validName,
            description = description.trim(),
            frequency = frequency,
            createdAt = now,
            updatedAt = now
        ))
        val range = reportingPeriodFor(periodStart, frequency)
        dao.insertPeriod(ReportingPeriodEntity(
            projectId = projectId,
            periodKey = range.key,
            startDate = range.start.toString(),
            endDate = range.end.toString(),
            createdAt = now,
            updatedAt = now
        ))
        projectId
    }

    suspend fun updateProject(
        id: Long,
        name: String,
        description: String,
        frequency: ReportingFrequency
    ) {
        val project = dao.getProject(id) ?: error("Project no longer exists.")
        require(project.frequency == frequency || !dao.hasReportingPeriods(id)) {
            "Reporting frequency cannot change after periods are saved. Create a separate project for another frequency."
        }
        dao.updateProject(id, name.trim().requireName("Project"), description.trim(), frequency,
            System.currentTimeMillis())
    }

    suspend fun archiveProject(id: Long, archived: Boolean) {
        dao.getProject(id) ?: error("Project no longer exists.")
        dao.setProjectArchived(id, archived, System.currentTimeMillis())
    }

    suspend fun deleteProject(id: Long) = database.withTransaction {
        dao.getProject(id) ?: error("Project no longer exists.")
        dao.deleteProjectTallies(id)
        dao.deleteProjectEvents(id)
        dao.deleteProjectPeriods(id)
        dao.deleteProjectElements(id)
        dao.deleteProjectSections(id)
        dao.deleteProject(id)
    }

    suspend fun createSection(projectId: Long, name: String): Long = database.withTransaction {
        val project = dao.getProject(projectId) ?: error("Project no longer exists.")
        val validName = name.trim().requireName("Section")
        require(!dao.hasSectionName(project.id, validName)) { "A section with that name already exists." }
        val now = System.currentTimeMillis()
        dao.insertSection(SectionEntity(
            projectId = projectId,
            name = validName,
            position = dao.nextSectionPosition(projectId),
            createdAt = now,
            updatedAt = now
        ))
    }

    suspend fun duplicateSection(sourceId: Long, name: String, periodId: Long) =
        database.withTransaction {
            val source = dao.getSection(sourceId) ?: error("Section no longer exists.")
            val period = dao.getPeriod(periodId) ?: error("Reporting period no longer exists.")
            check(period.projectId == source.projectId) { "Section and report do not belong to the same project." }
            check(period.status == PeriodStatus.OPEN) { "Completed reports are read-only." }
            val validName = name.trim().requireName("Section")
            require(!dao.hasSectionName(source.projectId, validName)) {
                "A section with that name already exists."
            }
            val now = System.currentTimeMillis()
            val newSectionPosition = dao.nextSectionPosition(source.projectId)
            val sectionId = dao.insertSection(SectionEntity(
                projectId = source.projectId,
                name = validName,
                position = newSectionPosition,
                createdAt = now,
                updatedAt = now
            ))
            dao.getElements(sourceId).forEach { sourceElement ->
                val elementId = dao.insertElement(ElementEntity(
                    sectionId = sectionId,
                    name = sourceElement.name,
                    position = sourceElement.position,
                    createdAt = now,
                    updatedAt = now
                ))
                dao.insertTally(TallyCountEntity(
                    periodId = periodId,
                    elementId = elementId,
                    sectionNameSnapshot = validName,
                    elementNameSnapshot = sourceElement.name,
                    sectionPositionSnapshot = newSectionPosition,
                    elementPositionSnapshot = sourceElement.position,
                    updatedAt = now
                ))
            }
            sectionId
        }

    suspend fun renameSection(id: Long, name: String) = database.withTransaction {
        val section = dao.getSection(id) ?: error("Section no longer exists.")
        val validName = name.trim().requireName("Section")
        require(!dao.hasSectionName(section.projectId, validName, id)) {
            "A section with that name already exists."
        }
        dao.renameSection(id, validName, System.currentTimeMillis())
    }

    suspend fun archiveSection(id: Long, archived: Boolean) {
        dao.getSection(id) ?: error("Section no longer exists.")
        dao.setSectionArchived(id, archived, System.currentTimeMillis())
    }

    suspend fun reorderSections(idsInOrder: List<Long>) = database.withTransaction {
        idsInOrder.forEachIndexed { index, id ->
            dao.setSectionPosition(id, index, System.currentTimeMillis())
        }
    }

    suspend fun createElement(sectionId: Long, name: String, periodId: Long? = null): Long =
        database.withTransaction {
            val section = dao.getSection(sectionId) ?: error("Section no longer exists.")
            val validName = name.trim().requireName("Element")
            require(!dao.hasElementName(sectionId, validName)) {
                "An element with that name already exists in this section."
            }
            val now = System.currentTimeMillis()
            val element = ElementEntity(
                sectionId = sectionId,
                name = validName,
                position = dao.nextElementPosition(sectionId),
                createdAt = now,
                updatedAt = now
            )
            val elementId = dao.insertElement(element)
            if (periodId != null) {
                val period = dao.getPeriod(periodId) ?: error("Reporting period no longer exists.")
                check(period.status == PeriodStatus.OPEN) { "Completed reports are read-only." }
                dao.insertTally(TallyCountEntity(
                    periodId = periodId,
                    elementId = elementId,
                    sectionNameSnapshot = section.name,
                    elementNameSnapshot = element.name,
                    sectionPositionSnapshot = section.position,
                    elementPositionSnapshot = element.position,
                    updatedAt = now
                ))
            }
            elementId
        }

    suspend fun renameElement(id: Long, name: String) = database.withTransaction {
        val element = dao.getElement(id) ?: error("Element no longer exists.")
        val validName = name.trim().requireName("Element")
        require(!dao.hasElementName(element.sectionId, validName, id)) {
            "An element with that name already exists in this section."
        }
        dao.renameElement(id, validName, System.currentTimeMillis())
    }

    suspend fun archiveElement(id: Long, archived: Boolean) {
        dao.getElement(id) ?: error("Element no longer exists.")
        dao.setElementArchived(id, archived, System.currentTimeMillis())
    }

    suspend fun reorderElements(idsInOrder: List<Long>) = database.withTransaction {
        idsInOrder.forEachIndexed { index, id ->
            dao.setElementPosition(id, index, System.currentTimeMillis())
        }
    }

    suspend fun ensureCurrentPeriod(projectId: Long, date: LocalDate = LocalDate.now()): Long =
        ensurePeriod(projectId, date)

    suspend fun ensurePeriod(projectId: Long, date: LocalDate): Long =
        database.withTransaction {
            val project = dao.getProject(projectId) ?: error("Project no longer exists.")
            val range = reportingPeriodFor(date, project.frequency)
            validateReportingPeriodStart(range.start, project.frequency)
            val now = System.currentTimeMillis()
            val existing = dao.getPeriod(projectId, range.key)
            val periodId = existing?.id ?: dao.insertPeriod(ReportingPeriodEntity(
                projectId = projectId,
                periodKey = range.key,
                startDate = range.start.toString(),
                endDate = range.end.toString(),
                createdAt = now,
                updatedAt = now
            )).let { insertedId ->
                if (insertedId == -1L) dao.getPeriod(projectId, range.key)?.id
                    ?: error("Unable to create reporting period.")
                else insertedId
            }
            val period = dao.getPeriod(periodId) ?: error("Unable to load reporting period.")
            if (period.status == PeriodStatus.OPEN) dao.initializeCounts(periodId, projectId, now)
            periodId
        }

    suspend fun updatePeriod(periodId: Long, date: LocalDate) = database.withTransaction {
        val period = dao.getPeriod(periodId) ?: error("Reporting period no longer exists.")
        val project = dao.getProject(period.projectId) ?: error("Project no longer exists.")
        validateReportingPeriodStart(date, project.frequency)
        val range = reportingPeriodFor(date, project.frequency)
        dao.updatePeriod(
            periodId = periodId,
            periodKey = range.key,
            startDate = range.start.toString(),
            endDate = range.end.toString(),
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun deletePeriod(periodId: Long) {
        dao.getPeriod(periodId) ?: error("Reporting period no longer exists.")
        dao.deletePeriod(periodId)
    }

    suspend fun openProject(projectId: Long): Long {
        dao.getProject(projectId) ?: error("Project no longer exists.")
        return dao.getLatestPeriod(projectId)?.id ?: ensureCurrentPeriod(projectId)
    }

    suspend fun setPeriodStatus(periodId: Long, status: PeriodStatus) {
        val period = dao.getPeriod(periodId) ?: error("Reporting period no longer exists.")
        dao.setPeriodStatus(
            periodId,
            status,
            if (status == PeriodStatus.COMPLETED) System.currentTimeMillis() else null,
            System.currentTimeMillis()
        )
    }

    suspend fun adjustTally(
        periodId: Long,
        elementId: Long,
        amount: Long,
        action: String = "ADJUST"
    ) = database.withTransaction {
        require(amount != 0L) { "Adjustment must be greater than zero." }
        val period = dao.getPeriod(periodId) ?: error("Reporting period no longer exists.")
        check(period.status == PeriodStatus.OPEN) { "Completed reports are read-only." }
        val tally = dao.getTally(periodId, elementId) ?: error("Tally is not initialized for this period.")
        val updated = try {
            Math.addExact(tally.count, amount)
        } catch (_: ArithmeticException) {
            error("The tally is too large to update.")
        }
        require(updated >= 0L) { "Tally cannot be negative." }
        val now = System.currentTimeMillis()
        dao.updateTally(tally.id, updated, now)
        dao.insertEvent(TallyEventEntity(
            periodId = periodId,
            elementId = elementId,
            changeAmount = amount,
            previousCount = tally.count,
            newCount = updated,
            actionType = action,
            createdAt = now
        ))
    }

    suspend fun undoLastTally(periodId: Long) = database.withTransaction {
        val period = dao.getPeriod(periodId) ?: error("Reporting period no longer exists.")
        check(period.status == PeriodStatus.OPEN) { "Completed reports are read-only." }
        val event = dao.latestUndoableEvent(periodId) ?: error("There is no tally action to undo.")
        val tally = dao.getTally(periodId, event.elementId) ?: error("Tally no longer exists.")
        val reverseAmount = try {
            Math.negateExact(event.changeAmount)
        } catch (_: ArithmeticException) {
            error("This tally action cannot be undone safely.")
        }
        val updated = try {
            Math.addExact(tally.count, reverseAmount)
        } catch (_: ArithmeticException) {
            error("Undo would exceed the supported tally range.")
        }
        require(updated >= 0L) { "Undo would make the tally negative." }
        val now = System.currentTimeMillis()
        dao.updateTally(tally.id, updated, now)
        dao.insertEvent(TallyEventEntity(
            periodId = periodId,
            elementId = event.elementId,
            changeAmount = reverseAmount,
            previousCount = tally.count,
            newCount = updated,
            actionType = "UNDO:${event.id}",
            createdAt = now
        ))
    }

    suspend fun resetSection(periodId: Long, sectionId: Long) = database.withTransaction {
        val period = dao.getPeriod(periodId) ?: error("Reporting period no longer exists.")
        check(period.status == PeriodStatus.OPEN) { "Completed reports are read-only." }
        val now = System.currentTimeMillis()
        dao.getSectionTallies(periodId, sectionId).forEach { row ->
            if (row.count > 0) {
                dao.updateTally(row.id, 0, now)
                dao.insertEvent(TallyEventEntity(
                    periodId = periodId,
                    elementId = row.elementId,
                    changeAmount = -row.count,
                    previousCount = row.count,
                    newCount = 0,
                    actionType = "RESET",
                    createdAt = now
                ))
            }
        }
    }

    suspend fun saveAsTemplate(projectId: Long, templateName: String): Long =
        database.withTransaction {
            val project = dao.getProject(projectId) ?: error("Project no longer exists.")
            val now = System.currentTimeMillis()
            val templateId = dao.insertTemplate(ProjectTemplateEntity(
                name = templateName.trim().requireName("Template"),
                description = project.description,
                createdAt = now,
                updatedAt = now
            ))
            dao.getSectionsWithElementsOnce(projectId).forEach { section ->
                val templateSectionId = dao.insertTemplateSection(TemplateSectionEntity(
                    templateId = templateId,
                    name = section.section.name,
                    position = section.section.position
                ))
                section.elements.filterNot { it.isArchived }.forEach { element ->
                    dao.insertTemplateElement(TemplateElementEntity(
                        templateSectionId = templateSectionId,
                        name = element.name,
                        position = element.position
                    ))
                }
            }
            templateId
        }

    suspend fun createProjectFromTemplate(
        templateId: Long,
        projectName: String,
        frequency: ReportingFrequency,
        periodStart: LocalDate
    ): Long = database.withTransaction {
        dao.getTemplate(templateId) ?: error("Template no longer exists.")
        validateReportingPeriodStart(periodStart, frequency)
        val now = System.currentTimeMillis()
        val templateSections = dao.getTemplateSections(templateId)
        val projectId = dao.insertProject(ProjectEntity(
            name = projectName.trim().requireName("Project"),
            frequency = frequency,
            description = "",
            createdAt = now,
            updatedAt = now
        ))
        templateSections.forEach { templateSection ->
            val sectionId = dao.insertSection(SectionEntity(
                projectId = projectId,
                name = templateSection.name,
                position = templateSection.position
            ))
            dao.getTemplateElements(templateSection.id).forEach { templateElement ->
                dao.insertElement(ElementEntity(
                    sectionId = sectionId,
                    name = templateElement.name,
                    position = templateElement.position
                ))
            }
        }
        val range = reportingPeriodFor(periodStart, frequency)
        val periodId = dao.insertPeriod(ReportingPeriodEntity(
            projectId = projectId,
            periodKey = range.key,
            startDate = range.start.toString(),
            endDate = range.end.toString(),
            createdAt = now,
            updatedAt = now
        ))
        dao.initializeCounts(periodId, projectId, now)
        projectId
    }

    suspend fun updateTemplate(id: Long, name: String, description: String) {
        dao.getTemplate(id) ?: error("Template no longer exists.")
        dao.updateTemplate(
            id,
            name.trim().requireName("Template"),
            description.trim(),
            System.currentTimeMillis()
        )
    }

    suspend fun deleteTemplate(id: Long) {
        dao.getTemplate(id) ?: error("Template no longer exists.")
        dao.deleteTemplate(id)
    }
}

private fun String.requireName(type: String): String =
    trim().also { require(it.isNotEmpty()) { "$type name is required." } }
