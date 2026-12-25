package com.businessdatamanager.di

import android.content.Context
import android.os.Build
import com.businessdatamanager.BuildConfig
import com.businessdatamanager.core.diagnostics.DiagnosticsEnvironment
import com.businessdatamanager.core.diagnostics.DiagnosticsEnvironmentProvider
import com.businessdatamanager.core.model.config.DomainProperties
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal object DiagnosticsEnvironmentModule {
    @Provides
    fun provideDiagnosticsEnvironment(@ApplicationContext context: Context) = DiagnosticsEnvironmentProvider {
        val locale = context.resources.configuration.locales[0]
        DiagnosticsEnvironment(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE.toLong(),
            domainId = DomainProperties.DOMAIN_ID,
            apiLevel = Build.VERSION.SDK_INT,
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            languageTag = locale.toLanguageTag(),
            regionCode = locale.country,
            // Set by the log itself, which knows how it is stored.
            storageEncrypted = false
        )
    }
}
