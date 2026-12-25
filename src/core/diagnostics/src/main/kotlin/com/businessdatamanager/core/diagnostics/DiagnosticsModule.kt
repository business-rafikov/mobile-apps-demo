package com.businessdatamanager.core.diagnostics

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Provider
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers

@Module
@InstallIn(SingletonComponent::class)
internal interface DiagnosticsModule {
    @Binds
    fun bindDiagnostics(diagnostics: LocalDiagnostics): Diagnostics

    @Binds
    fun bindLog(diagnostics: LocalDiagnostics): DiagnosticsLog

    companion object {
        @Provides
        @Singleton
        fun provideLocalDiagnostics(
            @ApplicationContext context: Context,
            environment: DiagnosticsEnvironmentProvider,
            // The keys report to the diagnostics themselves.
            protection: Provider<LogProtectionProvider>
        ): LocalDiagnostics {
            val clock = Clock.systemUTC()
            // noBackupFilesDir: the log is excluded from backup (claude/main/robustness.md).
            val store = DiagnosticsLogStore(context.noBackupFilesDir.resolve(DIRECTORY), clock)
            return LocalDiagnostics(store, environment, { protection.get().current() }, clock, Dispatchers.IO)
        }

        private const val DIRECTORY = "diagnostics"
    }
}
