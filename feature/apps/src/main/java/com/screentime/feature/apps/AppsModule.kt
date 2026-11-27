package com.screentime.feature.apps

import android.content.Context
import com.screentime.core.domain.repository.AppRepository
import com.screentime.feature.apps.data.PackageManagerWrapper
import com.screentime.feature.apps.data.system.UsageStatsWrapper
import com.screentime.feature.apps.repository.AppsRepositoryImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppsModule {
    
    @Provides
    @Singleton
    fun providePackageManagerWrapper(@ApplicationContext context: Context): PackageManagerWrapper {
        return PackageManagerWrapper(context)
    }
    
    @Provides
    @Singleton
    fun provideUsageStatsWrapper(@ApplicationContext context: Context): UsageStatsWrapper {
        return UsageStatsWrapper(context)
    }
    
    @Provides
    @Singleton
    fun provideAppsRepository(impl: AppsRepositoryImpl): AppRepository = impl
}