package com.enoch02.resources.workers

import android.content.Context
import androidx.work.WorkManager
import com.enoch02.coverfile.BookCoverRepository
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.export_and_import.csv.CSVManager
import com.enoch02.database.export_and_import.zipjson.ZipJsonBackupManager
import com.enoch02.resources.library.LibraryDeletionRepository
import com.enoch02.resources.workers.backup_restore.BackupRestoreRepository
import com.enoch02.resources.workers.backup_restore.WorkManagerBackRestoreRepository
import com.enoch02.resources.workers.file_scan.DocumentScanRepository
import com.enoch02.resources.workers.file_scan.WorkManagerDocumentScanRepository
import com.enoch02.settings.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
class WorkerModule {

    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager {
        return WorkManager.getInstance(context)
    }

    @Provides
    @Singleton
    fun providesDocumentScanRepository(
        @ApplicationContext context: Context,
        workManager: WorkManager
    ): DocumentScanRepository =
        WorkManagerDocumentScanRepository(context, workManager)

    @Provides
    @Singleton
    fun providesBackupRestoreRepository(workManager: WorkManager): BackupRestoreRepository =
        WorkManagerBackRestoreRepository(workManager)

    @Provides
    fun providesWorkerFactory(
        documentDao: Provider<DocumentDao>,
        bookCoverRepository: Provider<BookCoverRepository>,
        libraryDeletionRepository: Provider<LibraryDeletionRepository>,
        csvManager: Provider<CSVManager>,
        zipJsonBackupManager: Provider<ZipJsonBackupManager>,
        settingsRepository: Provider<SettingsRepository>
    ) =
        WorkerFactory(
            documentDao,
            bookCoverRepository,
            libraryDeletionRepository,
            csvManager,
            zipJsonBackupManager,
            settingsRepository
        )
}
