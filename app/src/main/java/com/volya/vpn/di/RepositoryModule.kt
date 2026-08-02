package com.volya.vpn.di

import com.squareup.moshi.Moshi
import com.volya.vpn.data.api.VolyaApi
import com.volya.vpn.data.billing.BillingManager
import com.volya.vpn.data.local.TokenStore
import com.volya.vpn.data.repository.AccountRepository
import com.volya.vpn.data.repository.AuthRepository
import com.volya.vpn.data.repository.BillingRepository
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
    fun provideAuthRepository(api: VolyaApi, tokenStore: TokenStore, moshi: Moshi): AuthRepository {
        return AuthRepository(api, tokenStore, moshi)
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

    @Provides
    @Singleton
    fun provideAccountRepository(api: VolyaApi): AccountRepository {
        return AccountRepository(api)
    }

    @Provides
    @Singleton
    fun provideBillingRepository(api: VolyaApi, billingManager: BillingManager): BillingRepository {
        return BillingRepository(api, billingManager)
    }
}
