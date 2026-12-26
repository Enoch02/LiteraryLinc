package com.enoch02.resources.documents

import android.content.Context
import androidx.work.WorkManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
class DocumentScanModule {

    @Provides
    @Singleton
    fun providesDocumentScanRepository(
        @ApplicationContext context: Context,
        workManager: WorkManager
    ): DocumentScanRepository =
        WorkManagerDocumentScanRepository(context, workManager)
}
