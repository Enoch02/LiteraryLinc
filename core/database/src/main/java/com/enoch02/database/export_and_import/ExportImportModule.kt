package com.enoch02.database.export_and_import

import android.app.Application
import com.enoch02.coverfile.BookCoverRepository
import com.enoch02.database.dao.BookDao
import com.enoch02.database.export_and_import.csv.CSVManager
import com.enoch02.database.export_and_import.zipjson.ZipJsonBackupManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
class ExportImportModule {
    @Provides
    fun providesCSVManager(
        application: Application,
        bookDao: BookDao,
        bookCoverRepository: BookCoverRepository
    ) = CSVManager(application, bookDao, bookCoverRepository)

    @Provides
    fun providesZipJsonBackupManager(
        application: Application,
        bookDao: BookDao,
        bookCoverRepository: BookCoverRepository
    ) = ZipJsonBackupManager(application, bookDao, bookCoverRepository)
}
