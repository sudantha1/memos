package me.memos.app.data.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import me.memos.app.data.model.MemoLayoutMode
import me.memos.app.data.model.MemoSortDirection
import me.memos.app.data.model.MemoSortField
import java.io.IOException

private val Context.dataStore by preferencesDataStore(name = "memos_settings")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

data class UserSession(
    val baseUrl: String = "",
    val token: String = "",
    val userName: String = "",
    val username: String = "",
    val displayName: String = "",
    val avatarUrl: String = "",
    val role: String = "",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val layoutMode: MemoLayoutMode = MemoLayoutMode.LIST,
    val fullWidth: Boolean = false,
    val sortField: MemoSortField = MemoSortField.CREATE_TIME,
    val sortDirection: MemoSortDirection = MemoSortDirection.DESC,
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && token.isNotBlank()

    val normalizedBaseUrl: String
        get() = baseUrl.trim().trimEnd('/')
}

class AppPreferences(private val context: Context) {

    private object Keys {
        val BASE_URL = stringPreferencesKey("base_url")
        val TOKEN = stringPreferencesKey("token")
        val USER_NAME = stringPreferencesKey("user_name")
        val USERNAME = stringPreferencesKey("username")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val AVATAR_URL = stringPreferencesKey("avatar_url")
        val ROLE = stringPreferencesKey("role")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val LAYOUT_MODE = stringPreferencesKey("layout_mode")
        val FULL_WIDTH = booleanPreferencesKey("full_width")
        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORT_DIRECTION = stringPreferencesKey("sort_direction")
    }

    val session: Flow<UserSession> = context.dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            UserSession(
                baseUrl = prefs[Keys.BASE_URL].orEmpty(),
                token = prefs[Keys.TOKEN].orEmpty(),
                userName = prefs[Keys.USER_NAME].orEmpty(),
                username = prefs[Keys.USERNAME].orEmpty(),
                displayName = prefs[Keys.DISPLAY_NAME].orEmpty(),
                avatarUrl = prefs[Keys.AVATAR_URL].orEmpty(),
                role = prefs[Keys.ROLE].orEmpty(),
                themeMode = runCatching {
                    ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
                }.getOrDefault(ThemeMode.DARK),
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
                layoutMode = runCatching {
                    MemoLayoutMode.valueOf(prefs[Keys.LAYOUT_MODE] ?: MemoLayoutMode.LIST.name)
                }.getOrDefault(MemoLayoutMode.LIST),
                fullWidth = prefs[Keys.FULL_WIDTH] ?: false,
                sortField = runCatching {
                    MemoSortField.valueOf(prefs[Keys.SORT_FIELD] ?: MemoSortField.CREATE_TIME.name)
                }.getOrDefault(MemoSortField.CREATE_TIME),
                sortDirection = runCatching {
                    MemoSortDirection.valueOf(prefs[Keys.SORT_DIRECTION] ?: MemoSortDirection.DESC.name)
                }.getOrDefault(MemoSortDirection.DESC),
            )
        }

    suspend fun saveConnection(baseUrl: String, token: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BASE_URL] = baseUrl.trim().trimEnd('/')
            prefs[Keys.TOKEN] = token.trim()
        }
    }

    suspend fun saveUserProfile(
        userName: String,
        username: String,
        displayName: String,
        avatarUrl: String,
        role: String,
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = userName
            prefs[Keys.USERNAME] = username
            prefs[Keys.DISPLAY_NAME] = displayName
            prefs[Keys.AVATAR_URL] = avatarUrl
            prefs[Keys.ROLE] = role
        }
    }

    suspend fun saveThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun saveDynamicColor(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DYNAMIC_COLOR] = enabled
        }
    }

    suspend fun saveLayoutMode(mode: MemoLayoutMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAYOUT_MODE] = mode.name
        }
    }

    suspend fun saveFullWidth(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.FULL_WIDTH] = enabled
        }
    }

    suspend fun saveSortField(field: MemoSortField) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SORT_FIELD] = field.name
        }
    }

    suspend fun saveSortDirection(direction: MemoSortDirection) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SORT_DIRECTION] = direction.name
        }
    }

    suspend fun clearSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.TOKEN)
            prefs.remove(Keys.USER_NAME)
            prefs.remove(Keys.USERNAME)
            prefs.remove(Keys.DISPLAY_NAME)
            prefs.remove(Keys.AVATAR_URL)
            prefs.remove(Keys.ROLE)
        }
    }

    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }
}
