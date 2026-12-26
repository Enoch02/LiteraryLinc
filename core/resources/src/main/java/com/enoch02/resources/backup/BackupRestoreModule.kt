package com.enoch02.resources.backup

import androidx.work.WorkManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
class BackupRestoreModule {

    @Provides
    @Singleton
    fun providesBackupRestoreRepository(workManager: WorkManager): BackupRestoreRepository =
        WorkManagerBackRestoreRepository(workManager)
}
