package com.enoch02.resources.workers

import com.enoch02.coverfile.BookCoverRepository
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.export_and_import.csv.CSVManager
import com.enoch02.database.export_and_import.zipjson.ZipJsonBackupManager
import com.enoch02.resources.documents.SeriesResolutionService
import com.enoch02.resources.library.LibraryDeletionRepository
import com.enoch02.settings.ReaderPreferencesRepository
import com.enoch02.settings.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider

@Module
@InstallIn(SingletonComponent::class)
class WorkerModule {

    @Provides
    fun providesWorkerFactory(
        documentDao: Provider<DocumentDao>,
        bookCoverRepository: Provider<BookCoverRepository>,
        libraryDeletionRepository: Provider<LibraryDeletionRepository>,
        csvManager: Provider<CSVManager>,
        zipJsonBackupManager: Provider<ZipJsonBackupManager>,
        settingsRepository: Provider<SettingsRepository>,
        readerPreferencesRepository: Provider<ReaderPreferencesRepository>,
        seriesResolutionService: Provider<SeriesResolutionService>
    ) =
        WorkerFactory(
            documentDao,
            bookCoverRepository,
            libraryDeletionRepository,
            csvManager,
            zipJsonBackupManager,
            settingsRepository,
            readerPreferencesRepository,
            seriesResolutionService
        )
}
