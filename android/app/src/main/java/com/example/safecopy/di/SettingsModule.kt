package com.example.safecopy.di

import com.example.safecopy.data.settings.SharedPreferencesSecuritySettingsRepository
import com.example.safecopy.domain.settings.SecuritySettingsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SettingsModule {
    @Binds
    @Singleton
    abstract fun bindSecuritySettingsRepository(
        impl: SharedPreferencesSecuritySettingsRepository,
    ): SecuritySettingsRepository
}
