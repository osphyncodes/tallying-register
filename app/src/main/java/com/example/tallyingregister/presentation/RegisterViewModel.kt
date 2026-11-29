package com.example.tallyingregister.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.tallyingregister.data.TallyRepository
import com.example.tallyingregister.data.backup.BackupService
import com.example.tallyingregister.data.backup.AutomaticBackupWorker
import com.example.tallyingregister.data.preferences.AppPreferencesRepository
import com.example.tallyingregister.data.preferences.ThemePreference
import com.example.tallyingregister.data.security.DeviceSecurityRepository
import com.example.tallyingregister.data.security.PinRecoveryQuestion
import android.content.Context
import com.example.tallyingregister.data.local.PeriodStatus
import com.example.tallyingregister.data.local.ReportingFrequency
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.OutputStream
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RegisterViewModel(
    private val repository: TallyRepository,
    private val preferencesRepository: AppPreferencesRepository,
    private val backupService: BackupService,
    private val securityRepository: DeviceSecurityRepository,
    private val applicationContext: Context
) : ViewModel() {
    val projects = repository.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val archivedProjects = repository.observeArchivedProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val templates = repository.observeTemplates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val preferences = preferencesRepository.preferences
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            com.example.tallyingregister.data.preferences.AppPreferences()
        )
    private val _preferencesLoaded = MutableStateFlow(false)
    val preferencesLoaded = _preferencesLoaded.asStateFlow()
    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect {
                _preferencesLoaded.value = true
            }
        }
    }

    fun sections(projectId: Long) = repository.observeSections(projectId)
    fun sectionCount(projectId: Long) = repository.observeSectionCount(projectId)
    fun currentPeriodTotal(projectId: Long, periodKey: String) =
        repository.observeCurrentPeriodTotal(projectId, periodKey)
    fun currentPeriodStatus(projectId: Long, periodKey: String) =
        repository.observePeriodStatus(projectId, periodKey)
    fun sectionsWithElements(projectId: Long) = repository.observeSectionsWithElements(projectId)
    fun elements(sectionId: Long) = repository.observeElements(sectionId)
    fun periods(projectId: Long) = repository.observePeriods(projectId)
    fun tallies(periodId: Long, sectionId: Long) =
        repository.observeSectionTallies(periodId, sectionId)
    fun periodTallies(periodId: Long) = repository.observePeriodTallies(periodId)
    fun sectionTotals(projectId: Long, periodId: Long) =
        repository.observeSectionTotals(projectId, periodId)
    fun reportSectionTotals(periodId: Long) = repository.observeReportSectionTotals(periodId)
    fun periodTotal(periodId: Long) = repository.observePeriodTotal(periodId)
    fun events(periodId: Long) = repository.observeEvents(periodId)
    suspend fun getProject(id: Long) = repository.getProject(id)
    suspend fun getPeriod(id: Long) = repository.getPeriod(id)
    suspend fun pinRecoveryQuestions() = securityRepository.recoveryQuestions()

    fun openProject(projectId: Long, onReady: (Long) -> Unit) {
        launchAction {
            onReady(repository.openProject(projectId))
        }
    }

    fun openPeriod(projectId: Long, date: LocalDate, onReady: (Long) -> Unit) {
        launchAction {
            onReady(repository.ensurePeriod(projectId, date))
        }
    }

    fun createProject(
        name: String,
        description: String,
        frequency: ReportingFrequency,
        periodStart: LocalDate,
        onCreated: (Long) -> Unit
    ) = launchAction {
        val id = repository.createProject(name, description, frequency, periodStart)
        onCreated(id)
    }

    fun updateProject(
        id: Long,
        name: String,
        description: String,
        frequency: ReportingFrequency
    ) = launchAction { repository.updateProject(id, name, description, frequency) }

    fun archiveProject(id: Long, archived: Boolean) =
        launchAction { repository.archiveProject(id, archived) }
    fun deleteProject(id: Long) = launchAction { repository.deleteProject(id) }

    fun createSection(projectId: Long, name: String) =
        launchAction { repository.createSection(projectId, name) }
    fun duplicateSection(sourceId: Long, name: String, periodId: Long) =
        launchAction { repository.duplicateSection(sourceId, name, periodId) }
    fun renameSection(id: Long, name: String) =
        launchAction { repository.renameSection(id, name) }
    fun archiveSection(id: Long, archived: Boolean) =
        launchAction { repository.archiveSection(id, archived) }
    fun reorderSections(ids: List<Long>) =
        launchAction { repository.reorderSections(ids) }
    fun createElement(sectionId: Long, name: String, periodId: Long) =
        launchAction { repository.createElement(sectionId, name, periodId) }
    fun renameElement(id: Long, name: String) =
        launchAction { repository.renameElement(id, name) }
    fun archiveElement(id: Long, archived: Boolean) =
        launchAction { repository.archiveElement(id, archived) }
    fun reorderElements(ids: List<Long>) =
        launchAction { repository.reorderElements(ids) }

    fun adjust(
        periodId: Long,
        elementId: Long,
        amount: Long,
        action: String,
        onSuccess: () -> Unit = {}
    ) = launchAction(onSuccess) {
        repository.adjustTally(periodId, elementId, amount, action)
    }
    fun undo(periodId: Long) =
        launchAction { repository.undoLastTally(periodId) }
    fun resetSection(periodId: Long, sectionId: Long) =
        launchAction { repository.resetSection(periodId, sectionId) }
    fun setPeriodStatus(periodId: Long, status: PeriodStatus) =
        launchAction { repository.setPeriodStatus(periodId, status) }
    fun updatePeriod(periodId: Long, date: LocalDate) =
        launchAction { repository.updatePeriod(periodId, date) }
    fun deletePeriod(periodId: Long, onSuccess: () -> Unit = {}) =
        launchAction(onSuccess) { repository.deletePeriod(periodId) }

    fun saveTemplate(projectId: Long, name: String) =
        launchAction { repository.saveAsTemplate(projectId, name) }
    fun updateTemplate(id: Long, name: String, description: String) =
        launchAction { repository.updateTemplate(id, name, description) }
    fun deleteTemplate(id: Long) =
        launchAction { repository.deleteTemplate(id) }
    fun setTheme(value: ThemePreference) =
        launchAction { preferencesRepository.setTheme(value) }
    fun setVibration(value: Boolean) =
        launchAction { preferencesRepository.setVibration(value) }
    fun setConfirmDecrement(value: Boolean) =
        launchAction { preferencesRepository.setConfirmDecrement(value) }
    fun setConfirmReset(value: Boolean) =
        launchAction { preferencesRepository.setConfirmReset(value) }
    fun setFontScale(value: Float) =
        launchAction { preferencesRepository.setFontScale(value) }
    fun setAutomaticBackup(
        enabled: Boolean,
        intervalDays: Int,
        location: String? = null,
        updateLocation: Boolean = false
    ) =
        launchAction {
            preferencesRepository.setAutomaticBackup(enabled, intervalDays, location, updateLocation)
            val selectedLocation = if (updateLocation) location
            else preferences.value.automaticBackupLocation
            if (enabled) AutomaticBackupWorker.schedule(applicationContext, intervalDays, selectedLocation)
            else AutomaticBackupWorker.cancel(applicationContext)
        }
    fun reportMessage(message: String) {
        viewModelScope.launch { messageChannel.send(message) }
    }
    fun setPin(
        pin: CharArray,
        confirmation: CharArray,
        currentPin: CharArray?,
        recoveryQuestionIds: List<String>?,
        recoveryAnswers: List<String>?,
        onSuccess: (String?) -> Unit
    ) =
        viewModelScope.launch {
            try {
                require(pin.contentEquals(confirmation)) { "PIN entries do not match." }
                if (securityRepository.hasPin()) {
                    require(currentPin != null && securityRepository.verifyPin(currentPin)) {
                        "Current PIN is incorrect."
                    }
                }
                val recoveryCode = securityRepository.setPin(
                    pin,
                    recoveryQuestionIds,
                    recoveryAnswers
                )
                preferencesRepository.setPinLockEnabled(true)
                onSuccess(recoveryCode)
            } catch (exception: Exception) {
                pin.fill('\u0000')
                confirmation.fill('\u0000')
                messageChannel.send(exception.message ?: "Could not set the PIN.")
            }
        }

    fun recoverPinWithQuestions(
        answers: List<String>,
        pin: CharArray,
        confirmation: CharArray,
        onSuccess: (String) -> Unit
    ) = viewModelScope.launch {
        try {
            require(pin.contentEquals(confirmation)) { "PIN entries do not match." }
            onSuccess(securityRepository.recoverPinWithQuestions(answers, pin, confirmation)!!)
        } catch (exception: Exception) {
            pin.fill('\u0000')
            confirmation.fill('\u0000')
            messageChannel.send(exception.message ?: "PIN recovery failed.")
        }
    }

    fun recoverPinWithCode(
        code: CharArray,
        pin: CharArray,
        confirmation: CharArray,
        onSuccess: (String) -> Unit
    ) = viewModelScope.launch {
        try {
            require(pin.contentEquals(confirmation)) { "PIN entries do not match." }
            onSuccess(securityRepository.recoverPinWithCode(code, pin, confirmation)!!)
        } catch (exception: Exception) {
            code.fill('\u0000')
            pin.fill('\u0000')
            confirmation.fill('\u0000')
            messageChannel.send(exception.message ?: "PIN recovery failed.")
        }
    }
    fun removePin(pin: CharArray, onSuccess: () -> Unit) =
        viewModelScope.launch {
            try {
                if (!securityRepository.clearPin(pin)) {
                    messageChannel.send("PIN is incorrect.")
                    return@launch
                }
                preferencesRepository.setBiometricEnabled(false)
                preferencesRepository.setPinLockEnabled(false)
                onSuccess()
            } catch (exception: Exception) {
                pin.fill('\u0000')
                messageChannel.send(exception.message ?: "Could not remove the PIN.")
            }
        }
    fun verifyPin(pin: CharArray, onResult: (Boolean) -> Unit) =
        viewModelScope.launch {
            try {
                onResult(securityRepository.verifyPin(pin))
            } catch (exception: Exception) {
                pin.fill('\u0000')
                messageChannel.send(exception.message ?: "PIN verification failed.")
                onResult(false)
            }
        }
    fun setBiometricEnabled(enabled: Boolean) =
        launchAction { preferencesRepository.setBiometricEnabled(enabled) }
    fun createBackup(
        output: OutputStream,
        password: CharArray?,
        onSuccess: () -> Unit,
        onFinished: () -> Unit = {}
    ) = viewModelScope.launch {
        try {
            withContext(Dispatchers.IO) {
                output.use { backupService.writeBackup(it, password) }
            }
            onSuccess()
        } catch (exception: Exception) {
            messageChannel.send(exception.message ?: "Backup export failed.")
        } finally {
            password?.fill('\u0000')
            onFinished()
        }
    }

    fun restoreBackup(
        input: ByteArray,
        password: CharArray?,
        onSuccess: () -> Unit,
        onFinished: () -> Unit = {}
    ) = viewModelScope.launch {
        try {
            withContext(Dispatchers.IO) { backupService.restoreBackup(input, password) }
            onSuccess()
        } catch (exception: Exception) {
            messageChannel.send(exception.message ?: "Backup restore failed.")
        } finally {
            password?.fill('\u0000')
            onFinished()
        }
    }
    fun createFromTemplate(
        templateId: Long,
        name: String,
        frequency: ReportingFrequency,
        periodStart: LocalDate,
        onCreated: (Long) -> Unit
    ) = launchAction {
        onCreated(repository.createProjectFromTemplate(templateId, name, frequency, periodStart))
    }

    private fun launchAction(onSuccess: () -> Unit = {}, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
                onSuccess()
            } catch (exception: Exception) {
                messageChannel.send(exception.message ?: "The operation could not be completed.")
            }
        }
    }

    class Factory(
        private val repository: TallyRepository,
        private val preferencesRepository: AppPreferencesRepository,
        private val backupService: BackupService,
        private val securityRepository: DeviceSecurityRepository,
        private val applicationContext: Context
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(RegisterViewModel::class.java))
            return RegisterViewModel(
                repository,
                preferencesRepository,
                backupService,
                securityRepository,
                applicationContext
            ) as T
        }
    }
}
