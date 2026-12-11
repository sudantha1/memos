package me.memos.app

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import me.memos.app.data.api.MemosApi
import me.memos.app.data.datastore.AppPreferences
import me.memos.app.data.datastore.UserSession
import me.memos.app.data.repository.MemosRepository
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class MemosApplication : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.preferences.session.collect { container.sessionSnapshot = it }
        }
    }

    /**
     * Coil ImageLoader that attaches the Memos PAT to /file/ requests against the configured
     * server, so private memo attachments/thumbnails can be loaded.
     */
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(container.mediaOkHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15) // keep RAM footprint low
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(64L * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
    }
}

class AppContainer(context: Context) {
    val preferences: AppPreferences = AppPreferences(context.applicationContext)

    @Volatile
    var sessionSnapshot: UserSession = UserSession()

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    /**
     * Authenticated OkHttpClient shared by Coil and Media3/ExoPlayer so private
     * Memos image/video attachments can be streamed with Authorization headers.
     */
    val mediaOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(
            Interceptor { chain ->
                val original = chain.request()
                val session = sessionSnapshot
                val baseUrl = session.normalizedBaseUrl
                val token = session.token
                val isMemosFileRequest = token.isNotBlank() && baseUrl.isNotBlank() &&
                    original.url.toString().startsWith(baseUrl)

                val request = if (isMemosFileRequest) {
                    original.newBuilder()
                        .header("Authorization", "Bearer $token")
                        .build()
                } else {
                    original
                }
                chain.proceed(request)
            },
        )
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    val api: MemosApi = MemosApi(okHttpClient)

    val repository: MemosRepository = MemosRepository(
        context = context.applicationContext,
        preferences = preferences,
        api = api,
    )
}
