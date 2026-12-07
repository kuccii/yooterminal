package com.yooterminal.pos

import android.content.Context
import androidx.annotation.MainThread
import androidx.room.Room
import com.yooterminal.pos.auth.AuthApi
import com.yooterminal.pos.auth.OperatorRepository
import com.yooterminal.pos.data.ApiClient
import com.yooterminal.pos.data.CacheDatabase
import com.yooterminal.pos.data.CacheRepository
import com.yooterminal.pos.data.Company
import com.yooterminal.pos.data.CompanyStore
import com.yooterminal.pos.data.ContextRepository
import com.yooterminal.pos.data.HttpEntitySource
import com.yooterminal.pos.data.KeyValueStore
import com.yooterminal.pos.data.SessionStore
import com.yooterminal.pos.data.SharedPrefsStore
import com.yooterminal.pos.data.TokenCipher
import com.yooterminal.pos.data.AndroidTokenCipher
import com.yooterminal.pos.overview.OverviewRepository

/**
 * The dependency injection container for the operator app.
 *
 * Wires the session store, API client, entity source, auth API, operator repository,
 * and company store. Later tasks add a Room cache and per-screen contexts.
 */
class AppContainer(
    context: Context,
    baseUrl: String = ApiClient.PRODUCTION_BASE_URL,
) {

    private val store: KeyValueStore = SharedPrefsStore(context)
    private val cipher: TokenCipher = AndroidTokenCipher()

    /** The session store backed by Android Keystore for the bearer token. */
    val session: SessionStore = SessionStore(store, cipher)

    /** HTTPS-only API client for JSON requests. */
    val api: ApiClient = ApiClient.production(session)

    /** Entity API for reading and writing operator entities. */
    val entities: HttpEntitySource = HttpEntitySource(api)

    /** Authentication API for sign-in. */
    val authApi: AuthApi = AuthApi(api, session)

    /** Repository for resolving an account's company. */
    val operators: OperatorRepository = OperatorRepository(entities)

    /** Persistence for the current company selection. */
    val company: CompanyStore = CompanyStore(store)

    /** Offline response cache; a broken cache degrades to "no cache" rather than crashing. */
    val cache: CacheRepository = CacheRepository(
        Room.databaseBuilder(context, CacheDatabase::class.java, "yooterminal-cache.db")
            .fallbackToDestructiveMigration()
            .build()
            .cacheDao()
    )

    /** Context repository for fetching server context (operator, time, app policy). */
    val contexts: ContextRepository = ContextRepository(api)

    /** Overview repository for loading dashboard metrics. */
    val overview: OverviewRepository = OverviewRepository(entities, cache)
}