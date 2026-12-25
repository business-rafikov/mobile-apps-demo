package com.businessdatamanager

import com.businessdatamanager.core.ui.theme.BrandConfig
import dagger.BindsOptionalOf
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** The active domain may bind its own look; without one the app has the main app brand. */
@Module
@InstallIn(SingletonComponent::class)
internal interface BrandModule {
    @BindsOptionalOf
    fun domainBrand(): BrandConfig
}
