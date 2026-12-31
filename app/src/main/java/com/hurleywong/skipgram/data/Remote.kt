package com.hurleywong.skipgram.data

import android.content.Context
import android.app.job.*
import android.os.Build
import android.content.ComponentName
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

private const val REFRESH_ID = 0x5347

/** v1.0 scheduled work under both the default and Android 14 WorkManager namespaces. */
fun Context.retireOldRefreshJobs() {
    val scheduler = getSystemService(JobScheduler::class.java)
    fun clean(target: JobScheduler) {
        for (job in target.allPendingJobs) {
            val service = job.service
            if (service.packageName == packageName &&
                service.className == "androidx.work.impl.background.systemjob.SystemJobService") {
                target.cancel(job.id)
            }
        }
    }
    clean(scheduler)
    if (Build.VERSION.SDK_INT >= 34) clean(scheduler.forNamespace("androidx.work.systemjobscheduler"))
}

/** Only register work if at least one remote source is enabled. */
fun Context.scheduleRefresh(active: Boolean) {
    val scheduler = getSystemService(JobScheduler::class.java)
    val existing = scheduler.getPendingJob(REFRESH_ID)
    if (!active) {
        if (existing != null) scheduler.cancel(REFRESH_ID)
    } else if (existing == null) {
        scheduler.schedule(JobInfo.Builder(REFRESH_ID, ComponentName(this, RefreshJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(TimeUnit.DAYS.toMillis(1))
            .setPersisted(true).build())
    }
}

class RefreshJob : JobService() {
    private var task: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        task = CoroutineScope(Dispatchers.IO).launch {
            val retry = try {
                store.ready()
                store.options.value.auto && store.refreshAll() > 0
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { true }
            withContext(Dispatchers.Main) { jobFinished(params, retry) }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        task?.cancel()
        return true
    }
}
