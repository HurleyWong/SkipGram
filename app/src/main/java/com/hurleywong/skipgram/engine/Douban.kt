package com.hurleywong.skipgram.engine

internal const val DOUBAN = "com.douban.frodo"
internal const val DOUBAN_RULE = "builtin/$DOUBAN/1/0"
internal fun isDoubanSplash(pkg: String, activity: String) = pkg == DOUBAN &&
    (activity == "$DOUBAN.activity.SplashActivity" || activity == "$DOUBAN.splash.SplashActivityHot" ||
        activity == "$DOUBAN.splash.SplashActivity")

// SDKs can draw an ad after the last accessibility event. Only probe during startup.
internal val splashProbes = longArrayOf(450, 950, 1650, 2550, 3700)

internal fun doubanStatus(nodes: List<Node>, partial: Boolean): String? = when {
    partial -> "窗口过大，未完成安全检查"
    nodes.any { it.visible && it.vid == "ad_loading_view" } -> "广告加载中，尚未出现跳过按钮"
    nodes.any { it.visible && it.vid in listOf("sdk_view","ad_view") } ->
        "已发现广告容器，未找到可安全点击的按钮"
    else -> null
}

internal fun hasAdLayer(nodes:List<Node>):Boolean =
    nodes.any { it.visible && (it.vid=="ad_view" || it.vid=="sdk_view") &&
        it.parent?.vid=="ad_parent" && it.width>0 && it.height>0 } &&
    nodes.none { it.visible && it.vid=="ad_loading_view" }
