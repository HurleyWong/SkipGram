package com.hurleywong.skipgram.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.*
import androidx.window.layout.*

/** Coordinates here are window-relative, before system insets. Keep overlays inside their pane. */
@Composable fun Adaptive(activity: Activity, master: @Composable (Boolean) -> Unit, detail: @Composable () -> Unit) {
    val info by remember(activity) { WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity) }
        .collectAsStateWithLifecycle(null)
    BoxWithConstraints(Modifier.fillMaxSize().background(tg.page)) {
        val size = WindowSizeClass.BREAKPOINTS_V1.computeWindowSizeClass(maxWidth.value, maxHeight.value)
        val wide = size.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
        val density = LocalDensity.current
        val fold = info?.displayFeatures?.filterIsInstance<FoldingFeature>()?.firstOrNull()
        val vertical = fold?.bounds?.takeIf { fold.orientation == FoldingFeature.Orientation.VERTICAL &&
            it.left > 0 && it.right < constraints.maxWidth }
        val horizontal = fold?.bounds?.takeIf { fold.orientation == FoldingFeature.Orientation.HORIZONTAL &&
            it.top > 0 && it.bottom < constraints.maxHeight }
        val safeTop = if (horizontal != null && horizontal.top < constraints.maxHeight - horizontal.bottom)
            with(density) { horizontal.bottom.toDp() } else 0.dp
        val safeBottom = if (horizontal != null && safeTop == 0.dp)
            maxHeight - with(density) { horizontal.top.toDp() } else 0.dp
        val left = if (vertical != null) with(density) { vertical.left.toDp() } else maxWidth * .38f
        val gap = with(density) { (vertical?.width() ?: 0).toDp() }.coerceAtLeast(1.dp)
        val single = if (!wide && vertical != null) {
            if (vertical.left > constraints.maxWidth - vertical.right) Modifier.width(left)
            else Modifier.padding(start = left + gap)
        } else Modifier
        Row(Modifier.padding(top = safeTop, bottom = safeBottom).then(single).fillMaxSize()) {
            Box(if (wide) Modifier.width(left).fillMaxHeight() else Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalNarrow provides (if (wide) left < 350.dp else this@BoxWithConstraints.maxWidth < 350.dp)) {
                    master(wide)
                }
            }
            if (wide) {
                Spacer(Modifier.width(gap).fillMaxHeight().background(tg.line))
                Box(Modifier.weight(1f).fillMaxHeight()) { detail() }
            }
        }
    }
}
