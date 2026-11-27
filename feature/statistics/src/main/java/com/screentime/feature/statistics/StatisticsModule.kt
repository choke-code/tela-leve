package com.screentime.feature.statistics

import com.screentime.core.domain.repository.AppRepository
import com.screentime.core.domain.repository.SiteRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object StatisticsModule {
    // Statistics uses existing repositories, no new bindings needed
}