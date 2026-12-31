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

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import com.hurleywong.skipgram.R
import androidx.compose.ui.window.Popup as ComposePopup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.runtime.saveable.rememberSaveableStateHolder

private val dateTime by lazy { DateTimeFormatter.ofPattern("MM月dd日 HH:mm") }
private val logTime by lazy { DateTimeFormatter.ofPattern("MM/dd HH:mm") }
fun stamp(time: Long, pattern: String = "") = Instant.ofEpochMilli(time)
    .atZone(ZoneId.systemDefault()).format(when(pattern) {
        "" -> dateTime
        "MM/dd HH:mm" -> logTime
        else -> DateTimeFormatter.ofPattern(pattern)
    })

@Composable fun BarButton(icon: Glyph, label: String, click: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick=click),Alignment.Center) {
        Icon(icon,label,Modifier.size(22.dp),tg.ink)
    }
}

@Composable fun Bar(title: String, back: (() -> Unit)? = null, vm: AppModel? = null, host: MainActivity? = null) {
    var menu by remember { mutableStateOf(false) }
    val search = vm != null && (vm.page == Page.RULES || vm.page == Page.LOGS)
    val home = vm?.page == Page.HOME
    val small = LocalNarrow.current
    val open = search && vm!!.searching
    Row(Modifier.fillMaxWidth().background(tg.page).statusBarsPadding().height(64.dp)
        .padding(start=6.dp,end=9.dp),verticalAlignment=Alignment.CenterVertically) {
        if (back != null || open) BarButton(icons.Back,"返回") {
            if (open) vm!!.back() else back?.invoke()
        } else {
            Spacer(Modifier.width(12.dp))
            if (home) {
                val context = LocalContext.current
                val logo = remember(context) { requireNotNull(context.getDrawable(R.drawable.ic_skipgram)) }
                Canvas(Modifier.size(if (small) 29.dp else 32.dp)) {
                    logo.setBounds(0,0,size.width.toInt(),size.height.toInt())
                    drawIntoCanvas { logo.draw(it.nativeCanvas) }
                }
                Spacer(Modifier.width(10.dp))
            }
        }
        Box(Modifier.weight(1f)) {
            @Composable fun barTitle() = Label(title,if (small || back!=null) 19 else 23,tg.ink,FontWeight.Bold,lines=1)
            if (!search) barTitle()
            else androidx.compose.animation.AnimatedVisibility(!open,exit=fadeOut(),enter=fadeIn()) { barTitle() }
            if (search) androidx.compose.animation.AnimatedVisibility(open,enter=expandHorizontally(spring(.9f)) + fadeIn(),
                exit=shrinkHorizontally()+fadeOut()) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                BasicTextField(vm.query,{ vm.query=it },Modifier.fillMaxWidth().focusRequester(focus),
                    singleLine=true,cursorBrush=SolidColor(tg.link),
                    textStyle=TextStyle(color=tg.ink,fontSize=17.sp),
                    decorationBox={ inner ->
                        if (vm.query.isBlank()) Label("搜索应用或规则",16,tg.sub)
                        inner()
                    })
            }
        }
        if (vm != null && host != null) {
            if (home && !small) {
                val night = tg.night
                BarButton(if (tg.night) icons.LightMode else icons.DarkMode,"切换日间与夜间模式") {
                    vm.task { vm.repo.theme(if (night) "日间" else "夜间蓝") }
                }
            }
            if (search) BarButton(if (open) icons.Close else icons.Search, if(open) "清空搜索" else "搜索") {
                if (open && vm.query.isNotBlank()) vm.query="" else vm.searching=!open
            }
            if (vm.page==Page.LOGS && !open) BarButton(icons.FilterList,"按应用筛选") { vm.popup=Popup.FILTER }
            if (vm.page==Page.RULES && !open && !small) BarButton(icons.Sync,"刷新订阅") { vm.refresh() }
            if (!open) Box {
                BarButton(icons.MoreVert,"更多") { menu=true }
                if (menu) ComposePopup(Alignment.TopEnd, onDismissRequest={ menu=false },
                    properties=PopupProperties(focusable=true)) {
                    Column(Modifier.shadow(8.dp,RoundedCornerShape(14.dp)).background(tg.card).width(176.dp)
                        .padding(vertical=5.dp)) {
                        @Composable fun item(icon: Glyph, label: String, action: () -> Unit) {
                            Row(Modifier.fillMaxWidth().clickable { menu=false; action() }.height(48.dp)
                                .padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                                Icon(icon,null,Modifier.size(22.dp),tg.sub)
                                Spacer(Modifier.width(15.dp))
                                Label(label)
                            }
                        }
                        item(icons.Add,"新建规则") { vm.edit() }
                        item(icons.Sync,"刷新订阅") { vm.refresh() }
                        item(icons.Palette,"切换主题") { vm.popup=Popup.THEME }
                        item(icons.SystemUpdate,"检查更新") { host.checkUpdate() }
                    }
                }
            }
        }
    }
}

@Composable private fun Tabs(vm: AppModel) {
    val items = remember { listOf(icons.Home,icons.Layers,icons.History,icons.Settings) }
    val labels = remember { listOf("首页","规则","记录","设置") }
    Column(Modifier.background(tg.card).navigationBarsPadding()) {
        Line(0)
        Row(Modifier.fillMaxWidth().height(66.dp).padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically) {
            Page.entries.forEachIndexed { i,page ->
                if (i==2) AddButton { vm.popup=Popup.ADD }
                val active = vm.page == page
                val color by animateColorAsState(if (active) tg.link else tg.sub,label="tab")
                val scale by animateFloatAsState(if (active) 1.08f else 1f,spring(.55f),label="tab icon")
                Column(Modifier.weight(1f).fillMaxHeight().selectable(active,role=Role.Tab) { vm.go(page) },
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    Icon(items[i],null,
                        Modifier.size(23.dp).graphicsLayer { scaleX=scale; scaleY=scale },color)
                    Label(labels[i],11,color,if(active) FontWeight.Bold else FontWeight.Medium,Modifier.padding(top=3.dp))
                }
            }
        }
    }
}

@Composable fun Shell(host: MainActivity, vm: AppModel, o: Options) {
    val sources by vm.repo.sources.collectAsStateWithLifecycle()
    val source = if (vm.selected.isEmpty()) null else sources.find { it.id == vm.selected }
    val holder = rememberSaveableStateHolder()
    val inDetail = vm.selected.isNotEmpty() || vm.log != null
    BackHandler(vm.page != Page.HOME || inDetail || vm.popup != Popup.NONE || vm.searching) { vm.back() }
    @Composable fun secondary() {
        val title = when (vm.page) {
            Page.HOME -> "数据概览"
            Page.RULES -> source?.name ?: "规则详情"
            Page.LOGS -> "记录详情"
            Page.SETTINGS -> if (vm.selected=="apps") "应用白名单" else "后台运行指南"
        }
        Column(Modifier.fillMaxSize()) {
            Bar(title,if (inDetail) vm::back else null)
            Box(Modifier.fillMaxSize().navigationBarsPadding(),contentAlignment=Alignment.TopCenter) {
                Box(Modifier.widthIn(max=680.dp).fillMaxSize()) {
                    when (vm.page) {
                        Page.HOME -> Statistics(vm)
                        Page.RULES -> if (source != null) SourceDetail(host,vm,source,o)
                            else Empty(icons.Layers,"选择左侧规则","查看适用应用与分组，单独调整每一条规则。")
                        Page.LOGS -> LogDetail(vm,o)
                        Page.SETTINGS -> if (vm.selected=="apps") Whitelist(vm,o) else Guide(host)
                    }
                }
            }
        }
    }
    Adaptive(host, master={ wide ->
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            if (!wide && inDetail) secondary()
            else Column(Modifier.fillMaxSize()) {
                Bar(vm.page.title,vm=vm,host=host)
                Box(Modifier.weight(1f)) {
                    holder.SaveableStateProvider(vm.page.name) {
                        when (vm.page) {
                            Page.HOME -> Home(host,vm,o,wide)
                            Page.RULES -> SourceList(host,vm,sources,o)
                            Page.LOGS -> Logs(vm)
                            Page.SETTINGS -> SettingsList(host,vm,o)
                        }
                    }
                }
                Tabs(vm)
            }
            if (wide && vm.popup != Popup.NONE) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(.42f))
                    .clickable(indication=null,interactionSource=remember { MutableInteractionSource() }) { vm.dismiss() })
            }
            if (!wide) Sheets(host,vm,source,o,false)
        }
    }, detail={
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            secondary()
            Sheets(host,vm,source,o,true)
        }
    })
}
