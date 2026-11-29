package com.example.tallyingregister

import android.app.Application
import com.example.tallyingregister.data.TallyRepository
import com.example.tallyingregister.data.backup.BackupService
import com.example.tallyingregister.data.local.TallyDatabase
import com.example.tallyingregister.data.preferences.AppPreferencesRepository
import com.example.tallyingregister.data.security.DeviceSecurityRepository

class TallyApplication : Application() {
    val repository: TallyRepository by lazy {
        TallyRepository(TallyDatabase.getInstance(this))
    }
    val preferencesRepository: AppPreferencesRepository by lazy {
        AppPreferencesRepository(this)
    }
    val backupService: BackupService by lazy {
        BackupService(TallyDatabase.getInstance(this))
    }
    val securityRepository: DeviceSecurityRepository by lazy {
        DeviceSecurityRepository(this)
    }
}
