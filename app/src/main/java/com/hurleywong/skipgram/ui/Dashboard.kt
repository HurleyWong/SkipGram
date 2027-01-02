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
import java.time.*
import java.time.format.DateTimeFormatter

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable fun Empty(icon: Glyph, title: String, detail: String) {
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

/** Geometric shield, orbit and fast-forward mark. Rebuild drawing geometry only on resize. */
@Composable private fun ServiceArt(running: Boolean, modifier: Modifier) {
    Box(modifier.drawWithCache {
        val unit=size.minDimension/160f
        val center=Offset(80f,80f)
        val silhouette=Path().apply {
            moveTo(80f,26f); cubicTo(92f,36f,114f,42f,125f,44f)
            lineTo(125f,76f); cubicTo(125f,103f,104f,123f,80f,135f)
            cubicTo(56f,123f,35f,103f,35f,76f); lineTo(35f,44f)
            cubicTo(46f,42f,68f,36f,80f,26f); close()
        }
        val check=Path().apply { moveTo(61f,80f); lineTo(75f,94f); lineTo(101f,65f) }
        val mark=Path().apply {
            moveTo(59f,61f); quadraticTo(59f,58f,62f,60f); lineTo(90f,78f)
            quadraticTo(93f,80f,90f,82f); lineTo(62f,100f); quadraticTo(59f,102f,59f,99f)
            lineTo(59f,85f); lineTo(76f,80f); lineTo(59f,75f); close()
        }
        val glaze=Brush.linearGradient(listOf(Color.White.copy(.49f),Color.White.copy(.07f)),
            Offset(36f,28f),Offset(105f,135f))
        val halo=Brush.radialGradient(listOf(Color(0x6674EAFF),Color.Transparent),center,106f)
        val points=listOf(Offset(12f,44f),Offset(137f,111f),Offset(144f,28f),Offset(20f,124f))
        onDrawBehind {
            scale(unit,unit,Offset.Zero) {
                drawCircle(halo,106f,center)
                for (r in 64..141 step 22) drawCircle(Color.White.copy(.14f),r.toFloat(),center,style=Stroke(.85f))
                rotate(-28f,center) { drawOval(Color.White.copy(.4f),Offset(-18f,49f),Size(196f,62f),style=Stroke(1f)) }
                points.forEachIndexed { i,p ->
                    drawCircle(Color.White.copy(.27f),if(i%2==0) 5f else 3f,p)
                    drawCircle(Color.White,if(i%2==0) 2.4f else 1.4f,p)
                }
                drawPath(silhouette,Color(0xFF4676F2))
                drawPath(silhouette,glaze)
                drawPath(silhouette,Color.White.copy(.86f),style=Stroke(2.2f,join=StrokeJoin.Round))
                scale(.84f,.84f,center) {
                    drawPath(silhouette,Color.White.copy(.42f),style=Stroke(1.3f))
                }
                if (running) drawPath(check,Color.White,style=Stroke(8f,cap=StrokeCap.Round,join=StrokeJoin.Round))
                else {
                    drawPath(mark,Color.White)
                    drawLine(Color.White,Offset(99f,63f),Offset(99f,97f),7f,StrokeCap.Round)
                }
            }
        }
    })
}

@Composable private fun ServicePanel(vm: AppModel,o: Options) {
    val connected by vm.repo.connected.collectAsStateWithLifecycle()
    val running=connected && o.active
    val narrow=LocalNarrow.current
    val title=when { running->"自动跳过已开启"; connected->"自动跳过已暂停"; else->"开启自动跳过" }
    val detail=when { running->"正在本机识别广告按钮"; connected->"已暂停识别和点击"; else->"授权无障碍服务后即可使用" }
    val action=when { running->"暂停服务"; connected->"恢复服务"; else->"去开启" }
    fun change() { if (connected) vm.flag("active",!running) else vm.popup=Popup.HELP }
    val night=tg.night
    val brush=remember(night) { Brush.linearGradient(if(night)
        listOf(Color(0xFF183E99),Color(0xFF3F65DD)) else listOf(Color(0xFF2556D9),Color(0xFF4375F4),Color(0xFF6094FF))) }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(brush)
        .clickable(role=Role.Button,onClickLabel=action) { change() }) {
        ServiceArt(running,Modifier.align(Alignment.CenterEnd).fillMaxWidth(if (narrow) .32f else .41f).wrapContentWidth(Alignment.End).widthIn(max=170.dp)
            .aspectRatio(1f))
        Column(Modifier.padding(horizontal=if(narrow) 15.dp else 20.dp,vertical=17.dp)
            .fillMaxWidth(if(narrow) .72f else .66f)) {
            Label(title,if (narrow) 18 else 21,Color.White,FontWeight.Bold)
            Label(detail,if(narrow) 12 else 13,Color.White.copy(.89f),modifier=Modifier.padding(top=4.dp))
            Row(Modifier.padding(top=17.dp).clip(RoundedCornerShape(11.dp)).background(Color.White)
                .padding(start=14.dp,end=11.dp,top=8.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically) {
                Label(action,14,Color(0xFF2555CC),FontWeight.SemiBold)
                Spacer(Modifier.width(5.dp))
                Icon(if(running) icons.Pause else icons.Next,null,Modifier.size(15.dp),Color(0xFF2555CC))
            }
        }
    }
}

@Composable fun Home(host: MainActivity,vm: AppModel,o: Options,wide: Boolean) {
    val sources by vm.repo.sources.collectAsStateWithLifecycle()
    val count = remember(sources) { sources.sumOf { it.count } }
    val apps = remember(o.off) { o.off.count { it.startsWith("app/") } }
    // This dashboard has at most four fixed sections. Only variable-length screens need
    // subcomposition, item providers and prefetching from LazyColumn.
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(start=16.dp,end=16.dp,top=4.dp,bottom=24.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        ServicePanel(vm,o)
        if (!wide) Summary(vm)
        Panel {
            Cell(icons.Layers,Sky,"规则与订阅",value=if (sources.isEmpty()) "…" else "$count 条规则") { vm.go(Page.RULES) }
            Line()
            Cell(icons.History,Purple,"跳过记录") { vm.go(Page.LOGS) }
            Line()
            Cell(icons.Shield,Green,"应用白名单",value=if(apps>0) "$apps 个应用" else "") { vm.go(Page.SETTINGS,"apps") }
        }
        Panel {
            Cell(icons.Notifications,Gold,"常驻通知",checked=o.notice,onToggle=host::notice)
            Line()
            Cell(icons.RocketLaunch,Sky,"后台运行指南") { vm.go(Page.SETTINGS,"guide") }
        }
    }
}

@Composable private fun Summary(vm: AppModel) {
    val total by vm.total.collectAsStateWithLifecycle()
    val data by vm.trend.collectAsStateWithLifecycle()
    val range = vm.range
    val series = data?.takeIf { it.counts.size == range }
    Panel {
        Row(Modifier.fillMaxWidth().padding(start=16.dp,top=12.dp,end=12.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Label("跳过统计",17,tg.ink,FontWeight.SemiBold,Modifier.weight(1f))
            Row(Modifier.clip(SmallShape).background(tg.soft).padding(3.dp)) {
                for (n in listOf(7,30)) {
                    val active = n==range
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(if(active) tg.card else Color.Transparent)
                        .selectable(active,role=Role.Tab) { vm.range=n }.padding(horizontal=11.dp,vertical=6.dp)) {
                        Label("$n 天",12,if(active) tg.link else tg.sub,FontWeight.SemiBold)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().clickable { vm.go(Page.LOGS) }.padding(horizontal=16.dp,vertical=14.dp)) {
            @Composable fun RowScope.metric(name:String,count:Int?,highlight:Boolean=false) {
                Column(Modifier.weight(1f)) {
                    Label(name,13,tg.sub)
                    Label(count?.toString() ?: "–",if((count ?: 0)>99999) 19 else 26,if(highlight) tg.link else tg.ink,
                        FontWeight.Bold,Modifier.padding(top=2.dp),lines=1)
                }
            }
            metric("今日跳过",data?.counts?.lastOrNull(),true)
            metric("近 $range 天",series?.counts?.sum())
            metric("累计跳过",total)
        }
        if (series != null) Trend(series.labels,series.counts)
        else {
            // Reserve the exact graph height, without briefly showing a false zero.
            val axis = with(LocalDensity.current) { 15.4.sp.toDp() }
            Box(Modifier.padding(horizontal=16.dp).height(103.dp + axis).fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().height(82.dp).background(tg.soft,SmallShape))
            }
        }
    }
}

@Composable private fun Trend(labels: List<String>,counts: List<Int>) {
    val peak=counts.maxOrNull() ?: 0
    val theme=tg
    val indices=if (labels.size==7) listOf(0,1,2,3,4,5,6) else listOf(0,5,10,15,20,25,29)
    var selected by remember(labels) { mutableIntStateOf(-1) }
    val current=selected.takeIf { it in counts.indices }
    val info=remember(labels,counts) { labels.zip(counts).joinToString { it.first+" "+it.second+" 次" } }
    Column(Modifier.padding(start=16.dp,end=16.dp,bottom=16.dp)) {
        Box(Modifier.fillMaxWidth().height(82.dp).semantics { contentDescription=info }
            .pointerInput(counts) {
                detectTapGestures { pos ->
                    val i=(pos.x/size.width*counts.size).toInt().coerceIn(counts.indices)
                    selected=if (i==selected) -1 else i
                }
            }) {
            Canvas(Modifier.matchParentSize()) {
                val gap=size.width/counts.size
                val w=gap*.52f
                for (j in 0..3) {
                    val y=(size.height-3.dp.toPx())*j/3
                    drawLine(theme.line,Offset(0f,y),Offset(size.width,y),.8.dp.toPx())
                }
                counts.forEachIndexed { i,n ->
                    val h=if (n==0) 3.dp.toPx() else ((size.height-8.dp.toPx())*n/peak).coerceAtLeast(6.dp.toPx())
                    val c=when {
                        i==current -> theme.link
                        n==0 -> if (i==counts.lastIndex) theme.accent else theme.muted.copy(.3f)
                        i==counts.lastIndex -> theme.accent
                        else -> theme.accent.copy(.5f)
                    }
                    drawRoundRect(c,Offset((i+.5f)*gap-w*.5f,size.height-h-1.dp.toPx()),
                        Size(w,h),CornerRadius(5.dp.toPx()))
                }
            }
            if (current!=null || peak==0) {
                Box(Modifier.align(Alignment.Center).clip(SmallShape)
                    .background(if(current!=null) tg.ink else tg.card)
                    .padding(horizontal=10.dp,vertical=5.dp)) {
                    Label(if (current==null) "暂无跳过记录" else labels[current]+" · "+counts[current]+" 次",
                        12,if (current==null) tg.sub else tg.card)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top=5.dp)) {
            indices.forEach { i ->
                Box(Modifier.weight(1f),Alignment.Center) {
                    Label(if(i==counts.lastIndex) "今天" else labels[i],11,
                        if(i==counts.lastIndex) tg.link else tg.sub,lines=1)
                }
            }
        }
    }
}

@Composable fun Statistics(vm: AppModel) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp,4.dp,16.dp,24.dp)) {
        item { Summary(vm); Heading("按应用统计") }
        if (apps.isEmpty()) item {
            Panel { Empty(icons.Insights,"还没有跳过记录","首次跳过后，可在此按应用查看统计。") }
        }
        items(apps,key={it.pkg}) { app ->
            Panel(Modifier.padding(bottom=7.dp)) {
                Cell(icons.Apps,Sky,app.app,value=app.total.toString()+" 次") { vm.go(Page.LOGS); vm.filter=app.pkg }
            }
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
            val status by vm.repo.doubanStatus.collectAsStateWithLifecycle()
            Group("豆瓣开屏诊断") {
                if (android.os.Build.VERSION.SDK_INT >= 34) {
                    Cell(icons.VisibilityOff,Sky,"豆瓣本机识图","仅在开屏规则未命中时启用",
                        checked=o.doubanVision,onToggle={ vm.flag("doubanVision",it) })
                    Foot("开启后截取豆瓣开屏窗口，在本机查找右上方白色“跳过”并点击。图像不保存、不上传。识别可能有误，可随时关闭。")
                } else Foot("本机识图需要 Android 14 或更高版本。")
                Line()
                Foot(status)
            }
            Foot("只在内存中显示最近一次检测结果。点击已发送不代表广告已经关闭。")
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
    val off = o.off
    val packages by produceState<List<Pair<String,String>>>(emptyList(),apps,sources,off) {
        value = withContext(Dispatchers.Default) {
            val names = linkedMapOf<String,String>()
            for (id in off) if (id.startsWith("app/")) {
                val pkg = id.removePrefix("app/")
                names[pkg] = pkg
            }
            for (source in sources) for ((pkg,groups) in source.appEntries) {
                if (pkg != ALL) names[pkg] = groups.first().appName
            }
            for (app in apps) names[app.pkg] = app.app
            names.toList()
        }
    }
    var q by rememberSaveable { mutableStateOf("") }
    val visible by produceState(packages,packages,q) {
        val query=q.trim()
        value = if (query.isEmpty()) packages else {
            delay(150)
            withContext(Dispatchers.Default) {
                packages.filter { it.first.contains(query,true) || it.second.contains(query,true) }
            }
        }
    }
    LazyColumn {
        item {
            Group {
                Cell(icons.Add,Sky,"按包名添加") { vm.popup=Popup.EXCLUDE }
                Input(q,"搜索应用或包名") { q=it }
            }
            Foot("开启开关后，跳过引擎将忽略该应用。")
        }
        items(visible,key={it.first}) { (pkg,name) ->
            Cell(icons.Shield,Green,name,pkg,checked=!o.enabled("app/$pkg"),onToggle={ vm.toggle("app/$pkg",!it) })
            Line()
        }
    }
}
