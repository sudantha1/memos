package me.memos.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.memos.app.ui.MemosAppRoot
import me.memos.app.ui.theme.MemosTheme

data class SharedPayload(
    val text: String = "",
    val imageUris: List<Uri> = emptyList(),
) {
    val isEmpty: Boolean get() = text.isBlank() && imageUris.isEmpty()
}

class MainActivity : ComponentActivity() {

    private var sharedPayload by mutableStateOf<SharedPayload?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        sharedPayload = parseShareIntent(intent) ?: restorePayload(savedInstanceState)

        val container = (application as MemosApplication).container
        setContent {
            val session by container.preferences.session.collectAsStateWithLifecycle(
                initialValue = container.sessionSnapshot,
            )
            MemosTheme(
                themeMode = session.themeMode,
                dynamicColor = session.dynamicColor,
            ) {
                MemosAppRoot(
                    container = container,
                    session = session,
                    sharedPayload = sharedPayload,
                    onSharedPayloadConsumed = { sharedPayload = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseShareIntent(intent)?.let { sharedPayload = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        sharedPayload?.let {
            outState.putString(KEY_SHARE_TEXT, it.text)
            outState.putParcelableArrayList(KEY_SHARE_URIS, ArrayList(it.imageUris))
        }
    }

    private fun restorePayload(savedInstanceState: Bundle?): SharedPayload? {
        if (savedInstanceState == null) return null
        val text = savedInstanceState.getString(KEY_SHARE_TEXT).orEmpty()
        val uris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            savedInstanceState.getParcelableArrayList(KEY_SHARE_URIS, Uri::class.java).orEmpty()
        } else {
            @Suppress("DEPRECATION")
            savedInstanceState.getParcelableArrayList<Uri>(KEY_SHARE_URIS).orEmpty()
        }
        val payload = SharedPayload(text = text, imageUris = uris)
        return payload.takeUnless { it.isEmpty }
    }

    private fun parseShareIntent(intent: Intent?): SharedPayload? {
        if (intent == null) return null
        val action = intent.action ?: return null
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return null

        val type = intent.type.orEmpty()
        val text = when {
            type.startsWith("text/") || action == Intent.ACTION_SEND -> {
                intent.getStringExtra(Intent.EXTRA_TEXT)
                    ?: intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
                    ?: ""
            }
            else -> intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        }

        val images: List<Uri> = when (action) {
            Intent.ACTION_SEND -> {
                if (type.startsWith("image/") || type.startsWith("video/")) {
                    listOfNotNull(intentParcelable(intent, Intent.EXTRA_STREAM))
                } else {
                    emptyList()
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                if (type.startsWith("image/") || type.startsWith("video/")) {
                    intentParcelableArrayList(intent, Intent.EXTRA_STREAM)
                } else {
                    emptyList()
                }
            }
            else -> emptyList()
        }

        // Also capture a shared URL in EXTRA_TEXT when it's a mixed share.
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
        val composedText = listOf(subject, text)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("\n\n")

        val payload = SharedPayload(text = composedText, imageUris = images)
        return payload.takeUnless { it.isEmpty }
    }

    @Suppress("DEPRECATION")
    private fun intentParcelable(intent: Intent, key: String): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(key, Uri::class.java)
        } else {
            intent.getParcelableExtra(key)
        }
    }

    @Suppress("DEPRECATION")
    private fun intentParcelableArrayList(intent: Intent, key: String): List<Uri> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(key, Uri::class.java).orEmpty()
        } else {
            intent.getParcelableArrayListExtra(key) ?: emptyList()
        }
    }

    companion object {
        private const val KEY_SHARE_TEXT = "share_text"
        private const val KEY_SHARE_URIS = "share_uris"
    }
}
