package com.example.tallyingregister.data.backup

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.tallyingregister.TallyApplication
import androidx.documentfile.provider.DocumentFile
import android.net.Uri
import java.io.File
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

class AutomaticBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        return try {
            val backupDirectory = File(applicationContext.filesDir, BACKUP_DIRECTORY)
            if (!backupDirectory.exists() && !backupDirectory.mkdirs()) {
                error("Could not create the private automatic backup directory.")
            }
            val filename = "automatic-${
                LocalDateTime.now().format(FILE_TIMESTAMP)
            }.tallybackup"
            val selectedTree = inputData.getString(KEY_BACKUP_TREE_URI)?.let(Uri::parse)
            val destination = if (selectedTree == null) {
                val backupFile = File(backupDirectory, filename)
                backupFile.outputStream()
            } else {
                val tree = DocumentFile.fromTreeUri(applicationContext, selectedTree)
                    ?: error("The selected automatic backup folder is unavailable.")
                val destinationFile = tree.createFile("application/json", filename)
                    ?: error("Could not create a backup in the selected folder.")
                applicationContext.contentResolver.openOutputStream(destinationFile.uri)
                    ?: error("Could not open the backup file in the selected folder.")
            }
            destination.use {
                (applicationContext as TallyApplication).backupService.writeAutomaticBackup(it)
            }
            if (selectedTree == null) retainLatestBackups(backupDirectory)
            else retainLatestTreeBackups(selectedTree)
            Result.success()
        } catch (exception: Exception) {
            Log.e(TAG, "Automatic backup failed.", exception)
            Result.retry()
        }
    }

    private fun retainLatestBackups(directory: File) {
        val backups = directory.listFiles { file ->
            file.isFile && file.name.startsWith("automatic-") && file.extension == "tallybackup"
        }?.sortedByDescending(File::lastModified) ?: return
        backups.drop(MAX_RETAINED_BACKUPS).forEach { file ->
            if (file.exists() && !file.delete()) {
                Log.w(TAG, "Could not remove expired automatic backup ${file.name}.")
            }
        }
    }

    private fun retainLatestTreeBackups(treeUri: Uri) {
        val tree = DocumentFile.fromTreeUri(applicationContext, treeUri) ?: return
        val backups = tree.listFiles()
            .filter { it.isFile && it.name?.startsWith("automatic-") == true }
            .sortedByDescending { it.lastModified() }
        backups.drop(MAX_RETAINED_BACKUPS).forEach { file ->
            if (!file.delete()) Log.w(TAG, "Could not remove expired automatic backup ${file.name}.")
        }
    }

    companion object {
        private const val TAG = "TallyAutoBackup"
        private const val BACKUP_DIRECTORY = "automatic-backups"
        private const val MAX_RETAINED_BACKUPS = 5
        private val FILE_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

        fun schedule(context: Context, intervalDays: Int, location: String?) {
            require(intervalDays == 1 || intervalDays == 7)
            val input = Data.Builder()
                .putString(KEY_BACKUP_TREE_URI, location)
                .build()
            val request = PeriodicWorkRequestBuilder<AutomaticBackupWorker>(
                intervalDays.toLong(),
                TimeUnit.DAYS
            )
                .setInputData(input)
                .setInitialDelay(Duration.ofMinutes(15))
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        }

        private const val WORK_NAME = "tally-register-automatic-backup"
        private const val KEY_BACKUP_TREE_URI = "backup_tree_uri"
    }
}
