package com.volya.vpn.di

import com.volya.vpn.data.api.VolyaApi
import com.volya.vpn.data.local.TokenStore
import com.volya.vpn.data.repository.AuthRepository
import com.volya.vpn.data.repository.ServerRepository
import com.volya.vpn.data.repository.VpnRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideAuthRepository(api: VolyaApi, tokenStore: TokenStore): AuthRepository {
        return AuthRepository(api, tokenStore)
    }

    @Provides
    @Singleton
    fun provideServerRepository(api: VolyaApi): ServerRepository {
        return ServerRepository(api)
    }

    @Provides
    @Singleton
    fun provideVpnRepository(api: VolyaApi): VpnRepository {
        return VpnRepository(api)
    }
}
