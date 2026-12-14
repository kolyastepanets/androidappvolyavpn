package com.volya.vpn.di

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.volya.vpn.BuildConfig
import com.volya.vpn.data.api.ApiFailoverInterceptor
import com.volya.vpn.data.api.ApiHeadersInterceptor
import com.volya.vpn.data.api.ApiHosts
import com.volya.vpn.data.api.AuthInterceptor
import com.volya.vpn.data.api.SessionManager
import com.volya.vpn.data.api.VolyaApi
import com.volya.vpn.data.local.TokenStore
import com.volya.vpn.data.local.WgKeyStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideTokenStore(@ApplicationContext context: Context): TokenStore {
        return TokenStore(context)
    }

    @Provides
    @Singleton
    fun provideWgKeyStore(@ApplicationContext context: Context): WgKeyStore {
        return WgKeyStore(context)
    }

    @Provides
    @Singleton
    fun provideMoshi(): Moshi {
        return Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    @Provides
    @Singleton
    fun provideApiHosts(): ApiHosts {
        return ApiHosts(BuildConfig.API_BASE_URLS.toList())
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        tokenStore: TokenStore,
        sessionManager: SessionManager,
        apiHosts: ApiHosts
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(ApiFailoverInterceptor(apiHosts))
            .addInterceptor(ApiHeadersInterceptor())
            .addInterceptor(AuthInterceptor(tokenStore, sessionManager))
            .addInterceptor(
                HttpLoggingInterceptor().apply {
                    level = if (BuildConfig.DEBUG) {
                        HttpLoggingInterceptor.Level.BODY
                    } else {
                        HttpLoggingInterceptor.Level.NONE
                    }
                }
            )
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, moshi: Moshi, apiHosts: ApiHosts): Retrofit {
        return Retrofit.Builder()
            .baseUrl(apiHosts.all.first())
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
    }

    @Provides
    @Singleton
    fun provideVolyaApi(retrofit: Retrofit): VolyaApi {
        return retrofit.create(VolyaApi::class.java)
    }
}
