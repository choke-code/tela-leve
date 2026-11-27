package com.screentime.core.database

import android.content.Context
import com.screentime.core.database.repository.AppRepositoryImpl
import com.screentime.core.database.repository.SiteRepositoryImpl
import com.screentime.core.domain.repository.SiteRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return AppDatabase.getInstance(context)
    }

    @Provides
    @Singleton
    fun provideSiteRepository(impl: SiteRepositoryImpl): SiteRepository = impl
}
