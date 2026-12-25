package com.businessdatamanager.di

import android.content.Context
import com.businessdatamanager.core.model.field.PhoneNumbers
import com.businessdatamanager.core.ui.phone.LibPhoneNumbers
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** One libphonenumber instance per process: loading its metadata is slow (claude/main/field-types.md). */
@Module
@InstallIn(SingletonComponent::class)
internal object PhoneNumbersModule {
    @Provides
    @Singleton
    fun providePhoneNumbers(@ApplicationContext context: Context): PhoneNumbers = LibPhoneNumbers.create(context)
}
