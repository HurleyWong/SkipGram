package com.hurleywong.skipgram.data

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import android.util.AtomicFile
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import org.json.JSONObject
import com.hurleywong.skipgram.engine.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@Entity(tableName = "events", indices = [Index("time"), Index("pkg")])
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long, val pkg: String, val app: String,
    val ruleId: String, val ruleName: String, val method: String
)
data class AppCount(val pkg: String, val app: String, val total: Int)
data class DayCount(val day: String, val total: Int)
data class TrendData(val labels: List<String>, val counts: List<Int>)
@Dao interface Events {
    @Insert suspend fun add(row: Event)
    @Query("SELECT * FROM events ORDER BY time DESC LIMIT :limit")
    fun latest(limit: Int): Flow<List<Event>>
    @Query("SELECT * FROM events WHERE pkg = :pkg ORDER BY time DESC LIMIT :limit")
    fun inApp(pkg: String, limit: Int): Flow<List<Event>>
    @Query("SELECT * FROM events WHERE (:pkg = '' OR pkg = :pkg) AND (app LIKE '%' || :query || '%' OR ruleName LIKE '%' || :query || '%' OR pkg LIKE '%' || :query || '%') ORDER BY time DESC LIMIT :limit")
    fun recent(pkg: String, query: String, limit: Int): Flow<List<Event>>
    @Query("SELECT pkg, MAX(app) AS app, COUNT(*) AS total FROM events GROUP BY pkg ORDER BY total DESC")
    fun apps(): Flow<List<AppCount>>
    @Query("SELECT COUNT(*) FROM events WHERE time >= :since")
    fun count(since: Long): Flow<Int>
    @Query("SELECT date(time/1000, 'unixepoch', 'localtime') AS day, COUNT(*) AS total FROM events WHERE time >= :since GROUP BY day")
    fun days(since: Long): Flow<List<DayCount>>
    @Query("DELETE FROM events") suspend fun clear()
}
@Database(entities = [Event::class], version = 1)
abstract class History : RoomDatabase() { abstract fun events(): Events }

class SkipApp : Application() {
    val store by lazy { Store(this) }
}
val Context.store: Store get() = (applicationContext as SkipApp).store

private val Context.prefs by preferencesDataStore("options")

data class Options(
    val active: Boolean = true, val notice: Boolean = false, val hidden: Boolean = false,
    val auto: Boolean = true, val theme: String = "跟随系统",
    val off: Set<String> = emptySet(), val on: Set<String> = emptySet(), val doubanVision: Boolean = false
) {
    fun enabled(key: String, default: Boolean = true) = key !in off && (default || key in on)
}

fun LocalDate.millis() = atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

@OptIn(ExperimentalCoroutinesApi::class)
class Store(val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pref = context.prefs
    val options = pref.data.map {
        Options(it[booleanPreferencesKey("active")] ?: true, it[booleanPreferencesKey("notice")] ?: false,
            it[booleanPreferencesKey("hidden")] ?: false, it[booleanPreferencesKey("auto")] ?: true,
            it[stringPreferencesKey("theme")] ?: "跟随系统", it[stringSetPreferencesKey("off")].orEmpty(),
            it[stringSetPreferencesKey("on")].orEmpty(),it[booleanPreferencesKey("doubanVision")] ?: false)
    }.stateIn(scope, SharingStarted.Eagerly, Options(active = false))
    val events by lazy { Room.databaseBuilder(context, History::class.java, "history.db").build().events() }
    private val day by lazy { callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) { trySend(LocalDate.now()) }
        }
        val actions = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, actions, ContextCompat.RECEIVER_NOT_EXPORTED)
        trySend(LocalDate.now())
        awaitClose { context.unregisterReceiver(receiver) }
    }.shareIn(scope, SharingStarted.WhileSubscribed(5000,0), replay=1) }

    val today by lazy {
        day.flatMapLatest { events.count(it.millis()) }.flowOn(Dispatchers.IO)
            .stateIn(scope, SharingStarted.WhileSubscribed(5000), 0)
    }

    // The graph already includes today. Build all labels, totals and values on the IO
    // dispatcher so the first frame never waits for the time zone or a database query.
    fun trend(days: Int) = day.flatMapLatest { date ->
        val dates = (days-1 downTo 0).map { date.minusDays(it.toLong()) }
        val keys = dates.map { it.toString() }
        val labels = dates.map { "${it.monthValue}/${it.dayOfMonth}" }
        events.days(dates.first().millis()).map { rows ->
            val entries = rows.associate { it.day to it.total }
            TrendData(labels, keys.map { entries[it] ?: 0 })
        }
    }.flowOn(Dispatchers.IO)
    private val dir = File(context.filesDir, "rules")
    private val guard = Mutex()
    private val data = MutableStateFlow<List<Source>>(emptyList())
    val sources = data.asStateFlow()
    private val loaded = CompletableDeferred<Unit>()
    val connected = MutableStateFlow(false)
    val doubanStatus = MutableStateFlow("本次服务运行期间尚未检测到豆瓣开屏")
    val busy = MutableStateFlow(false)

    private val started = java.util.concurrent.atomic.AtomicBoolean(false)

    /** The service and refresh jobs start immediately, even without a visible Activity. */
    fun start() {
        if (!started.compareAndSet(false,true)) return
        scope.launch {
            ready()
            val migrated = booleanPreferencesKey("scheduleMigrated")
            if (pref.data.first()[migrated] != true) {
                context.retireOldRefreshJobs()
                pref.edit { it[migrated]=true }
            }
            combine(sources, options) { files, prefs ->
                prefs.auto && files.any { it.url.isNotEmpty() && prefs.enabled(it.id) }
            }.distinctUntilChanged().collect { context.scheduleRefresh(it) }
        }
        scope.launch {
            try {
                dir.mkdirs()
                val builtin = context.assets.open("default_rules.json").bufferedReader().use { it.readText() }
                val files = dir.listFiles().orEmpty().map { it.name.removeSuffix(".bak") }
                    .filter { it.endsWith(".json") }.distinct().sorted()
                data.value = listOf(RuleParser.parse(BUILTIN,builtin)) + files.mapNotNull { name ->
                    runCatching {
                        val content = AtomicFile(File(dir,name)).readFully().toString(Charsets.UTF_8)
                        val o = JSONObject(content)
                        RuleParser.parse(name.removeSuffix(".json"),o.getString("raw"),
                            o.getString("url"),o.getLong("time"))
                    }.getOrNull()
                }
            } finally { loaded.complete(Unit) }
        }
    }

    suspend fun ready() {
        start()
        loaded.await()
    }
    suspend fun flag(name: String, value: Boolean) { pref.edit { it[booleanPreferencesKey(name)] = value } }
    suspend fun theme(name: String) { pref.edit { it[stringPreferencesKey("theme")] = name } }
    suspend fun toggle(id: String, value: Boolean) {
        pref.edit { p ->
            for (key in listOf("on","off")) {
                val k = stringSetPreferencesKey(key)
                val set = p[k].orEmpty()
                p[k] = if ((key == "on") == value) set + id else set - id
            }
        }
    }

    suspend fun save(raw: String, url: String = "", existing: String? = null): Source = withContext(Dispatchers.IO) {
        ready()
        guard.withLock {
            val id = existing ?: UUID.randomUUID().toString()
            require(existing == null || (id != BUILTIN && data.value.any { it.id == id })) { "规则已删除" }
            require(url.isBlank() || data.value.none { it.url == url && it.id != id }) { "订阅已存在" }
            val old = data.value.find { it.id == existing }
            val item = if (old != null && old.url == url && old.raw == raw) {
                Source(id,old.name,old.raw,url,old.groups,old.skipped,System.currentTimeMillis())
            } else RuleParser.parse(id,raw,url,System.currentTimeMillis())
            val file = AtomicFile(File(dir,"$id.json"))
            val body = JSONObject().apply {
                put("raw",raw); put("url",url); put("time",item.modified)
            }.toString().toByteArray()
            val stream = file.startWrite()
            try { stream.write(body); file.finishWrite(stream) }
            catch (e: Exception) { file.failWrite(stream); throw e }
            data.value = data.value.filterNot { it.id == id } + item
            item
        }
    }
    suspend fun remove(id: String) = withContext(Dispatchers.IO) {
        ready()
        guard.withLock {
            require(id != BUILTIN && data.value.any { it.id == id })
            AtomicFile(File(dir,"$id.json")).delete()
            data.value = data.value.filterNot { it.id == id }
            pref.edit { p ->
                for (key in listOf("on","off")) {
                    val k = stringSetPreferencesKey(key)
                    p[k] = p[k].orEmpty().filterNot { it == id || it.startsWith("$id/") }.toSet()
                }
            }
        }
    }
}

fun List<Source>.rulesFor(pkg: String, options: Options): List<Rule> {
    if (!options.active || !options.enabled("app/$pkg")) return emptyList()
    val out = mutableListOf<Rule>()
    val ordered = if (size < 2) this else sortedBy { if (it.local) 0 else if (it.id == BUILTIN) 2 else 1 }
    for (scope in listOf(pkg,ALL)) for (s in ordered) {
        if (!options.enabled(s.id) || !options.enabled(s.id + "/" + pkg)) continue
        for (g in s.byApp[scope].orEmpty()) {
            if (pkg in g.excludedApps || !options.enabled(g.id,g.enabled)) continue
            g.rules.filterTo(out) { options.enabled(it.id,it.enabled) }
        }
    }
    return out
}

/** Main-thread cache of rule definitions only. Window nodes and screen positions never enter it. */
class ActiveRules {
    private var sources: List<Source>? = null
    private var options: Options? = null
    private var pkg = ""
    private var compiled: List<Rule> = emptyList()

    fun forApp(app: String, files: List<Source>, prefs: Options): List<Rule> {
        if (app != pkg || files !== sources || prefs !== options) {
            compiled = files.rulesFor(app,prefs)
            pkg=app
            sources=files
            options=prefs
        }
        return compiled
    }

    fun clear() {
        compiled=emptyList()
        options=null
        sources=null
    }
}
