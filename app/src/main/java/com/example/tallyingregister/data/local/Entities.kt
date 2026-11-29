package com.example.tallyingregister.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ReportingFrequency { DAILY, WEEKLY, MONTHLY }
enum class PeriodStatus { OPEN, COMPLETED }

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val frequency: ReportingFrequency,
    val description: String = "",
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sections",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class SectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val name: String,
    val position: Int,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "elements",
    foreignKeys = [
        ForeignKey(
            entity = SectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sectionId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("sectionId")]
)
data class ElementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sectionId: Long,
    val name: String,
    val position: Int,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "reporting_periods",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["projectId", "periodKey"], unique = true)]
)
data class ReportingPeriodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val periodKey: String,
    val startDate: String,
    val endDate: String,
    val status: PeriodStatus = PeriodStatus.OPEN,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tally_counts",
    foreignKeys = [
        ForeignKey(
            entity = ReportingPeriodEntity::class,
            parentColumns = ["id"],
            childColumns = ["periodId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ElementEntity::class,
            parentColumns = ["id"],
            childColumns = ["elementId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["periodId", "elementId"], unique = true),
        Index("elementId")
    ]
)
data class TallyCountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val periodId: Long,
    val elementId: Long,
    val count: Long = 0,
    val sectionNameSnapshot: String,
    val elementNameSnapshot: String,
    val sectionPositionSnapshot: Int,
    val elementPositionSnapshot: Int,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tally_events",
    foreignKeys = [
        ForeignKey(
            entity = ReportingPeriodEntity::class,
            parentColumns = ["id"],
            childColumns = ["periodId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ElementEntity::class,
            parentColumns = ["id"],
            childColumns = ["elementId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("periodId"), Index("elementId"), Index("createdAt")]
)
data class TallyEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val periodId: Long,
    val elementId: Long,
    val changeAmount: Long,
    val previousCount: Long,
    val newCount: Long,
    val actionType: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "project_templates")
data class ProjectTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "template_sections",
    foreignKeys = [
        ForeignKey(
            entity = ProjectTemplateEntity::class,
            parentColumns = ["id"],
            childColumns = ["templateId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("templateId")]
)
data class TemplateSectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val templateId: Long,
    val name: String,
    val position: Int
)

@Entity(
    tableName = "template_elements",
    foreignKeys = [
        ForeignKey(
            entity = TemplateSectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["templateSectionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("templateSectionId")]
)
data class TemplateElementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val templateSectionId: Long,
    val name: String,
    val position: Int
)
