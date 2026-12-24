package com.hsr.railfocus.di

import com.hsr.railfocus.data.local.AuthSessionStore
import com.hsr.railfocus.data.local.CloudFactsStore
import com.hsr.railfocus.data.local.FileCloudFactsStorage
import com.hsr.railfocus.data.local.SecureAuthStorage
import com.hsr.railfocus.data.remote.auth.AuthApi
import com.hsr.railfocus.data.remote.auth.HttpAuthApi
import com.hsr.railfocus.data.remote.facts.FactsSyncApi
import com.hsr.railfocus.data.remote.facts.HttpFactsSyncApi
import com.hsr.railfocus.data.repository.PermissionRepositoryImpl
import com.hsr.railfocus.domain.repository.PermissionRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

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
