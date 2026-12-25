package com.businessdatamanager.core.share

import android.content.Context
import com.businessdatamanager.core.data.SharingLogStore
import com.businessdatamanager.core.diagnostics.Diagnostics
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
internal object ShareModule {
    @Provides
    @Singleton
    fun provideFileSharer(
        @ApplicationContext context: Context,
        intents: ShareIntents,
        log: SharingLogStore,
        diagnostics: Diagnostics
    ): FileSharer = SystemFileSharer(
        context = context,
        intents = intents,
        log = { entry ->
            log.add(
                itemKind = entry.kind,
                target = entry.target,
                isViaChooser = entry.isViaChooser,
                targetPackage = entry.packageName,
                mimeType = entry.mimeType,
                sizeBytes = entry.sizeBytes,
                isEncrypted = entry.isEncrypted,
                exportId = entry.exportId
            )
        },
        documents = SavedDocuments(context.contentResolver, diagnostics),
        diagnostics = diagnostics,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    )
}
