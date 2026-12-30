package com.hurleywong.skipgram.data

import android.app.Application
import android.content.Context
import android.util.AtomicFile
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import com.google.gson.JsonObject
import com.google.gson.JsonParser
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
@Dao interface Events {
    @Insert suspend fun add(row: Event)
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
    override fun onCreate() {
        super.onCreate()
        store.start()
    }
}
val Context.store: Store get() = (applicationContext as SkipApp).store

private val Context.prefs by preferencesDataStore("options")

data class Options(
    val active: Boolean = true, val notice: Boolean = false, val hidden: Boolean = false,
    val auto: Boolean = true, val theme: String = "跟随系统",
    val off: Set<String> = emptySet(), val on: Set<String> = emptySet()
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
            it[stringSetPreferencesKey("on")].orEmpty())
    }.stateIn(scope, SharingStarted.Eagerly, Options(active = false))
    val events = Room.databaseBuilder(context, History::class.java, "history.db").build().events()
    val day = flow {
        while (true) { emit(LocalDate.now()); delay(30_000) }
    }.distinctUntilChanged().stateIn(scope, SharingStarted.WhileSubscribed(5000), LocalDate.now())
    val today = day.flatMapLatest { events.count(it.millis()) }
    val week = day.flatMapLatest { events.days(it.minusDays(6).millis()) }
    private val dir = File(context.filesDir, "rules")
    private val guard = Mutex()
    private val data = MutableStateFlow<List<Source>>(emptyList())
    val sources = data.asStateFlow()
    private val loaded = CompletableDeferred<Unit>()
    val connected = MutableStateFlow(false)
    val busy = MutableStateFlow(false)

    fun start() {
        scope.launch {
            try {
                dir.mkdirs()
                val builtin = context.assets.open("default_rules.json").bufferedReader().use { it.readText() }
                val files = dir.listFiles().orEmpty().map { it.name.removeSuffix(".bak") }
                    .filter { it.endsWith(".json") }.distinct().sorted()
                data.value = listOf(RuleParser.parse(BUILTIN,builtin)) + files.mapNotNull { name ->
                    runCatching {
                        val content = AtomicFile(File(dir,name)).readFully().toString(Charsets.UTF_8)
                        val o = JsonParser.parseString(content).asJsonObject
                        RuleParser.parse(name.removeSuffix(".json"),o["raw"].asString,
                            o["url"].asString,o["time"].asLong)
                    }.getOrNull()
                }
            } finally { loaded.complete(Unit) }
        }
    }

    suspend fun ready() = loaded.await()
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
            val item = RuleParser.parse(id,raw,url,System.currentTimeMillis())
            val file = AtomicFile(File(dir,"$id.json"))
            val body = JsonObject().apply {
                addProperty("raw",raw); addProperty("url",url); addProperty("time",item.modified)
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
    for (scope in listOf(pkg,ALL)) for (s in sortedBy { if (it.local) 0 else if (it.id == BUILTIN) 2 else 1 }) {
        if (!options.enabled(s.id) || !options.enabled(s.id + "/" + pkg)) continue
        for (g in s.byApp[scope].orEmpty()) {
            if (!options.enabled(g.id,g.enabled)) continue
            out.addAll(g.rules.filter { options.enabled(it.id,it.enabled) })
        }
    }
    return out
}
