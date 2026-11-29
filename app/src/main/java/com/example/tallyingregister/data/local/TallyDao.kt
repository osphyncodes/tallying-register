package com.example.tallyingregister.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class SectionWithElements(
    @androidx.room.Embedded val section: SectionEntity,
    @Relation(parentColumn = "id", entityColumn = "sectionId")
    val elements: List<ElementEntity>
)

data class TallyRow(
    val id: Long,
    val periodId: Long,
    val elementId: Long,
    val count: Long,
    val sectionNameSnapshot: String,
    val elementNameSnapshot: String,
    val sectionPositionSnapshot: Int,
    val elementPositionSnapshot: Int,
    val sectionId: Long,
    val sectionName: String,
    val sectionPosition: Int,
    val elementName: String,
    val elementPosition: Int
)

data class SectionTotalRow(
    val sectionId: Long,
    val sectionName: String,
    val sectionPosition: Int,
    val elementCount: Int,
    val total: Long
)

data class ReportSectionTotal(
    val sectionName: String,
    val sectionPosition: Int,
    val elementCount: Int,
    val total: Long
)

@Dao
interface TallyDao {
    @Query("SELECT * FROM projects WHERE isArchived = 0 ORDER BY updatedAt DESC, name COLLATE NOCASE")
    fun observeActiveProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE isArchived = 1 ORDER BY name COLLATE NOCASE")
    fun observeArchivedProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun getProject(id: Long): ProjectEntity?

    @Query("SELECT COUNT(*) FROM sections WHERE projectId = :projectId AND isArchived = 0")
    fun observeSectionCount(projectId: Long): Flow<Int>

    @Query(
        """
        SELECT COALESCE(SUM(c.count), 0)
        FROM reporting_periods r JOIN tally_counts c ON c.periodId = r.id
        WHERE r.projectId = :projectId AND r.periodKey = :periodKey
        """
    )
    fun observeCurrentPeriodTotal(projectId: Long, periodKey: String): Flow<Long>

    @Query("SELECT status FROM reporting_periods WHERE projectId = :projectId AND periodKey = :periodKey LIMIT 1")
    fun observePeriodStatus(projectId: Long, periodKey: String): Flow<PeriodStatus?>

    @Insert
    suspend fun insertProject(project: ProjectEntity): Long

    @Insert
    suspend fun insertProjects(projects: List<ProjectEntity>)

    @Query("SELECT * FROM projects")
    suspend fun allProjects(): List<ProjectEntity>

    @Query("UPDATE projects SET name = :name, description = :description, frequency = :frequency, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateProject(
        id: Long,
        name: String,
        description: String,
        frequency: ReportingFrequency,
        updatedAt: Long
    )

    @Query("UPDATE projects SET isArchived = :archived, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setProjectArchived(id: Long, archived: Boolean, updatedAt: Long)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProject(id: Long)

    @Query("SELECT * FROM sections WHERE projectId = :projectId AND isArchived = 0 ORDER BY position, id")
    fun observeSections(projectId: Long): Flow<List<SectionEntity>>

    @Transaction
    @Query("SELECT * FROM sections WHERE projectId = :projectId AND isArchived = 0 ORDER BY position, id")
    fun observeSectionsWithElements(projectId: Long): Flow<List<SectionWithElements>>

    @Transaction
    @Query("SELECT * FROM sections WHERE projectId = :projectId AND isArchived = 0 ORDER BY position, id")
    suspend fun getSectionsWithElementsOnce(projectId: Long): List<SectionWithElements>

    @Query("SELECT * FROM sections WHERE id = :sectionId")
    suspend fun getSection(sectionId: Long): SectionEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM sections WHERE projectId = :projectId AND lower(name) = lower(:name) AND isArchived = 0 AND (:excludeId IS NULL OR id != :excludeId))")
    suspend fun hasSectionName(projectId: Long, name: String, excludeId: Long? = null): Boolean

    @Insert
    suspend fun insertSection(section: SectionEntity): Long

    @Insert
    suspend fun insertSections(sections: List<SectionEntity>)

    @Query("SELECT * FROM sections")
    suspend fun allSections(): List<SectionEntity>

    @Query("UPDATE sections SET name = :name, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renameSection(id: Long, name: String, updatedAt: Long)

    @Query("UPDATE sections SET isArchived = :archived, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setSectionArchived(id: Long, archived: Boolean, updatedAt: Long)

    @Query("UPDATE sections SET position = :position, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setSectionPosition(id: Long, position: Int, updatedAt: Long)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM sections WHERE projectId = :projectId")
    suspend fun nextSectionPosition(projectId: Long): Int

    @Query("SELECT * FROM elements WHERE sectionId = :sectionId AND isArchived = 0 ORDER BY position, id")
    fun observeElements(sectionId: Long): Flow<List<ElementEntity>>

    @Query("SELECT * FROM elements WHERE sectionId = :sectionId AND isArchived = 0 ORDER BY position, id")
    suspend fun getElements(sectionId: Long): List<ElementEntity>

    @Query("SELECT * FROM elements WHERE id = :elementId")
    suspend fun getElement(elementId: Long): ElementEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM elements WHERE sectionId = :sectionId AND lower(name) = lower(:name) AND isArchived = 0 AND (:excludeId IS NULL OR id != :excludeId))")
    suspend fun hasElementName(sectionId: Long, name: String, excludeId: Long? = null): Boolean

    @Insert
    suspend fun insertElement(element: ElementEntity): Long

    @Insert
    suspend fun insertElements(elements: List<ElementEntity>)

    @Query("SELECT * FROM elements")
    suspend fun allElements(): List<ElementEntity>

    @Query("UPDATE elements SET name = :name, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renameElement(id: Long, name: String, updatedAt: Long)

    @Query("UPDATE elements SET isArchived = :archived, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setElementArchived(id: Long, archived: Boolean, updatedAt: Long)

    @Query("UPDATE elements SET position = :position, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setElementPosition(id: Long, position: Int, updatedAt: Long)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM elements WHERE sectionId = :sectionId")
    suspend fun nextElementPosition(sectionId: Long): Int

    @Query("SELECT * FROM reporting_periods WHERE projectId = :projectId AND periodKey = :periodKey LIMIT 1")
    suspend fun getPeriod(projectId: Long, periodKey: String): ReportingPeriodEntity?

    @Query("SELECT * FROM reporting_periods WHERE projectId = :projectId ORDER BY startDate DESC")
    fun observePeriods(projectId: Long): Flow<List<ReportingPeriodEntity>>

    @Query("SELECT * FROM reporting_periods WHERE projectId = :projectId ORDER BY startDate DESC, id DESC LIMIT 1")
    suspend fun getLatestPeriod(projectId: Long): ReportingPeriodEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM reporting_periods WHERE projectId = :projectId)")
    suspend fun hasReportingPeriods(projectId: Long): Boolean

    @Query("SELECT * FROM reporting_periods WHERE id = :periodId")
    suspend fun getPeriod(periodId: Long): ReportingPeriodEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPeriod(period: ReportingPeriodEntity): Long

    @Query("UPDATE reporting_periods SET periodKey = :periodKey, startDate = :startDate, endDate = :endDate, updatedAt = :updatedAt WHERE id = :periodId")
    suspend fun updatePeriod(
        periodId: Long,
        periodKey: String,
        startDate: String,
        endDate: String,
        updatedAt: Long
    )

    @Query("DELETE FROM reporting_periods WHERE id = :periodId")
    suspend fun deletePeriod(periodId: Long)

    @Insert
    suspend fun insertPeriods(periods: List<ReportingPeriodEntity>)

    @Query("SELECT * FROM reporting_periods")
    suspend fun allPeriods(): List<ReportingPeriodEntity>

    @Query("UPDATE reporting_periods SET status = :status, completedAt = :completedAt, updatedAt = :updatedAt WHERE id = :periodId")
    suspend fun setPeriodStatus(
        periodId: Long,
        status: PeriodStatus,
        completedAt: Long?,
        updatedAt: Long
    )

    @Query(
        """
        INSERT OR IGNORE INTO tally_counts(
            periodId, elementId, count, sectionNameSnapshot, elementNameSnapshot,
            sectionPositionSnapshot, elementPositionSnapshot, updatedAt
        )
        SELECT :periodId, e.id, 0, s.name, e.name, s.position, e.position, :updatedAt
        FROM elements e JOIN sections s ON s.id = e.sectionId
        WHERE s.projectId = :projectId AND s.isArchived = 0 AND e.isArchived = 0
        """
    )
    suspend fun initializeCounts(periodId: Long, projectId: Long, updatedAt: Long)

    @Query(
        """
        SELECT c.id, c.periodId, c.elementId, c.count,
               c.sectionNameSnapshot, c.elementNameSnapshot,
               c.sectionPositionSnapshot, c.elementPositionSnapshot,
               c.sectionNameSnapshot AS sectionName,
               c.sectionPositionSnapshot AS sectionPosition,
               c.elementNameSnapshot AS elementName,
               c.elementPositionSnapshot AS elementPosition,
               e.sectionId AS sectionId
        FROM tally_counts c
        JOIN elements e ON e.id = c.elementId
        JOIN sections s ON s.id = e.sectionId
        WHERE c.periodId = :periodId AND s.id = :sectionId
          AND s.isArchived = 0 AND e.isArchived = 0
        ORDER BY c.elementPositionSnapshot, c.id
        """
    )
    fun observeSectionTallies(periodId: Long, sectionId: Long): Flow<List<TallyRow>>

    @Query(
        """
        SELECT c.id, c.periodId, c.elementId, c.count,
               c.sectionNameSnapshot, c.elementNameSnapshot,
               c.sectionPositionSnapshot, c.elementPositionSnapshot,
               c.sectionNameSnapshot AS sectionName,
               c.sectionPositionSnapshot AS sectionPosition,
               c.elementNameSnapshot AS elementName,
               c.elementPositionSnapshot AS elementPosition,
               e.sectionId AS sectionId
        FROM tally_counts c
        JOIN elements e ON e.id = c.elementId
        JOIN sections s ON s.id = e.sectionId
        WHERE c.periodId = :periodId
        ORDER BY c.sectionPositionSnapshot, c.elementPositionSnapshot, c.id
        """
    )
    fun observePeriodTallies(periodId: Long): Flow<List<TallyRow>>

    @Query(
        """
        SELECT sectionNameSnapshot AS sectionName,
               sectionPositionSnapshot AS sectionPosition,
               COUNT(*) AS elementCount, SUM(count) AS total
        FROM tally_counts
        WHERE periodId = :periodId
        GROUP BY sectionNameSnapshot, sectionPositionSnapshot
        ORDER BY sectionPositionSnapshot, sectionNameSnapshot
        """
    )
    fun observeReportSectionTotals(periodId: Long): Flow<List<ReportSectionTotal>>

    @Query(
        """
        SELECT s.id AS sectionId, s.name AS sectionName, s.position AS sectionPosition,
               COUNT(e.id) AS elementCount, COALESCE(SUM(c.count), 0) AS total
        FROM sections s
        LEFT JOIN elements e ON e.sectionId = s.id AND e.isArchived = 0
        LEFT JOIN tally_counts c ON c.elementId = e.id AND c.periodId = :periodId
        WHERE s.projectId = :projectId AND s.isArchived = 0
        GROUP BY s.id ORDER BY s.position, s.id
        """
    )
    fun observeSectionTotals(projectId: Long, periodId: Long): Flow<List<SectionTotalRow>>

    @Query("SELECT COALESCE(SUM(count), 0) FROM tally_counts WHERE periodId = :periodId")
    fun observePeriodTotal(periodId: Long): Flow<Long>

    @Query("SELECT * FROM tally_counts WHERE periodId = :periodId AND elementId = :elementId")
    suspend fun getTally(periodId: Long, elementId: Long): TallyCountEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTally(tally: TallyCountEntity): Long

    @Insert
    suspend fun insertTallies(tallies: List<TallyCountEntity>)

    @Query("SELECT * FROM tally_counts")
    suspend fun allTallies(): List<TallyCountEntity>

    @Query("UPDATE tally_counts SET count = :newCount, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateTally(id: Long, newCount: Long, updatedAt: Long)

    @Insert
    suspend fun insertEvent(event: TallyEventEntity): Long

    @Insert
    suspend fun insertEvents(events: List<TallyEventEntity>)

    @Query("SELECT * FROM tally_events")
    suspend fun allEvents(): List<TallyEventEntity>

    @Query("SELECT * FROM tally_events WHERE periodId = :periodId ORDER BY createdAt DESC, id DESC")
    fun observeEvents(periodId: Long): Flow<List<TallyEventEntity>>

    @Query("SELECT * FROM tally_events WHERE id = :id")
    suspend fun getEvent(id: Long): TallyEventEntity?

    @Query(
        """
        SELECT e.* FROM tally_events e
        WHERE e.periodId = :periodId
          AND e.actionType NOT LIKE 'UNDO:%'
          AND NOT EXISTS (
              SELECT 1 FROM tally_events u WHERE u.actionType = 'UNDO:' || e.id
          )
        ORDER BY e.createdAt DESC, e.id DESC LIMIT 1
        """
    )
    suspend fun latestUndoableEvent(periodId: Long): TallyEventEntity?

    @Query(
        """
        SELECT c.id, c.periodId, c.elementId, c.count,
               c.sectionNameSnapshot, c.elementNameSnapshot,
               c.sectionPositionSnapshot, c.elementPositionSnapshot,
               c.sectionNameSnapshot AS sectionName,
               c.sectionPositionSnapshot AS sectionPosition,
               c.elementNameSnapshot AS elementName,
               c.elementPositionSnapshot AS elementPosition,
               e.sectionId AS sectionId
        FROM tally_counts c
        JOIN elements e ON e.id = c.elementId
        JOIN sections s ON s.id = e.sectionId
        WHERE c.periodId = :periodId AND s.id = :sectionId
          AND s.isArchived = 0 AND e.isArchived = 0
        ORDER BY c.elementPositionSnapshot, c.id
        """
    )
    suspend fun getSectionTallies(periodId: Long, sectionId: Long): List<TallyRow>

    @Query("SELECT * FROM project_templates ORDER BY name COLLATE NOCASE")
    fun observeTemplates(): Flow<List<ProjectTemplateEntity>>

    @Insert
    suspend fun insertTemplate(template: ProjectTemplateEntity): Long

    @Insert
    suspend fun insertTemplates(templates: List<ProjectTemplateEntity>)

    @Query("SELECT * FROM project_templates")
    suspend fun allTemplates(): List<ProjectTemplateEntity>

    @Insert
    suspend fun insertTemplateSection(section: TemplateSectionEntity): Long

    @Insert
    suspend fun insertTemplateSections(sections: List<TemplateSectionEntity>)

    @Query("SELECT * FROM template_sections")
    suspend fun allTemplateSections(): List<TemplateSectionEntity>

    @Insert
    suspend fun insertTemplateElement(element: TemplateElementEntity): Long

    @Insert
    suspend fun insertTemplateElements(elements: List<TemplateElementEntity>)

    @Query("SELECT * FROM template_elements")
    suspend fun allTemplateElements(): List<TemplateElementEntity>
    @Query("SELECT * FROM template_sections WHERE templateId = :templateId ORDER BY position, id")
    suspend fun getTemplateSections(templateId: Long): List<TemplateSectionEntity>

    @Query("SELECT * FROM template_elements WHERE templateSectionId = :sectionId ORDER BY position, id")
    suspend fun getTemplateElements(sectionId: Long): List<TemplateElementEntity>

    @Query("DELETE FROM project_templates WHERE id = :id")
    suspend fun deleteTemplate(id: Long)

    @Query("SELECT * FROM project_templates WHERE id = :id")
    suspend fun getTemplate(id: Long): ProjectTemplateEntity?

    @Query("UPDATE project_templates SET name = :name, description = :description, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateTemplate(id: Long, name: String, description: String, updatedAt: Long)

    @Query("DELETE FROM tally_counts WHERE periodId IN (SELECT id FROM reporting_periods WHERE projectId = :projectId)")
    suspend fun deleteProjectTallies(projectId: Long)

    @Query("DELETE FROM tally_events WHERE periodId IN (SELECT id FROM reporting_periods WHERE projectId = :projectId)")
    suspend fun deleteProjectEvents(projectId: Long)

    @Query("DELETE FROM reporting_periods WHERE projectId = :projectId")
    suspend fun deleteProjectPeriods(projectId: Long)

    @Query("DELETE FROM elements WHERE sectionId IN (SELECT id FROM sections WHERE projectId = :projectId)")
    suspend fun deleteProjectElements(projectId: Long)

    @Query("DELETE FROM sections WHERE projectId = :projectId")
    suspend fun deleteProjectSections(projectId: Long)

    @Query("DELETE FROM tally_events")
    suspend fun clearEvents()

    @Query("DELETE FROM tally_counts")
    suspend fun clearTallies()

    @Query("DELETE FROM elements")
    suspend fun clearElements()

    @Query("DELETE FROM sections")
    suspend fun clearSections()

    @Query("DELETE FROM reporting_periods")
    suspend fun clearPeriods()

    @Query("DELETE FROM projects")
    suspend fun clearProjects()

    @Query("DELETE FROM template_elements")
    suspend fun clearTemplateElements()

    @Query("DELETE FROM template_sections")
    suspend fun clearTemplateSections()

    @Query("DELETE FROM project_templates")
    suspend fun clearTemplates()
}
