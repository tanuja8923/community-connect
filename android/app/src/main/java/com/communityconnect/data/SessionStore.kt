package com.communityconnect.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("session")

data class Session(val token: String, val name: String, val role: String) {
    val auth get() = "Bearer $token"
}

class SessionStore(private val context: Context) {
    private val token = stringPreferencesKey("token")
    private val name = stringPreferencesKey("name")
    private val role = stringPreferencesKey("role")

    val session: Flow<Session?> = context.store.data.map { p ->
        p[token]?.let { Session(it, p[name].orEmpty(), p[role].orEmpty()) }
    }

    suspend fun save(t: String, user: User) {
        context.store.edit { it[token] = t; it[name] = user.name; it[role] = user.role }
    }

    suspend fun clear() {
        context.store.edit { it.clear() }
    }
}
