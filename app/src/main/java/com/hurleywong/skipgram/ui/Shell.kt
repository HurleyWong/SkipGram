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

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.ui.window.Popup as ComposePopup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.runtime.saveable.rememberSaveableStateHolder

val icons = Icons.Rounded
fun stamp(time: Long, pattern: String = "MM月dd日 HH:mm") =
    Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(pattern))

@Composable fun BarButton(icon: ImageVector, label: String, click: () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).clickable(onClick=click),Alignment.Center) {
        Icon(icon,label,Modifier.size(24.dp),Color.White)
    }
}

@Composable fun Bar(title: String, back: (() -> Unit)? = null, vm: AppModel? = null, host: MainActivity? = null) {
    var menu by remember { mutableStateOf(false) }
    val search = vm != null && vm.page in listOf(Page.RULES, Page.LOGS)
    val open = search && vm!!.searching
    Row(Modifier.fillMaxWidth().background(tg.bar).statusBarsPadding().height(56.dp)
        .padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically) {
        if (back != null || open) BarButton(Icons.AutoMirrored.Rounded.ArrowBack,"返回") {
            if (open) vm!!.back() else back?.invoke()
        } else Spacer(Modifier.width(13.dp))
        Box(Modifier.weight(1f)) {
            androidx.compose.animation.AnimatedVisibility(!open,exit=fadeOut(),enter=fadeIn()) {
                Label(title,20,Color.White,FontWeight.SemiBold,lines=1)
            }
            androidx.compose.animation.AnimatedVisibility(open,enter=expandHorizontally(spring(.9f)) + fadeIn(),
                exit=shrinkHorizontally()+fadeOut()) {
                if (vm != null) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    BasicTextField(vm.query,{ vm.query=it },Modifier.fillMaxWidth().focusRequester(focus),
                        singleLine=true,cursorBrush=SolidColor(Color.White),
                        textStyle=TextStyle(color=Color.White,fontSize=18.sp),
                        decorationBox={ inner ->
                            if (vm.query.isBlank()) Label("搜索",18,Color.White.copy(.65f))
                            inner()
                        })
                }
            }
        }
        if (vm != null && host != null) {
            if (search) BarButton(if (open) icons.Close else icons.Search, if(open) "清空搜索" else "搜索") {
                if (open && vm.query.isNotBlank()) vm.query="" else vm.searching=!open
            }
            if (!open) Box {
                BarButton(icons.MoreVert,"更多") { menu=true }
                if (menu) ComposePopup(Alignment.TopEnd, onDismissRequest={ menu=false },
                    properties=PopupProperties(focusable=true)) {
                    Column(Modifier.shadow(8.dp,RoundedCornerShape(14.dp)).background(tg.card).width(176.dp)
                        .padding(vertical=5.dp)) {
                        @Composable fun item(icon: ImageVector, label: String, action: () -> Unit) {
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
    Column(Modifier.background(tg.card).navigationBarsPadding()) {
        Line(0)
        Row(Modifier.fillMaxWidth().height(62.dp)) {
            Page.entries.forEachIndexed { i,page ->
                val active = vm.page == page
                val color by animateColorAsState(if (active) tg.link else tg.sub,label="tab")
                val scale by animateFloatAsState(if (active) 1.08f else 1f,spring(.55f),label="tab icon")
                Column(Modifier.weight(1f).fillMaxHeight().clickable { vm.go(page) },
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    Icon(listOf(icons.Home,icons.Layers,icons.History,icons.Settings)[i],null,
                        Modifier.size(24.dp).scale(scale),color)
                    Label(listOf("首页","规则","记录","设置")[i],11,color,FontWeight.Medium)
                }
            }
        }
    }
}

@Composable fun Shell(host: MainActivity, vm: AppModel, o: Options) {
    val sources by vm.repo.sources.collectAsStateWithLifecycle()
    val source = sources.find { it.id == vm.selected }
    val holder = rememberSaveableStateHolder()
    val inDetail = vm.selected.isNotEmpty() || vm.log != null
    BackHandler(vm.page != Page.HOME || inDetail || vm.popup != Popup.NONE || vm.searching) { vm.back() }
    @Composable fun secondary() {
        val title = when (vm.page) {
            Page.HOME -> "跳过统计"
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
                            Page.RULES -> SourceList(vm,sources,o)
                            Page.LOGS -> Logs(vm)
                            Page.SETTINGS -> SettingsList(host,vm,o)
                        }
                    }
                    if (vm.page == Page.RULES || vm.page == Page.HOME) Box(Modifier.align(Alignment.BottomEnd)) {
                        RoundButton(icons.Add,"添加规则或订阅") { vm.popup=Popup.ADD }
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
