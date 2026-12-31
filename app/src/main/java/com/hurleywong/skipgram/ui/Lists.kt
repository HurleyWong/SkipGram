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


private fun GroupSpec.includes(q: String) = name.contains(q,true) || appName.contains(q,true) ||
    pkg.contains(q,true) || rules.any { it.name.contains(q,true) }

@Composable fun SourceList(host: MainActivity,vm: AppModel, sources: List<Source>, o: Options) {
    val busy by vm.repo.busy.collectAsStateWithLifecycle()
    val q=vm.query.trim()
    val results by produceState(sources,q,sources) {
        value = if (q.isBlank()) sources else {
            delay(150)
            withContext(Dispatchers.Default) {
                sources.filter { it.name.contains(q,true) || it.groups.any { group -> group.includes(q) } }
            }
        }
    }
    val buckets=remember(results) { results.groupBy { if (it.id==BUILTIN) 0 else if(it.local) 1 else 2 } }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp,0.dp,16.dp,72.dp)) {
        if (q.isNotBlank() && results.isEmpty()) item { Empty(icons.Search,"未找到规则","换一个规则名、应用名或包名试试。") }
        listOf("内置规则","自定义规则","远程订阅").forEachIndexed { i,title ->
            val entries=buckets[i].orEmpty()
            if (q.isNotBlank() && entries.isEmpty()) return@forEachIndexed
            item { Heading(title) }
            items(entries,key={it.id}) { s ->
                val ignored = if (s.skipped>0) " · 忽略 "+s.skipped+" 条" else ""
                Panel(Modifier.animateItem().padding(bottom=6.dp)) {
                    Cell(when(i){0->icons.AutoAwesome;1->icons.Code;else->icons.Cloud},
                        when(i){0->Sky;1->Purple;else->Green},
                        s.name,s.count.toString()+" 条规则"+ignored,checked=o.enabled(s.id),
                        selected=vm.selected==s.id,onToggle={ vm.toggle(s.id,it) }) {
                        vm.select(s.id)
                        vm.sourceQuery=q.takeUnless { s.name.contains(it,true) }.orEmpty()
                    }
                }
            }
            if(q.isBlank()) item {
                when(i) {
                    0 -> Label("可按应用、规则组或单条规则调整。",13,tg.sub,modifier=Modifier.padding(3.dp,2.dp))
                    1 -> Panel {
                        Cell(icons.Edit,Purple,"新建规则","表单或 JSON5 编辑器") { vm.edit() }
                        Line()
                        Cell(icons.FileOpen,Gold,"导入文件") { host.importFile() }
                    }
                    2 -> Panel {
                        Cell(icons.Link,Sky,"添加订阅","使用 HTTPS 规则文件链接") { vm.url=""; vm.popup=Popup.SUBSCRIBE }
                        if (entries.isNotEmpty()) {
                            Line()
                            Cell(icons.Sync,Green,if (busy) "正在刷新…" else "刷新全部订阅") { vm.refresh() }
                        }
                    }
                }
                if (i==2) Label("只添加可信来源。订阅规则能在匹配的页面执行点击。",13,tg.sub,
                    modifier=Modifier.padding(3.dp,9.dp))
            }
        }
    }
}

@Composable fun SourceDetail(host: MainActivity, vm: AppModel, s: Source, o: Options) {
    val q = vm.sourceQuery
    val filtered by produceState(s.appEntries,s,q) {
        value=if (q.isBlank()) s.appEntries else {
            delay(150)
            withContext(Dispatchers.Default) {
                s.groups.filter { it.includes(q) }.groupBy { it.pkg }.toList()
            }
        }
    }
    var expanded by rememberSaveable(s.id) { mutableStateOf<String?>(if (s.byApp.size==1) s.byApp.keys.first() else null) }
    var groupId by rememberSaveable(s.id) { mutableStateOf("") }
    val busy by vm.repo.busy.collectAsStateWithLifecycle()
    val state = rememberLazyListState()
    LaunchedEffect(s.id,q) { state.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(),state=state,contentPadding=PaddingValues(bottom=50.dp)) {
        item {
            Group {
                Cell(icons.Layers,Sky,s.name,s.count.toString()+" 条可识别规则 · "+s.groups.size+" 组",
                    checked=o.enabled(s.id),onToggle={ vm.toggle(s.id,it) })
                Line()
                if (s.local) {
                    Cell(icons.Edit,Purple,"编辑规则") { vm.edit(s) }
                    Line()
                } else if (s.url.isNotBlank()) {
                    Cell(icons.Sync,Green,if(busy) "正在刷新…" else "立即刷新","上次更新 "+stamp(s.modified)) { vm.refresh(s) }
                    Line()
                }
                Cell(icons.FileUpload,Sky,"导出 JSON5") { host.exportFile(s.raw) }
                if (s.id!=BUILTIN) { Line(); Cell(icons.DeleteOutline,Coral,"删除"+if (s.local) "规则" else "订阅") { vm.popup=Popup.DELETE } }
            }
            if (s.url.isNotBlank()) androidx.compose.foundation.text.selection.SelectionContainer { Foot(s.url) }
            if (s.skipped>0) Foot("有 "+s.skipped+" 条规则的条件或操作暂不支持，已忽略。")
            Spacer(Modifier.height(10.dp))
            Group("应用与规则组") {
                if (s.groups.size>4) Input(q,"搜索名称、规则或包名") { vm.sourceQuery=it }
            }
        }
        items(filtered,key={it.first}) { (pkg,groups) ->
            val appKey = s.id+"/"+pkg
            val show = expanded == pkg
            Panel(Modifier.padding(horizontal=16.dp,vertical=3.dp).animateContentSize(spring(.9f,480f))) {
                Cell(if (show) icons.ExpandLess else icons.ExpandMore,if(show) Sky else Color(0xFF8FA8BC),
                    groups.first().appName,if (pkg == ALL) "通用规则" else pkg,
                    checked=if(pkg==ALL) null else o.enabled(appKey),
                    onToggle={ vm.toggle(appKey,it) }) { expanded=if(show) null else pkg }
                if (show) groups.forEach { group ->
                    Line()
                    val open = groupId == group.id
                    Column(Modifier.padding(start=15.dp)) {
                        Cell(if(open) icons.ExpandLess else icons.FormatListBulleted,Purple,group.name,
                            group.rules.size.toString()+" 条规则",checked=o.enabled(group.id,group.enabled),
                            onToggle={ vm.toggle(group.id,it) }) { groupId=if(open) "" else group.id }
                        if (open) group.rules.forEach { r ->
                            Line()
                            val selectors = (r.matches+r.any).joinToString("  ") { it.source }
                            Box(Modifier.padding(start=12.dp)) {
                                Cell(icons.TouchApp,Green,r.name,selectors.ifBlank { "正则匹配 · 最多 "+r.maxLength+" 字" },
                                    checked=o.enabled(r.id,r.enabled),onToggle={ vm.toggle(r.id,it) })
                            }
                        }
                    }
                }
                Line()
            }
        }
    }
}

@Composable fun Logs(vm: AppModel) {
    val logs by vm.logs.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val state = rememberLazyListState()
    LaunchedEffect(vm.filter,vm.query) { state.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(),state=state,contentPadding=PaddingValues(16.dp,4.dp,16.dp,32.dp)) {
        item {
            Panel {
                Cell(icons.Apps,Sky,apps.find { it.pkg==vm.filter }?.app ?: "全部应用",
                    value=if (vm.filter.isEmpty()) apps.size.toString()+" 个应用" else "切换") { vm.popup=Popup.FILTER }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (logs.isEmpty()) item {
            Panel { Empty(icons.History,"暂无记录",if(vm.query.isEmpty()) "跳过广告后，可在这里查看和管理触发规则。" else "换一个应用名或规则名试试。") }
        }
        items(logs,key={ it.id }) { e ->
            Panel(Modifier.animateItem().padding(bottom=6.dp)) {
                Cell(icons.FastForward,if (e.method=="节点点击") Green else Sky,e.app,e.ruleName,
                    stamp(e.time,"MM/dd HH:mm"),selected=vm.log?.id==e.id) { vm.log=e }
            }
        }
        if (logs.size==vm.limit) item { TextAction("加载更多") { vm.limit+=100 } }
    }
}

@Composable fun LogDetail(vm: AppModel,o: Options) {
    val e=vm.log
    if (e==null) { Empty(icons.History,"选择一条记录","在这里查看点击方式或停用误触规则。"); return }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Group("触发详情") {
            Cell(icons.Apps,Sky,e.app,e.pkg) { vm.log=null; vm.filter=e.pkg }
            Line()
            Cell(icons.Schedule,Gold,stamp(e.time,"yyyy-MM-dd HH:mm:ss"),e.method)
            Line()
            Cell(icons.Layers,Purple,e.ruleName,"停用将影响这条规则的所有匹配",
                checked=o.enabled(e.ruleId),onToggle={ vm.toggle(e.ruleId,it) })
        }
        Foot("若发生误触，可以关闭上方规则，也可以将此应用加入白名单。")
        Group {
            Cell(icons.Shield,Green,"加入应用白名单",checked=!o.enabled("app/"+e.pkg),
                onToggle={ vm.toggle("app/"+e.pkg,!it) })
        }
    }
}
