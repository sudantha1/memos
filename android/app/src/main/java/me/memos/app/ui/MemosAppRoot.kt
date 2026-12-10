package me.memos.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import me.memos.app.AppContainer
import me.memos.app.SharedPayload
import me.memos.app.data.datastore.UserSession
import me.memos.app.ui.login.LoginScreen
import me.memos.app.ui.main.MainScreen
import me.memos.app.ui.settings.SettingsScreen

private enum class RootScreen {
    Main,
    Settings,
}

@Composable
fun MemosAppRoot(
    container: AppContainer,
    session: UserSession,
    sharedPayload: SharedPayload?,
    onSharedPayloadConsumed: () -> Unit,
) {
    if (!session.isConfigured) {
        LoginScreen(
            repository = container.repository,
            initialBaseUrl = session.baseUrl,
            initialToken = session.token,
        )
        return
    }

    var screen by rememberSaveable { mutableStateOf(RootScreen.Main.name) }
    val current = runCatching { RootScreen.valueOf(screen) }.getOrDefault(RootScreen.Main)

    when (current) {
        RootScreen.Main -> MainScreen(
            repository = container.repository,
            session = session,
            sharedPayload = sharedPayload,
            onSharedPayloadConsumed = onSharedPayloadConsumed,
            onOpenSettings = { screen = RootScreen.Settings.name },
        )
        RootScreen.Settings -> SettingsScreen(
            repository = container.repository,
            session = session,
            onBack = { screen = RootScreen.Main.name },
            onLoggedOut = {
                screen = RootScreen.Main.name
            },
        )
    }
}
