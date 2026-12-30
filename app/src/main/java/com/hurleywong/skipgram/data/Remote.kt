package com.hurleywong.skipgram.data

import android.content.Context
import androidx.work.*
import com.hurleywong.skipgram.engine.Source
import kotlinx.coroutines.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.http.*
import java.io.InputStream
import java.util.concurrent.TimeUnit

const val EXAMPLE = "https://raw.githubusercontent.com/AIsouler/GKD_subscription/main/dist/AIsouler_gkd.json5"
const val LIMIT = 4 * 1024 * 1024

interface Api {
    @GET @Streaming suspend fun get(@Url url: String): ResponseBody
}
object Remote {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15,TimeUnit.SECONDS).readTimeout(30,TimeUnit.SECONDS)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            val request = chain.request()
            require(request.isHttps)
            chain.proceed(request.newBuilder().header("User-Agent","SkipGram-Android").build())
        }.build()
    val api: Api = Retrofit.Builder().client(client).baseUrl("https://api.github.com/")
        .build().create(Api::class.java)
}

fun InputStream.readRuleFile(): String = buffered().use { stream ->
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (true) {
        val n = stream.read(buf)
        if (n < 0) break
        require(out.size() + n <= LIMIT) { "规则文件不能超过 4 MiB" }
        out.write(buf,0,n)
    }
    out.toString("UTF-8")
}

suspend fun Store.subscribe(address: String, id: String? = null): Source = withContext(Dispatchers.IO) {
    val url = address.trim().toHttpUrl()
    require(url.isHttps && url.username.isEmpty() && url.password.isEmpty()) { "请输入 HTTPS 直链" }
    val raw = Remote.api.get(url.toString()).use { it.byteStream().readRuleFile() }
    save(raw,url.toString(),id)
}

suspend fun Store.refreshAll(): Int {
    ready()
    var errors = 0
    for (source in sources.value.filter { it.url.isNotBlank() && options.value.enabled(it.id) }) {
        try { subscribe(source.url,source.id) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { errors++ }
    }
    return errors
}

class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context,params) {
    override suspend fun doWork(): Result {
        val errors = applicationContext.store.refreshAll()
        return if (errors > 0 && runAttemptCount < 2) Result.retry() else Result.success()
    }
}

fun Context.scheduleRefresh(active: Boolean) {
    val work = WorkManager.getInstance(this)
    if (!active) { work.cancelUniqueWork("subscriptions"); return }
    val request = PeriodicWorkRequestBuilder<RefreshWorker>(24,TimeUnit.HOURS)
        .setInitialDelay(24,TimeUnit.HOURS)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    work.enqueueUniquePeriodicWork("subscriptions",ExistingPeriodicWorkPolicy.KEEP,request)
}
