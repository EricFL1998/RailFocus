package com.hsr.railfocus.di

import com.hsr.railfocus.data.graph.RailGraph
import com.hsr.railfocus.data.local.AuthSessionStore
import com.hsr.railfocus.data.local.CloudFactsStore
import com.hsr.railfocus.data.local.FileCloudFactsStorage
import com.hsr.railfocus.data.local.SecureAuthStorage
import com.hsr.railfocus.data.local.dataaccess.VisitedStationDataAccess
import com.hsr.railfocus.data.remote.auth.AuthApi
import com.hsr.railfocus.data.remote.auth.HttpAuthApi
import com.hsr.railfocus.data.remote.facts.FactsSyncApi
import com.hsr.railfocus.data.remote.facts.HttpFactsSyncApi
import com.hsr.railfocus.data.repository.JourneyRepository
import com.hsr.railfocus.data.repository.PermissionRepositoryImpl
import com.hsr.railfocus.data.repository.WeatherRepository
import com.hsr.railfocus.domain.repository.JourneyStore
import com.hsr.railfocus.domain.repository.PermissionRepository
import com.hsr.railfocus.domain.repository.RailNetwork
import com.hsr.railfocus.domain.repository.VisitedStations
import com.hsr.railfocus.domain.repository.WeatherSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    abstract fun bindJourneyStore(impl: JourneyRepository): JourneyStore

    @Binds
    abstract fun bindRailNetwork(impl: RailGraph): RailNetwork

    @Binds
    abstract fun bindVisitedStations(impl: VisitedStationDataAccess): VisitedStations

    @Binds
    abstract fun bindWeatherSource(impl: WeatherRepository): WeatherSource

    @Binds
    @Singleton
    abstract fun bindPermissionRepository(
        impl: PermissionRepositoryImpl,
    ): PermissionRepository

    @Binds
    @Singleton
    abstract fun bindAuthSessionStore(
        impl: SecureAuthStorage,
    ): AuthSessionStore

    @Binds
    @Singleton
    abstract fun bindAuthApi(
        impl: HttpAuthApi,
    ): AuthApi

    @Binds
    @Singleton
    abstract fun bindFactsSyncApi(
        impl: HttpFactsSyncApi,
    ): FactsSyncApi

    @Binds
    @Singleton
    abstract fun bindCloudFactsStore(
        impl: FileCloudFactsStorage,
    ): CloudFactsStore
}
