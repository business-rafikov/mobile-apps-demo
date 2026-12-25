package com.businessdatamanager.feature.onboarding

import com.businessdatamanager.core.data.TermsAcceptanceStore
import com.businessdatamanager.core.data.storage.EmptyStorageEncryption
import com.businessdatamanager.core.diagnostics.Diagnostics
import com.businessdatamanager.core.settings.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.io.IOException
import java.time.Instant
import java.util.Currency
import javax.inject.Inject

/** What onboarding reads and writes. */
internal interface OnboardingStore {
    /** `LEGAL_DOCS_VERSION` of the latest acceptance; `null` before the first one. */
    suspend fun acceptedVersion(): String?

    /** Stores the region format ([region]; `null` = System default) and the currency of the app. */
    suspend fun saveRegion(region: String?, currency: Currency)

    suspend fun accept(docsVersion: String, language: String)

    /**
     * Turns on "Allow encryption" (confirmed at [confirmedAt]) and, while nothing is stored yet, "Encrypt stored data"
     * with encrypted storage (claude/features/storage-encryption.md, *Storage encryption*).
     */
    suspend fun turnOnEncryption(confirmedAt: Instant)
}

internal class DefaultOnboardingStore @Inject constructor(
    private val terms: TermsAcceptanceStore,
    private val settings: SettingsRepository,
    private val storage: EmptyStorageEncryption,
    private val diagnostics: Diagnostics
) : OnboardingStore {
    override suspend fun acceptedVersion(): String? = terms.latest()?.docsVersion

    override suspend fun saveRegion(region: String?, currency: Currency) {
        settings.setRegionFormat(region)
        settings.setCurrency(currency)
    }

    override suspend fun accept(docsVersion: String, language: String) = terms.record(docsVersion, language)

    override suspend fun turnOnEncryption(confirmedAt: Instant) {
        settings.allowEncryption(confirmedAt)
        try {
            if (storage.enable()) settings.setEncryptStoredData(true)
        } catch (e: IllegalStateException) {
            // The keys could not be created: storage stays unencrypted; the Security page can retry.
            diagnostics.report(e, ERROR_KEYS, CONTEXT)
        } catch (e: IOException) {
            diagnostics.report(e, ERROR_KEYS, CONTEXT)
        }
    }

    private companion object {
        const val ERROR_KEYS = "onboarding.encryption.keys_failed"
        const val CONTEXT = "onboarding"
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface OnboardingModule {
    @Binds
    fun bindOnboardingStore(store: DefaultOnboardingStore): OnboardingStore
}
