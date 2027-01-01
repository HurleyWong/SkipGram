package com.hurleywong.skipgram

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.*
import org.json.JSONObject
import com.hurleywong.skipgram.data.*
import com.hurleywong.skipgram.engine.*
import de.marhali.json5.Json5
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*

enum class Page(val title: String) { HOME("SkipGram"), RULES("规则与订阅"), LOGS("跳过记录"), SETTINGS("设置") }
enum class Popup { NONE, ADD, EDIT, SUBSCRIBE, DELETE, CLEAR, HELP, THEME, FILTER, UPDATE, EXCLUDE }

data class Draft(val id: String? = null, val name: String = "", val pkg: String = "",
    val activity: String = "", val selector: String = "[text=\"跳过广告\"]", val center: Boolean = false,
    val code: String? = null) {
    fun raw(): String {
        if (code != null) return code
        val o = JSONObject().apply {
            put("name", name.trim().ifEmpty { "自定义跳过" })
            put("appId",pkg.trim().ifEmpty { ALL })
            if (activity.isNotBlank()) put("activityIds",activity.trim())
            put("matches",selector.trim())
            put("action",if (center) "clickCenter" else "click")
        }
        return o.toString(2)
    }
    fun form(): Draft {
        val o = Json5().parse(raw()).asJson5Object
        require(o.has("matches") && o.keySet().all { it in listOf("name","appId","activityIds","matches","action") }
            && o.entrySet().all { it.value.isJson5Primitive }
            && (o.get("action")?.asString ?: "click") in listOf("click","clickCenter")) { "多条件或规则组请使用代码模式" }
        return Draft(id,o.get("name")?.asString.orEmpty(),o.get("appId")?.asString.orEmpty().removeSuffix("*"),
            o.get("activityIds")?.asString.orEmpty(),o.get("matches").asString,o.get("action")?.asString == "clickCenter")
    }
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class AppModel(app: Application) : AndroidViewModel(app) {
    val repo = app.store
    private val notices = Channel<String>(Channel.BUFFERED)
    val messages = notices.receiveAsFlow()
    fun message(text: String) { notices.trySend(text) }

    val updater = com.hurleywong.skipgram.update.Updater(app,viewModelScope,::message)
    var page by mutableStateOf(Page.HOME)
    var selected by mutableStateOf("")
    var log by mutableStateOf<Event?>(null)
    var popup by mutableStateOf(Popup.NONE)
    var draft by mutableStateOf(Draft())
    var url by mutableStateOf("")
    var sourceQuery by mutableStateOf("")
    var query by mutableStateOf("")
    var searching by mutableStateOf(false)
    var exporting: String? = null
    var saving by mutableStateOf(false)
    var filter by mutableStateOf("")
    var limit by mutableIntStateOf(100)
    var range by mutableIntStateOf(7)
    private val visible = SharingStarted.WhileSubscribed(3500)
    val logs by lazy {
        snapshotFlow { Triple(filter,query.trim(),limit) }
            .debounce { if (it.second.isEmpty()) 0L else 175L }
            .flatMapLatest { (pkg,q,n) ->
                when {
                    q.isNotEmpty() -> repo.events.recent(pkg,q,n)
                    pkg.isNotEmpty() -> repo.events.inApp(pkg,n)
                    else -> repo.events.latest(n)
                }
            }.flowOn(Dispatchers.IO).stateIn(viewModelScope,visible,emptyList())
    }
    val apps by lazy {
        flow { emitAll(repo.events.apps()) }.flowOn(Dispatchers.IO)
            .stateIn(viewModelScope,visible,emptyList())
    }
    val total by lazy {
        flow { emitAll(repo.events.count(0)) }.flowOn(Dispatchers.IO)
            .stateIn(viewModelScope,visible,null)
    }
    val trend by lazy {
        snapshotFlow { range }.flatMapLatest { repo.trend(it) }
            .stateIn(viewModelScope,visible,null)
    }

    fun go(target: Page, id: String = "") {
        page = target
        select(id)
        log = null
        searching = false
        query = ""
        popup = Popup.NONE
        filter = ""
        limit = 100
    }
    fun select(id: String) { selected = id; sourceQuery = "" }
    fun dismiss() {
        if (popup==Popup.EDIT && !saving) draft=Draft()
        if (popup==Popup.UPDATE) updater.cancel()
        if (!saving) popup = Popup.NONE
    }
    fun back() {
        when {
            popup != Popup.NONE -> dismiss()
            searching -> { searching = false; query = "" }
            log != null -> log = null
            selected != "" -> select("")
            filter != "" -> filter = ""
            else -> go(Page.HOME)
        }
    }

    fun task(block: suspend () -> Unit) = viewModelScope.launch {
        try { block() } catch (e: CancellationException) { throw e }
        catch (e: Exception) { message(e.message?.take(130) ?: "操作失败，请重试") }
    }
    fun flag(key: String, value: Boolean) { task { repo.flag(key,value) } }
    fun toggle(key: String, value: Boolean) { task { repo.toggle(key,value) } }
    fun edit(source: Source? = null, raw: String? = null) {
        val content = source?.raw ?: raw
        draft = if (content == null) Draft() else {
            val d = Draft(id=source?.id,code=content)
            if (content.length < 8192 && raw == null) runCatching { d.form() }.getOrDefault(d) else d
        }
        popup = Popup.EDIT
    }
    fun asForm() {
        val current = draft
        task {
            val converted = withContext(Dispatchers.Default) { current.form() }
            if (popup==Popup.EDIT && current===draft) draft=converted
        }
    }
    private fun perform(block: suspend () -> Source) {
        if (saving) return
        saving = true
        task {
            try {
                val item = block()
                draft=Draft()
                go(Page.RULES,item.id)
                message("已保存 " + item.count + " 条规则" + if (item.skipped == 0) "" else "，忽略 " + item.skipped + " 条")
            } finally { saving = false }
        }
    }
    fun save() {
        val d = draft
        perform { repo.save(d.raw(),existing=d.id) }
    }
    fun subscribe() = perform { repo.subscribe(url) }
    fun refresh(s: Source? = null) {
        if (!repo.busy.compareAndSet(false,true)) return
        task {
            try {
                val failures = if (s != null) { repo.subscribe(s.url,s.id); 0 } else repo.refreshAll()
                message(if (failures == 0) "订阅已刷新" else "$failures 个订阅刷新失败，已保留原规则")
            } finally { repo.busy.value = false }
        }
    }
    fun importFile(uri: Uri) { task {
        val body = withContext(Dispatchers.IO) {
            requireNotNull(repo.context.contentResolver.openInputStream(uri)).readRuleFile()
        }
        edit(raw=body)
    } }
    fun export(uri: Uri) { task {
        val text = requireNotNull(exporting)
        withContext(Dispatchers.IO) {
            requireNotNull(repo.context.contentResolver.openOutputStream(uri,"wt")).use { it.write(text.toByteArray()) }
        }
        exporting = null
        message("规则已导出")
    } }
}
