package com.businessdatamanager.di

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import com.businessdatamanager.core.data.DefaultGroupNames
import com.businessdatamanager.feature.contacts.label
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

/**
 * The default groups are named with their type's label in the app language at the moment `common.db` is created
 * (`claude/data/common-db.md`, `groups`): the per-app language when one is chosen, otherwise the system's.
 */
@Module
@InstallIn(SingletonComponent::class)
internal object DefaultGroupNamesModule {
    @Provides
    fun provideDefaultGroupNames(@ApplicationContext context: Context): DefaultGroupNames = DefaultGroupNames { type ->
        val locales = AppCompatDelegate.getApplicationLocales()
        val localized = if (locales.isEmpty) {
            context
        } else {
            val configuration = Configuration(context.resources.configuration)
            configuration.setLocales(android.os.LocaleList.forLanguageTags(locales.toLanguageTags()))
            context.createConfigurationContext(configuration)
        }
        localized.getString(type.label)
    }
}
