package com.hurleywong.skipgram.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hurleywong.skipgram.*
import com.hurleywong.skipgram.data.*
import com.hurleywong.skipgram.engine.*
import kotlinx.coroutines.*
import java.time.*
import java.time.format.DateTimeFormatter


@Composable fun Sheets(host: MainActivity,vm: AppModel,s: Source?,o: Options,wide: Boolean) {
    val popup = vm.popup
    val open = popup != Popup.NONE
    val scrim = remember { MutableTransitionState(false) }.apply { targetState=open }
    val panel = remember { MutableTransitionState(false) }.apply { targetState=open }
    if (!open && panel.isIdle && scrim.isIdle) return
    val update by vm.updater.state.collectAsStateWithLifecycle()
    var last by remember { mutableStateOf(popup) }
    SideEffect { if (open) last=popup }
    AnimatedVisibility(scrim,enter=fadeIn(),exit=fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(.42f)).clickable(
            indication=null,interactionSource=remember { MutableInteractionSource() }) { vm.dismiss() })
    }
    Box(Modifier.fillMaxSize().imePadding().systemBarsPadding(),
        contentAlignment=if(wide) Alignment.Center else Alignment.BottomCenter) {
        val enter = if (wide) scaleIn(spring(.78f),initialScale=.93f) else slideInVertically(spring(.87f,420f)) { it }
        AnimatedVisibility(panel,enter=enter+fadeIn(),exit=fadeOut()) {
            val kind = if (open) popup else last
            val corners = if (wide) RoundedCornerShape(22.dp) else RoundedCornerShape(topStart=22.dp,topEnd=22.dp)
            Column(Modifier.padding(horizontal=if(wide) 16.dp else 0.dp,vertical=if(wide) 12.dp else 0.dp)
                .widthIn(max=560.dp).fillMaxWidth().clip(corners).background(tg.card)
                .clickable(indication=null,interactionSource=remember { MutableInteractionSource() }) {}) {
                if (!wide) Box(Modifier.align(Alignment.CenterHorizontally).padding(top=9.dp)
                    .size(36.dp,4.dp).background(tg.sub.copy(.35f),CircleShape))
                val title = when (kind) {
                    Popup.ADD -> "添加规则"
                    Popup.EDIT -> if (vm.draft.id==null) "新建自定义规则" else "编辑规则"
                    Popup.SUBSCRIBE -> "添加远程订阅"
                    Popup.DELETE -> "删除规则来源？"
                    Popup.CLEAR -> "清空跳过记录？"
                    Popup.HELP -> "开启无障碍服务"
                    Popup.THEME -> "选择外观"
                    Popup.FILTER -> "按应用查看"
                    Popup.UPDATE -> "发现新版本 "+update.release?.tag.orEmpty()
                    Popup.EXCLUDE -> "添加到白名单"
                    else -> ""
                }
                Label(title,20,tg.ink,FontWeight.SemiBold,Modifier.padding(18.dp,15.dp,18.dp,9.dp))
                var pkg by rememberSaveable { mutableStateOf("") }
                val scroll = rememberScrollState()
                if (kind==Popup.FILTER) {
                    val apps by vm.apps.collectAsStateWithLifecycle()
                    LazyColumn(Modifier.weight(1f,fill=false)) {
                        item { Cell(icons.Apps,Sky,"全部应用") { vm.filter=""; vm.dismiss() } }
                        items(apps,key={ it.pkg }) { app ->
                            Cell(icons.History,Green,app.app,app.pkg,app.total.toString()) { vm.filter=app.pkg; vm.dismiss() }
                        }
                    }
                } else Column(Modifier.weight(1f,fill=false).verticalScroll(scroll)) {
                    when (kind) {
                        Popup.ADD -> {
                            Cell(icons.Edit,Purple,"新建自定义规则","表单或 JSON5 代码") { vm.edit() }
                            Cell(icons.Link,Sky,"添加订阅","从 HTTPS 地址获取规则") { vm.url=""; vm.popup=Popup.SUBSCRIBE }
                            Cell(icons.FileOpen,Green,"导入规则文件","支持 JSON 和 JSON5") { vm.dismiss(); host.importFile() }
                        }
                        Popup.EDIT -> Editor(vm)
                        Popup.SUBSCRIBE -> {
                            Input(vm.url,"HTTPS 规则文件地址") { vm.url=it }
                            TextAction("填入 AIsouler 示例地址") { vm.url=EXAMPLE }
                            Foot("此示例源已停止维护。请确认来源可信，订阅中的规则可对应用界面执行点击。")
                        }
                        Popup.DELETE -> Foot("将移除当前来源及其全部规则，已保存的记录不受影响。")
                        Popup.CLEAR -> Foot("全部历史记录和跳过统计都会被删除，无法撤销。")
                        Popup.HELP -> {
                            Label("SkipGram 需要读取当前界面中的按钮、文字和位置，以匹配规则并代你点击。",15,
                                modifier=Modifier.padding(horizontal=18.dp,vertical=6.dp))
                            Foot("界面内容不上传。仅在本机记录应用、触发规则、方式和时间。可随时在系统设置中关闭。")
                            Foot("在「已下载的应用」中选择 SkipGram，然后开启服务。")
                        }
                        Popup.THEME -> listOf("跟随系统","日间","夜间蓝").forEachIndexed { i,t ->
                            Cell(listOf(icons.BrightnessAuto,icons.LightMode,icons.DarkMode)[i],listOf(Sky,Gold,Purple)[i],
                                t,value=if (t==o.theme) "已选择" else "") { vm.task { vm.repo.theme(t) }; vm.dismiss() }
                        }
                        Popup.UPDATE -> update.release?.let { r ->
                            Label("APK  ·  %.2f MiB".format(r.size/1048576.0),14,tg.link,FontWeight.Medium,
                                Modifier.padding(horizontal=18.dp))
                            Label(r.body.ifBlank { "此版本未提供更新说明。" },15,tg.ink,
                                modifier=Modifier.padding(18.dp,12.dp))
                            update.progress?.let { progress ->
                                val fraction by animateFloatAsState(progress/100f,label="下载")
                                Box(Modifier.padding(horizontal=18.dp).fillMaxWidth().height(5.dp)
                                    .clip(CircleShape).background(tg.line)) {
                                    Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(tg.accent))
                                }
                                Foot(if (progress<100) "正在下载  $progress%" else "正在校验安装包签名…")
                            }
                            update.error?.let { Label(it,14,Coral,modifier=Modifier.padding(horizontal=18.dp)) }
                            if (update.verified!=null) Foot("已验证 APK 的完整性、版本和签名。请在系统安装界面确认更新。")
                        }
                        Popup.EXCLUDE -> Input(pkg,"应用包名，例如 com.example.app") { pkg=it }
                        else -> Unit
                    }
                }
                Row(Modifier.fillMaxWidth().padding(16.dp,12.dp),horizontalArrangement=Arrangement.spacedBy(6.dp,Alignment.End),verticalAlignment=Alignment.CenterVertically) {
                    if (!vm.saving) TextAction("取消") { vm.dismiss() }
                    when (kind) {
                        Popup.UPDATE -> if (update.progress==null) {
                            Primary(if (update.verified!=null) "安装" else if (update.error!=null) "重试" else "下载并安装") {
                                vm.updater.download()
                            }
                        }
                        Popup.EDIT -> Primary(if (vm.saving) "正在保存…" else "保存") { vm.save() }
                        Popup.SUBSCRIBE -> Primary(if (vm.saving) "获取中…" else "添加") { vm.subscribe() }
                        Popup.DELETE -> Primary("删除",Coral) {
                            if (s!=null) vm.task { vm.repo.remove(s.id); vm.go(Page.RULES) }
                        }
                        Popup.CLEAR -> Primary("清空",Coral) { vm.task { vm.repo.events.clear(); vm.go(Page.SETTINGS) } }
                        Popup.HELP -> Primary("前往设置") { vm.dismiss(); host.access() }
                        Popup.EXCLUDE -> Primary("添加") {
                            if (pkg.trim().matches(Regex("[a-zA-Z][a-zA-Z0-9_.]+"))) {
                                vm.toggle("app/"+pkg.trim(),false)
                                vm.dismiss()
                            } else vm.message("请输入正确的应用包名")
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable private fun Editor(vm: AppModel) {
    val d = vm.draft
    Row(Modifier.fillMaxWidth().padding(horizontal=6.dp)) {
        Row(Modifier.padding(horizontal=10.dp,vertical=6.dp).clip(SmallShape).background(tg.soft).padding(4.dp)) {
            listOf("可视化表单","JSON5").forEachIndexed { i,name ->
                val active = (i==0)==(d.code==null)
                Box(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if(active) tg.card else Color.Transparent)
                    .clickable { if(!active) { if(i==0) vm.asForm() else vm.draft=d.copy(code=d.raw()) } }
                    .padding(vertical=10.dp),Alignment.Center) {
                    Label(name,14,if(active) tg.link else tg.sub,FontWeight.SemiBold)
                }
            }
        }
    }
    if (d.code==null) {
        Input(d.name,"规则名称") { vm.draft=d.copy(name=it) }
        Input(d.pkg,"应用包名（留空匹配全部）") { vm.draft=d.copy(pkg=it) }
        Input(d.activity,"Activity 名称（可选）") { vm.draft=d.copy(activity=it) }
        SelectorInput(d.selector) { vm.draft=d.copy(selector=it) }
        Cell(icons.TouchApp,Sky,"使用中心点手势","关闭时优先点击节点",checked=d.center,onToggle={ vm.draft=d.copy(center=it) })
        Foot("例如 [vid=\"skip\"]、[text^=\"跳过\"] 或 [desc=\"关闭广告\"]。建议限定应用范围。")
    } else {
        if (d.code.length <= 65536) {
            Input(d.code,"JSON / JSON5",code=true) { vm.draft=d.copy(code=it) }
        } else {
            PagedCode(d.code) { vm.draft=d.copy(code=it) }
        }
        Foot("支持单条规则、apps 和 globalGroups。不能完整解析的条件将被忽略，整条规则不执行。")
    }
    PreviewPanel(d)
}

@Composable private fun SelectorInput(selector: String, change: (String) -> Unit) {
    val fields = listOf("text^=" to "文字前缀","text=" to "完整文字","vid=" to "控件 ID","desc=" to "内容描述","" to "选择器")
    val initial = fields.indexOfFirst { (field,_) ->
        field.isEmpty() || (selector.startsWith("[$field\"") && selector.endsWith("\"]") &&
            selector.count { it=='"' }==2 && !selector.contains('\\'))
    }
    var index by rememberSaveable { mutableIntStateOf(initial) }
    val field = fields[index].first
    val value = if (field.isEmpty()) selector else selector.removePrefix("[$field\"").removeSuffix("\"]")
        .replace("\\\"","\"").replace("\\\\","\\")
    fun encode(key: String, text: String) = "[$key\"" + text.replace("\\","\\\\").replace("\"","\\\"") + "\"]"
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal=14.dp,vertical=5.dp)) {
        fields.forEachIndexed { i,(key,label) ->
            val active = index==i
            Box(Modifier.padding(end=6.dp).clip(CircleShape)
                .background(if(active) tg.accent.copy(.16f) else tg.page)
                .clickable {
                    if (key.isNotEmpty()) change(encode(key,if (field.isEmpty()) "" else value))
                    index=i
                }.padding(horizontal=12.dp,vertical=9.dp)) {
                Label(label,13,if(active) tg.link else tg.sub,FontWeight.Medium)
            }
        }
    }
    Input(value,fields[index].second) { change(if (field.isEmpty()) it else encode(field,it)) }
}

/** Keep text layout bounded for large, minified subscriptions. Page boundaries never split a surrogate pair. */
@Composable private fun PagedCode(code: String, change: (String) -> Unit) {
    var start by rememberSaveable { mutableIntStateOf(0) }
    fun endOfPage(from: Int): Int {
        var end = (from+8192).coerceAtMost(code.length)
        if (end < code.length && code[end].isLowSurrogate()) end--
        return end
    }
    var end by rememberSaveable(start) { mutableIntStateOf(endOfPage(start)) }
    val safeStart = start.coerceIn(0,code.length)
    val safeEnd = end.coerceIn(safeStart,code.length)
    Row(Modifier.padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically) {
        if (safeStart>0) TextAction("上一段") {
            var prev = (safeStart-8192).coerceAtLeast(0)
            if (code[prev].isLowSurrogate() && prev>0) prev--
            start=prev
        }
        if (safeEnd<code.length) TextAction("下一段") { start=safeEnd }
    }
    key(safeStart) {
        Input(code.substring(safeStart,safeEnd),"JSON5 · $safeStart – $safeEnd / "+code.length,code=true) {
            end=safeStart+it.length
            change(code.replaceRange(safeStart,safeEnd,it))
        }
    }
}

@Composable private fun PreviewPanel(draft: Draft) {
    var open by rememberSaveable { mutableStateOf(false) }
    Line(16)
    Cell(icons.Search,Sky,"单节点试匹配", "只检查当前草稿，不保存、不点击",checked=open,onToggle={ open=it })
    if (!open) return
    var pkg by rememberSaveable { mutableStateOf(draft.pkg.ifBlank { "org.demo.fixture" }) }
    var activity by rememberSaveable { mutableStateOf(draft.activity.ifBlank { ".Splash" }) }
    var text by rememberSaveable { mutableStateOf("跳过广告") }
    var desc by rememberSaveable { mutableStateOf("") }
    var vid by rememberSaveable { mutableStateOf("skip") }
    var clickable by rememberSaveable { mutableStateOf(true) }
    Input(pkg,"模拟包名") { pkg=it }
    Input(activity,"模拟 Activity") { activity=it }
    Input(text,"文字 text") { text=it }
    Input(desc,"内容描述 desc") { desc=it }
    Input(vid,"控件 ID（vid 或完整 id）") { vid=it }
    Cell(icons.TouchApp,Sky,"节点可点击",checked=clickable,onToggle={ clickable=it })
    val sample = RuleSample(pkg,activity,text,desc,vid,clickable)
    key(draft,sample) {
        val scope = rememberCoroutineScope()
        var result by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        if (result.isNotEmpty()) Label(result,14,if(result.startsWith("命中")) Green else tg.ink,
            FontWeight.Medium,Modifier.padding(horizontal=18.dp,vertical=8.dp))
        else Foot("模拟进入应用 1 秒时的一个可见 TextView。可把文字改成「跳过此步」复测。层级、其他节点和实际点击效果需另行验证。")
        Box(Modifier.fillMaxWidth().padding(horizontal=14.dp),Alignment.CenterEnd) {
            TextAction(if (busy) "检查中…" else "开始试匹配") {
                if (!busy) {
                    busy=true
                    scope.launch {
                        result = try {
                            withContext(Dispatchers.Default) { sample.check(draft.raw()) }
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { "检查失败 · " + e.message.orEmpty().take(100) }
                        finally { busy=false }
                    }
                }
            }
        }
    }
}
