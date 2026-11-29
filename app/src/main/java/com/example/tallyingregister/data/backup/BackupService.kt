package com.example.tallyingregister.data.backup

import android.util.Base64
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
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
import java.io.OutputStream
import java.security.SecureRandom
import java.time.LocalDate
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.json.JSONArray
import org.json.JSONObject

class BackupService(private val database: TallyDatabase) {
    private val dao = database.tallyDao()

    suspend fun writeBackup(output: OutputStream, password: CharArray? = null) {
        require(password == null || password.size >= MIN_PASSWORD_LENGTH) {
            "Backup password must contain at least $MIN_PASSWORD_LENGTH characters."
        }
        val json = database.withTransaction { serializeSnapshot() }
        val payload = if (password == null) json else encrypt(json, password)
        val bytes = payload.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_BACKUP_SIZE) {
            "Backup exceeds the supported size of ${MAX_BACKUP_SIZE / (1024 * 1024)} MB."
        }
        output.write(bytes)
        output.flush()
    }

    suspend fun writeAutomaticBackup(output: OutputStream) {
        val json = database.withTransaction { serializeSnapshot() }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getAutomaticBackupKey())
        val encrypted = cipher.doFinal(json.toByteArray(Charsets.UTF_8))
        val payload = JSONObject().apply {
            put("format", KEYSTORE_ENCRYPTED_FORMAT)
            put("version", BACKUP_VERSION)
            put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            put("ciphertext", Base64.encodeToString(encrypted, Base64.NO_WRAP))
        }.toString().toByteArray(Charsets.UTF_8)
        require(payload.size <= MAX_BACKUP_SIZE) {
            "Automatic backup exceeds the supported size."
        }
        output.write(payload)
        output.flush()
    }

    suspend fun restoreBackup(input: ByteArray, password: CharArray? = null) {
        require(input.isNotEmpty() && input.size <= MAX_BACKUP_SIZE) {
            "Backup file is empty or exceeds the supported size."
        }
        val decoded = decryptIfNeeded(String(input, Charsets.UTF_8), password)
        val snapshot = parseAndValidate(decoded)
        database.withTransaction {
            dao.clearEvents()
            dao.clearTallies()
            dao.clearElements()
            dao.clearSections()
            dao.clearPeriods()
            dao.clearProjects()
            dao.clearTemplateElements()
            dao.clearTemplateSections()
            dao.clearTemplates()
            dao.insertProjects(snapshot.projects)
            dao.insertSections(snapshot.sections)
            dao.insertElements(snapshot.elements)
            dao.insertPeriods(snapshot.periods)
            dao.insertTallies(snapshot.tallies)
            dao.insertEvents(snapshot.events)
            dao.insertTemplates(snapshot.templates)
            dao.insertTemplateSections(snapshot.templateSections)
            dao.insertTemplateElements(snapshot.templateElements)
        }
    }

    private suspend fun serializeSnapshot(): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", BACKUP_VERSION)
        root.put("createdAt", System.currentTimeMillis())
        root.put("projects", JSONArray().apply {
            dao.allProjects().forEach { project ->
                put(JSONObject().apply {
                    put("id", project.id); put("name", project.name)
                    put("frequency", project.frequency.name); put("description", project.description)
                    put("isArchived", project.isArchived); put("createdAt", project.createdAt)
                    put("updatedAt", project.updatedAt)
                })
            }
        })
        root.put("sections", JSONArray().apply {
            dao.allSections().forEach { section ->
                put(JSONObject().apply {
                    put("id", section.id); put("projectId", section.projectId)
                    put("name", section.name); put("position", section.position)
                    put("isArchived", section.isArchived); put("createdAt", section.createdAt)
                    put("updatedAt", section.updatedAt)
                })
            }
        })
        root.put("elements", JSONArray().apply {
            dao.allElements().forEach { element ->
                put(JSONObject().apply {
                    put("id", element.id); put("sectionId", element.sectionId)
                    put("name", element.name); put("position", element.position)
                    put("isArchived", element.isArchived); put("createdAt", element.createdAt)
                    put("updatedAt", element.updatedAt)
                })
            }
        })
        root.put("periods", JSONArray().apply {
            dao.allPeriods().forEach { period ->
                put(JSONObject().apply {
                    put("id", period.id); put("projectId", period.projectId)
                    put("periodKey", period.periodKey); put("startDate", period.startDate)
                    put("endDate", period.endDate); put("status", period.status.name)
                    put("createdAt", period.createdAt); putNullable("completedAt", period.completedAt)
                    put("updatedAt", period.updatedAt)
                })
            }
        })
        root.put("tallies", JSONArray().apply {
            dao.allTallies().forEach { tally ->
                put(JSONObject().apply {
                    put("id", tally.id); put("periodId", tally.periodId)
                    put("elementId", tally.elementId); put("count", tally.count)
                    put("sectionNameSnapshot", tally.sectionNameSnapshot)
                    put("elementNameSnapshot", tally.elementNameSnapshot)
                    put("sectionPositionSnapshot", tally.sectionPositionSnapshot)
                    put("elementPositionSnapshot", tally.elementPositionSnapshot)
                    put("updatedAt", tally.updatedAt)
                })
            }
        })
        root.put("events", JSONArray().apply {
            dao.allEvents().forEach { event ->
                put(JSONObject().apply {
                    put("id", event.id); put("periodId", event.periodId)
                    put("elementId", event.elementId); put("changeAmount", event.changeAmount)
                    put("previousCount", event.previousCount); put("newCount", event.newCount)
                    put("actionType", event.actionType); put("createdAt", event.createdAt)
                })
            }
        })
        root.put("templates", JSONArray().apply {
            dao.allTemplates().forEach { template ->
                put(JSONObject().apply {
                    put("id", template.id); put("name", template.name)
                    put("description", template.description); put("createdAt", template.createdAt)
                    put("updatedAt", template.updatedAt)
                })
            }
        })
        root.put("templateSections", JSONArray().apply {
            dao.allTemplateSections().forEach { section ->
                put(JSONObject().apply {
                    put("id", section.id); put("templateId", section.templateId)
                    put("name", section.name); put("position", section.position)
                })
            }
        })
        root.put("templateElements", JSONArray().apply {
            dao.allTemplateElements().forEach { element ->
                put(JSONObject().apply {
                    put("id", element.id); put("templateSectionId", element.templateSectionId)
                    put("name", element.name); put("position", element.position)
                })
            }
        })
        return root.toString()
    }

    private fun parseAndValidate(json: String): BackupSnapshot {
        val root = JSONObject(json)
        require(root.getString("format") == FORMAT) { "This is not a Tally Register backup." }
        require(root.getInt("version") == BACKUP_VERSION) { "This backup version is not supported." }

        val snapshot = BackupSnapshot(
            projects = root.array("projects") { ProjectEntity(
                id = getLong("id"), name = getString("name"),
                frequency = ReportingFrequency.valueOf(getString("frequency")),
                description = getString("description"), isArchived = getBoolean("isArchived"),
                createdAt = getLong("createdAt"), updatedAt = getLong("updatedAt")
            ) },
            sections = root.array("sections") { SectionEntity(
                id = getLong("id"), projectId = getLong("projectId"),
                name = getString("name"), position = getInt("position"),
                isArchived = getBoolean("isArchived"), createdAt = getLong("createdAt"),
                updatedAt = getLong("updatedAt")
            ) },
            elements = root.array("elements") { ElementEntity(
                id = getLong("id"), sectionId = getLong("sectionId"),
                name = getString("name"), position = getInt("position"),
                isArchived = getBoolean("isArchived"), createdAt = getLong("createdAt"),
                updatedAt = getLong("updatedAt")
            ) },
            periods = root.array("periods") { ReportingPeriodEntity(
                id = getLong("id"), projectId = getLong("projectId"),
                periodKey = getString("periodKey"), startDate = getString("startDate"),
                endDate = getString("endDate"), status = PeriodStatus.valueOf(getString("status")),
                createdAt = getLong("createdAt"), completedAt = nullableLong("completedAt"),
                updatedAt = getLong("updatedAt")
            ) },
            tallies = root.array("tallies") { TallyCountEntity(
                id = getLong("id"), periodId = getLong("periodId"),
                elementId = getLong("elementId"), count = getLong("count"),
                sectionNameSnapshot = getString("sectionNameSnapshot"),
                elementNameSnapshot = getString("elementNameSnapshot"),
                sectionPositionSnapshot = getInt("sectionPositionSnapshot"),
                elementPositionSnapshot = getInt("elementPositionSnapshot"),
                updatedAt = getLong("updatedAt")
            ) },
            events = root.array("events") { TallyEventEntity(
                id = getLong("id"), periodId = getLong("periodId"),
                elementId = getLong("elementId"), changeAmount = getLong("changeAmount"),
                previousCount = getLong("previousCount"), newCount = getLong("newCount"),
                actionType = getString("actionType"), createdAt = getLong("createdAt")
            ) },
            templates = root.array("templates") { ProjectTemplateEntity(
                id = getLong("id"), name = getString("name"),
                description = getString("description"), createdAt = getLong("createdAt"),
                updatedAt = getLong("updatedAt")
            ) },
            templateSections = root.array("templateSections") { TemplateSectionEntity(
                id = getLong("id"), templateId = getLong("templateId"),
                name = getString("name"), position = getInt("position")
            ) },
            templateElements = root.array("templateElements") { TemplateElementEntity(
                id = getLong("id"), templateSectionId = getLong("templateSectionId"),
                name = getString("name"), position = getInt("position")
            ) }
        )
        snapshot.validate()
        return snapshot
    }

    private fun encrypt(json: String, password: CharArray): String {
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
        cipher.updateAAD(ENCRYPTED_AAD)
        val encrypted = cipher.doFinal(json.toByteArray(Charsets.UTF_8))
        return JSONObject().apply {
            put("format", ENCRYPTED_FORMAT)
            put("version", BACKUP_VERSION)
            put("kdf", KDF)
            put("iterations", PBKDF2_ITERATIONS)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ciphertext", Base64.encodeToString(encrypted, Base64.NO_WRAP))
        }.toString()
    }

    private fun decryptIfNeeded(value: String, password: CharArray?): String {
        val root = JSONObject(value)
        if (root.optString("format") == KEYSTORE_ENCRYPTED_FORMAT) {
            require(root.getInt("version") == BACKUP_VERSION) {
                "Device backup version is not supported."
            }
            val iv = Base64.decode(root.getString("iv"), Base64.NO_WRAP)
            val encrypted = Base64.decode(root.getString("ciphertext"), Base64.NO_WRAP)
            require(iv.size == IV_BYTES) { "Automatic backup encryption metadata is invalid." }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getAutomaticBackupKey(), GCMParameterSpec(128, iv))
            return try {
                String(cipher.doFinal(encrypted), Charsets.UTF_8)
            } catch (_: AEADBadTagException) {
                error("This automatic backup cannot be decrypted on this device.")
            }
        }
        if (root.optString("format") != ENCRYPTED_FORMAT) return value
        require(root.getInt("version") == BACKUP_VERSION && root.getString("kdf") == KDF) {
            "Encrypted backup format is not supported."
        }
        require(root.getInt("iterations") == PBKDF2_ITERATIONS) {
            "Encrypted backup key settings are not supported."
        }
        require(password != null && password.isNotEmpty()) { "Enter the backup password to restore this file." }
        val salt = Base64.decode(root.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(root.getString("iv"), Base64.NO_WRAP)
        val encrypted = Base64.decode(root.getString("ciphertext"), Base64.NO_WRAP)
        require(salt.size == SALT_BYTES && iv.size == IV_BYTES) { "Backup encryption metadata is invalid." }
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
            cipher.updateAAD(ENCRYPTED_AAD)
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: AEADBadTagException) {
            error("Backup password is incorrect or the file has been altered.")
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, PBKDF2_ITERATIONS, KEY_BITS)
        return try {
            val bytes = SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded
            SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun getAutomaticBackupKey(): SecretKey {
        val keyStore = java.security.KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(AUTO_BACKUP_KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    AUTO_BACKUP_KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
            generateKey()
        }
    }

    private fun JSONObject.putNullable(name: String, value: Long?) {
        put(name, value ?: JSONObject.NULL)
    }

    private fun JSONObject.nullableLong(name: String): Long? =
        if (isNull(name)) null else getLong(name)

    private data class BackupSnapshot(
        val projects: List<ProjectEntity>,
        val sections: List<SectionEntity>,
        val elements: List<ElementEntity>,
        val periods: List<ReportingPeriodEntity>,
        val tallies: List<TallyCountEntity>,
        val events: List<TallyEventEntity>,
        val templates: List<ProjectTemplateEntity>,
        val templateSections: List<TemplateSectionEntity>,
        val templateElements: List<TemplateElementEntity>
    ) {
        fun validate() {
            fun <T> uniqueIds(records: List<T>, id: (T) -> Long, table: String) {
                require(records.all { id(it) > 0 } && records.map(id).toSet().size == records.size) {
                    "Backup has invalid or duplicate $table IDs."
                }
            }
            uniqueIds(projects, ProjectEntity::id, "project")
            uniqueIds(sections, SectionEntity::id, "section")
            uniqueIds(elements, ElementEntity::id, "element")
            uniqueIds(periods, ReportingPeriodEntity::id, "period")
            uniqueIds(tallies, TallyCountEntity::id, "tally")
            uniqueIds(events, TallyEventEntity::id, "event")
            uniqueIds(templates, ProjectTemplateEntity::id, "template")
            uniqueIds(templateSections, TemplateSectionEntity::id, "template section")
            uniqueIds(templateElements, TemplateElementEntity::id, "template element")
            val projectIds = projects.map { it.id }.toSet()
            val sectionIds = sections.map { it.id }.toSet()
            val elementIds = elements.map { it.id }.toSet()
            val periodIds = periods.map { it.id }.toSet()
            val templateIds = templates.map { it.id }.toSet()
            val templateSectionIds = templateSections.map { it.id }.toSet()
            val sectionsById = sections.associateBy { it.id }
            val elementsById = elements.associateBy { it.id }
            val periodsById = periods.associateBy { it.id }
            val projectByPeriod = periods.associate { it.id to it.projectId }
            require(projects.all { it.name.isNotBlank() })
            require(sections.all { it.projectId in projectIds && it.name.isNotBlank() && it.position >= 0 })
            require(elements.all { it.sectionId in sectionIds && it.name.isNotBlank() && it.position >= 0 })
            require(periods.all {
                it.projectId in projectIds && it.periodKey.isNotBlank() &&
                    LocalDate.parse(it.startDate) <= LocalDate.parse(it.endDate)
            })
            require(periods.map { it.projectId to it.periodKey }.toSet().size == periods.size) {
                "Backup has duplicate reporting periods."
            }
            require(tallies.all {
                it.periodId in periodIds && it.elementId in elementIds && it.count >= 0 &&
                    sectionsById[elementsById[it.elementId]?.sectionId]?.projectId ==
                    projectByPeriod[it.periodId] &&
                    it.sectionNameSnapshot.isNotBlank() && it.elementNameSnapshot.isNotBlank()
            })
            require(tallies.map { it.periodId to it.elementId }.toSet().size == tallies.size) {
                "Backup has duplicate tally records."
            }
            require(events.all {
                it.periodId in periodIds && it.elementId in elementIds &&
                    sectionsById[elementsById[it.elementId]?.sectionId]?.projectId ==
                    projectByPeriod[it.periodId] &&
                    it.previousCount >= 0 && it.newCount >= 0 && it.actionType.isNotBlank() &&
                    runCatching { Math.addExact(it.previousCount, it.changeAmount) == it.newCount }
                        .getOrDefault(false)
            })
            require(templates.all { it.name.isNotBlank() })
            require(templateSections.all { it.templateId in templateIds && it.name.isNotBlank() && it.position >= 0 })
            require(templateElements.all {
                it.templateSectionId in templateSectionIds && it.name.isNotBlank() && it.position >= 0
            })
        }
    }

    companion object {
        const val BACKUP_VERSION = 1
        const val MAX_BACKUP_SIZE = 25 * 1024 * 1024
        private const val MIN_PASSWORD_LENGTH = 8
        private const val FORMAT = "tally-register-backup"
        private const val ENCRYPTED_FORMAT = "tally-register-encrypted-backup"
        private const val KEYSTORE_ENCRYPTED_FORMAT = "tally-register-device-backup"
        private const val KDF = "PBKDF2WithHmacSHA256"
        private const val PBKDF2_ITERATIONS = 210_000
        private const val KEY_BITS = 256
        private const val SALT_BYTES = 16
        private const val IV_BYTES = 12
        private const val ANDROID_KEY_STORE = "AndroidKeyStore"
        private const val AUTO_BACKUP_KEY_ALIAS = "tally-register-auto-backup-v1"
        private val ENCRYPTED_AAD = "TallyRegisterBackup:v1".toByteArray(Charsets.UTF_8)
    }
}

private inline fun <reified T> JSONObject.array(
    name: String,
    crossinline read: JSONObject.() -> T
): List<T> {
    val array = getJSONArray(name)
    return List(array.length()) { index -> read(array.getJSONObject(index)) }
}
