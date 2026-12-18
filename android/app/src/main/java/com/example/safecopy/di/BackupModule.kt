package com.example.safecopy.di

import android.content.Context
import com.example.safecopy.data.backup.BackupManager
import com.example.safecopy.domain.auth.SessionManager
import com.example.safecopy.domain.documents.DocumentRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object BackupModule {
    @Provides
    @Singleton
    fun provideBackupManager(
        @ApplicationContext context: Context,
        documentRepository: DocumentRepository,
        sessionManager: SessionManager
    ): BackupManager {
        return BackupManager(documentRepository, sessionManager, context)
    }
}