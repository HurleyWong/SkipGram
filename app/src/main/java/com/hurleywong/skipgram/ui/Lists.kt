package com.hurleywong.skipgram.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hurleywong.skipgram.*
import com.hurleywong.skipgram.data.*
import com.hurleywong.skipgram.engine.*
import java.time.*
import java.time.format.DateTimeFormatter


@Composable fun SourceList(vm: AppModel, sources: List<Source>, o: Options) {
    val busy by vm.repo.busy.collectAsStateWithLifecycle()
    val query = vm.query
    val visible = remember(query,sources) { sources.filter { s ->
        s.name.contains(query,true) || s.groups.any { it.name.contains(query,true) ||
            it.pkg.contains(query,true) || it.appName.contains(query,true) }
    } }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=88.dp)) {
        listOf("内置规则","自定义规则","远程订阅").forEachIndexed { i, title ->
            val entries = visible.filter { when(i) { 0 -> it.id==BUILTIN; 1 -> it.local; else -> it.url.isNotBlank() } }
            item { Group(title) {} }
            items(entries,key={it.id}) { s ->
                val ignored = if (s.skipped>0) " · 忽略 "+s.skipped+" 条" else ""
                Box(Modifier.animateItem()) {
                    Cell(listOf(icons.AutoAwesome,icons.Code,icons.Cloud)[i],listOf(Sky,Purple,Green)[i],
                        s.name,s.count.toString()+" 条规则"+ignored,checked=o.enabled(s.id),
                        selected=vm.selected==s.id,onToggle={ vm.toggle(s.id,it) }) {
                        vm.select(s.id)
                        vm.sourceQuery=query.takeUnless { s.name.contains(it,true) }.orEmpty()
                    }
                }
                Line()
            }
            item {
                if (i == 1) Cell(icons.Add,Sky,"新建自定义规则") { vm.edit() }
                if (i == 2) {
                    Cell(icons.Link,Sky,"添加订阅链接") { vm.url=""; vm.popup=Popup.SUBSCRIBE }
                    if (entries.isNotEmpty()) {
                        Line()
                        Cell(icons.Sync,Green,if (busy) "正在刷新…" else "刷新全部订阅") { vm.refresh() }
                    }
                }
                Foot(listOf("包含通用关键词及微信、哔哩哔哩等应用的基础规则。",
                    "可使用表单、JSON5 编辑器，或通过右下角加号导入文件。",
                    "仅添加可信来源。订阅可以控制点击目标，刷新失败会保留上次的有效版本。")[i])
            }
        }
    }
}

@Composable fun SourceDetail(host: MainActivity, vm: AppModel, s: Source, o: Options) {
    val q = vm.sourceQuery
    val filtered = remember(s,q) { s.groups.filter { g -> g.name.contains(q,true) ||
        g.appName.contains(q,true) || g.pkg.contains(q,true) ||
        g.rules.any { it.name.contains(q,true) } }.groupBy { it.pkg }.toList() }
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
            Column(Modifier.fillMaxWidth().background(tg.card).animateContentSize(spring(.9f,480f))) {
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
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=32.dp)) {
        item {
            Cell(icons.FilterList,Sky,apps.find { it.pkg==vm.filter }?.app ?: "全部应用",value="筛选") { vm.popup=Popup.FILTER }
            Spacer(Modifier.height(10.dp))
        }
        if (logs.isEmpty()) item {
            Empty(icons.History,"暂无记录","点击成功后会在这里显示应用、规则和时间。")
        }
        items(logs,key={it.id}) { e ->
            Column(Modifier.animateItem()) {
                Cell(icons.FastForward,if (e.method=="节点点击") Green else Sky,e.app,e.ruleName,
                    stamp(e.time,"MM/dd HH:mm"),selected=vm.log?.id==e.id) { vm.log=e }
                Line()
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
