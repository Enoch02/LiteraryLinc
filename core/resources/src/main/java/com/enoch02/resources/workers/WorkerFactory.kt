package com.enoch02.resources.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.enoch02.coverfile.BookCoverRepository
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.export_and_import.csv.CSVManager
import com.enoch02.database.export_and_import.zipjson.ZipJsonBackupManager
import com.enoch02.resources.documents.SeriesResolutionService
import com.enoch02.resources.library.LibraryDeletionRepository
import com.enoch02.resources.workers.backup_restore.BackupWorker
import com.enoch02.resources.workers.backup_restore.RestoreWorker
import com.enoch02.resources.workers.backup_restore.ScheduledBackupWorker
import com.enoch02.resources.workers.file_scan.CbrConversionWorker
import com.enoch02.resources.workers.file_scan.DocumentMaintenanceWorker
import com.enoch02.resources.workers.file_scan.FileScanWorker
import com.enoch02.resources.workers.file_scan.PeriodicFileScanWorker
import com.enoch02.settings.ReaderPreferencesRepository
import com.enoch02.settings.SettingsRepository
import javax.inject.Provider

class WorkerFactory(
    private val documentDao: Provider<DocumentDao>,
    private val bookCoverRepository: Provider<BookCoverRepository>,
    private val libraryDeletionRepository: Provider<LibraryDeletionRepository>,
    private val csvManager: Provider<CSVManager>,
    private val zipJsonBackupManager: Provider<ZipJsonBackupManager>,
    private val settingsRepository: Provider<SettingsRepository>,
    private val readerPreferencesRepository: Provider<ReaderPreferencesRepository>,
    private val seriesResolutionService: Provider<SeriesResolutionService>
) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters
    ): CoroutineWorker? {
        return when (workerClassName) {
            FileScanWorker::class.java.name -> {
                FileScanWorker(
                    appContext,
                    workerParameters,
                    documentDao.get(),
                    settingsRepository.get(),
                    readerPreferencesRepository.get(),
                    seriesResolutionService.get()
                )
            }

            CbrConversionWorker::class.java.name -> {
                CbrConversionWorker(
                    appContext,
                    workerParameters,
                    documentDao.get(),
                    settingsRepository.get(),
                    readerPreferencesRepository.get(),
                    seriesResolutionService.get()
                )
            }

            DocumentMaintenanceWorker::class.java.name -> {
                DocumentMaintenanceWorker(
                    appContext,
                    workerParameters,
                    bookCoverRepository.get(),
                    documentDao.get(),
                    libraryDeletionRepository.get(),
                    seriesResolutionService.get()
                )
            }

            BackupWorker::class.java.name -> {
                BackupWorker(appContext, workerParameters, csvManager.get(), zipJsonBackupManager.get())
            }

            RestoreWorker::class.java.name -> {
                RestoreWorker(appContext, workerParameters, csvManager.get(), zipJsonBackupManager.get())
            }

            ScheduledBackupWorker::class.java.name -> {
                ScheduledBackupWorker(appContext, workerParameters, zipJsonBackupManager.get())
            }

            PeriodicFileScanWorker::class.java.name -> {
                PeriodicFileScanWorker(
                    appContext,
                    workerParameters,
                    documentDao.get(),
                    settingsRepository.get(),
                    readerPreferencesRepository.get()
                )
            }

            else -> {
                null
            }
        }
    }
}
