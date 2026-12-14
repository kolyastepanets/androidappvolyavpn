package com.volya.vpn.di

import android.content.Context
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
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideAuthRepository(
        api: VolyaApi,
        tokenStore: TokenStore,
        moshi: Moshi,
        @ApplicationContext context: Context
    ): AuthRepository {
        return AuthRepository(api, tokenStore, moshi, context)
    }

    @Provides
    @Singleton
    fun provideServerRepository(api: VolyaApi, @ApplicationContext context: Context): ServerRepository {
        return ServerRepository(api, context)
    }

    @Provides
    @Singleton
    fun provideVpnRepository(api: VolyaApi, @ApplicationContext context: Context): VpnRepository {
        return VpnRepository(api, context)
    }

    @Provides
    @Singleton
    fun provideAccountRepository(api: VolyaApi, @ApplicationContext context: Context): AccountRepository {
        return AccountRepository(api, context)
    }

    @Provides
    @Singleton
    fun provideBillingRepository(
        api: VolyaApi,
        billingManager: BillingManager,
        @ApplicationContext context: Context
    ): BillingRepository {
        return BillingRepository(api, billingManager, context)
    }
}
