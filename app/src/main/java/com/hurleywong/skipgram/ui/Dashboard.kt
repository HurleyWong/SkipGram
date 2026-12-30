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

import androidx.compose.ui.res.painterResource
import com.hurleywong.skipgram.R

@Composable fun Empty(icon: ImageVector, title: String, detail: String) {
    Column(Modifier.fillMaxWidth().padding(24.dp,48.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Box(Modifier.size(80.dp).background(tg.accent.copy(.12f),CircleShape),Alignment.Center) {
            Icon(icon,null,Modifier.size(40.dp),tg.accent)
        }
        Spacer(Modifier.height(15.dp))
        Label(title,18,tg.ink,FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Label(detail,14,tg.sub)
    }
}

@Composable private fun Metrics(vm: AppModel) {
    val today by vm.today.collectAsStateWithLifecycle()
    val total by vm.total.collectAsStateWithLifecycle()
    val week by vm.week.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth().background(tg.card).clickable { vm.go(Page.LOGS) }.padding(vertical=19.dp),
        verticalAlignment=Alignment.CenterVertically) {
        listOf("今日跳过" to today,"近 7 天" to week.sumOf { it.total },"累计跳过" to total)
            .forEachIndexed { i,(name,count) ->
                if (i>0) Spacer(Modifier.height(34.dp).width(1.dp).background(tg.line))
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                    Label(count.toString(),26,if (i==0) tg.link else tg.ink,FontWeight.SemiBold,lines=1)
                    Label(name,12,tg.sub,lines=1)
                }
            }
    }
}

@Composable fun Home(host: MainActivity, vm: AppModel, o: Options, wide: Boolean) {
    val connected by vm.repo.connected.collectAsStateWithLifecycle()
    val sources by vm.repo.sources.collectAsStateWithLifecycle()
    val on = connected && o.active
    val state = if (on) "自动跳过已开启" else if (connected) "自动跳过已暂停" else "开启自动跳过"
    val theme = tg
    fun change() { if (connected) vm.flag("active",!on) else vm.popup=Popup.HELP }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=88.dp)) {
        item {
            Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(tg.bar,
                if (tg.night) Color(0xFF2A4C69) else Color(0xFF5899C4)))).clickable { change() }) {
                Canvas(Modifier.matchParentSize()) {
                    val center = androidx.compose.ui.geometry.Offset(size.width*.5f,size.height*.32f)
                    for (i in 1..3) drawCircle(Color.White.copy(.075f),(34+i*12).dp.toPx(),center)
                    for (i in 0..13) {
                        val angle = i*Math.PI/7
                        val r = (83 + i%3*13).dp.toPx()
                        drawCircle(Color.White.copy(.3f), (if (i%3==0) 2.4f else 1.4f).dp.toPx(),
                            center + androidx.compose.ui.geometry.Offset(kotlin.math.cos(angle).toFloat()*r,
                                kotlin.math.sin(angle).toFloat()*r*.46f))
                    }
                }
                Column(Modifier.fillMaxWidth().padding(top=19.dp,bottom=20.dp),
                    horizontalAlignment=Alignment.CenterHorizontally) {
                    Box {
                        Image(painterResource(R.drawable.ic_skipgram),null,Modifier.size(76.dp).shadow(4.dp,CircleShape))
                        Box(Modifier.size(23.dp).align(Alignment.BottomEnd)
                            .background(if(on) Green else Gold,CircleShape).border(2.dp,theme.bar,CircleShape),Alignment.Center) {
                            Icon(if (on) icons.Check else icons.Pause,null,Modifier.size(15.dp),Color.White)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Label(state,20,Color.White,FontWeight.SemiBold)
                    Label(if (!connected) "点击前往无障碍设置" else if(on) "正在本机匹配广告按钮" else "点击恢复规则匹配",
                        13,Color.White.copy(.83f))
                }
            }
            Metrics(vm)
        }
        item {
            Spacer(Modifier.height(10.dp))
            Group("服务") {
                Cell(icons.FlashOn,Green,"自动跳过",checked=on,onToggle={ change() })
                Line()
                Cell(icons.Notifications,Sky,"常驻通知",checked=o.notice,onToggle=host::notice)
            }
            Foot("仅在本机识别和点击。可在记录中停用误触的规则。")
        }
        item {
            Group("快速访问") {
                Cell(icons.Layers,Purple,"规则与订阅",value=sources.sumOf { it.count }.toString()+" 条") { vm.go(Page.RULES) }
                Line()
                Cell(icons.History,Gold,"跳过记录") { vm.go(Page.LOGS) }
                Line()
                Cell(icons.Shield,Green,"后台运行指南") { vm.go(Page.SETTINGS,"guide") }
            }
        }
        if (!wide) item { Spacer(Modifier.height(10.dp)); Chart(vm) }
    }
}

@Composable fun Chart(vm: AppModel) {
    val data by vm.week.collectAsStateWithLifecycle()
    val day by vm.repo.day.collectAsStateWithLifecycle()
    val dates = (6 downTo 0).map { day.minusDays(it.toLong()) }
    val max = (data.maxOfOrNull { it.total } ?: 1).coerceAtLeast(1)
    Group("最近 7 天") {
        Row(Modifier.fillMaxWidth().padding(16.dp,14.dp), verticalAlignment=Alignment.Bottom) {
            dates.forEach { date ->
                val n = data.find { it.day == date.toString() }?.total ?: 0
                val h by animateDpAsState((4f+90f*n/max).dp,spring(.76f),label="次数")
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                    Label(n.toString(),12,tg.sub)
                    Box(Modifier.padding(vertical=6.dp).width(19.dp).height(h)
                        .background(tg.accent.copy(if (date == day) 1f else .34f),CircleShape))
                    Label(if (date == day) "今天" else date.format(DateTimeFormatter.ofPattern("MM/dd")),
                        11,if (date==day) tg.link else tg.sub)
                }
            }
        }
    }
}

@Composable fun Statistics(vm: AppModel) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize()) {
        item { Chart(vm); Spacer(Modifier.height(12.dp)) }
        item { Group("按应用统计") {} }
        if (apps.isEmpty()) item {
            Empty(icons.Insights,"还没有跳过记录","首次成功点击后，这里会显示各应用的跳过次数。")
        }
        items(apps,key={it.pkg}) { app ->
            Cell(icons.Apps,Sky,app.app,value=app.total.toString()+" 次") { vm.go(Page.LOGS); vm.filter=app.pkg }
            Line()
        }
    }
}

@Composable fun SettingsList(host: MainActivity, vm: AppModel, o: Options) {
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=24.dp)) {
        item {
            Group("服务设置") {
                Cell(icons.AccessibilityNew,Sky,"无障碍设置") { host.access() }
                Line()
                Cell(icons.Notifications,Gold,"常驻通知",checked=o.notice,onToggle=host::notice)
                Line()
                Cell(icons.VisibilityOff,Purple,"隐藏最近任务",checked=o.hidden,onToggle={ vm.flag("hidden",it) })
                Line()
                Cell(icons.BatteryChargingFull,Green,"后台运行指南",selected=vm.selected=="guide") { vm.select("guide") }
            }
            Foot("隐藏后，可从桌面或常驻通知重新打开 SkipGram。")
        }
        item {
            Group("规则与隐私") {
                Cell(icons.Security,Green,"应用白名单",selected=vm.selected=="apps") { vm.select("apps") }
                Line()
                Cell(icons.Sync,Sky,"自动更新订阅","每天联网时刷新",checked=o.auto,onToggle={ vm.flag("auto",it) })
                Line()
                Cell(icons.DeleteOutline,Coral,"清空跳过记录") { vm.popup=Popup.CLEAR }
            }
            Foot("白名单中的应用会停用所有规则，包括通用关键词。")
        }
        item {
            Group("外观与版本") {
                Cell(icons.Palette,Purple,"外观",value=o.theme) { vm.popup=Popup.THEME }
                Line()
                Cell(icons.SystemUpdate,Sky,"检查更新",value="v"+BuildConfig.VERSION_NAME) { host.checkUpdate() }
                Line()
                Cell(icons.Code,Color(0xFF607E98),"项目源码","HurleyWong / SkipGram") {
                    host.system(android.content.Intent.ACTION_VIEW,"https://github.com/HurleyWong/SkipGram")
                }
            }
            Foot("SkipGram  ·  v"+BuildConfig.VERSION_NAME)
        }
    }
}

@Composable fun Guide(host: MainActivity) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Group("保持后台运行") {
            Cell(icons.AccessibilityNew,Sky,"开启无障碍服务","下载的应用 → SkipGram") { host.access() }
        }
        Foot("授权后可读取当前界面元素并代你点击匹配的广告按钮。如系统限制侧载应用，请确认安装来源可信后，在应用信息中查看受限设置。")
        Group {
            Cell(icons.RocketLaunch,Purple,"允许自启动","打开应用信息") { host.appInfo() }
        }
        Foot("在 ColorOS 的应用管理或自启动管理中允许 SkipGram 自启动和后台活动。不同版本菜单位置可能不同。")
        Group {
            Cell(icons.BatteryChargingFull,Green,"电池优化","打开系统电池优化列表") { host.battery() }
        }
        Foot("在全部应用中找到 SkipGram，按需选择不优化。系统仍可能回收后台进程。")
    }
}

@Composable fun Whitelist(vm: AppModel, o: Options) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    val sources by vm.repo.sources.collectAsStateWithLifecycle()
    val packages = remember(apps,sources,o.off) {
        val known = sources.flatMap { it.groups }.filter { it.pkg!=ALL }.associate { it.pkg to it.appName }
        (o.off.filter { it.startsWith("app/") }.associate { it.removePrefix("app/") to it.removePrefix("app/") }
            + known + apps.associate { it.pkg to it.app }).toList().sortedByDescending { !o.enabled("app/"+it.first) }
    }
    var q by rememberSaveable { mutableStateOf("") }
    LazyColumn {
        item {
            Group {
                Cell(icons.Add,Sky,"按包名添加") { vm.popup=Popup.EXCLUDE }
                Input(q,"搜索应用或包名") { q=it }
            }
            Foot("开启开关后，跳过引擎将忽略该应用。")
        }
        items(packages.filter { it.first.contains(q,true) || it.second.contains(q,true) },key={it.first}) { (pkg,name) ->
            Cell(icons.Shield,Green,name,pkg,checked=!o.enabled("app/$pkg"),onToggle={ vm.toggle("app/$pkg",!it) })
            Line()
        }
    }
}
