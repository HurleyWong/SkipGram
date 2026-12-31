package com.hurleywong.skipgram.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.*

/** A 24-unit line grid. Parse each used icon once, including on scrolling lists. */
@Immutable
class Glyph(private val data: String) {
    val path by lazy(LazyThreadSafetyMode.NONE) { PathParser().parsePathString(data).toPath() }
}
private val stroke = Stroke(1.85f, cap=StrokeCap.Round, join=StrokeJoin.Round)

@Composable fun Icon(icon: Glyph, label: String?, modifier: Modifier, color: Color) {
    val desc = if (label == null) Modifier else Modifier.semantics { contentDescription=label }
    Canvas(modifier.then(desc)) {
        scale(size.width/24f,size.height/24f,Offset.Zero) { drawPath(icon.path,color,style=stroke) }
    }
}

object icons {
    val Back = Glyph("M20 12H4M11 5L4 12L11 19")
    val Next = Glyph("M9 5L16 12L9 19")
    val ExpandLess = Glyph("M5 15L12 8L19 15")
    val ExpandMore = Glyph("M5 9L12 16L19 9")
    val Add = Glyph("M5 12H19M12 5V19")
    val Check = Glyph("M4 12L9 17L20 6")
    val Close = Glyph("M5 5L19 19M19 5L5 19")
    val Pause = Glyph("M8 5V19M16 5V19")
    val MoreVert = Glyph("M4 11.45v1.1M12 11.45v1.1M20 11.45v1.1")
    val Home = Glyph("M3 10L10.6 3.6Q12 2.5 13.4 3.6L21 10V18Q21 21 18 21H15V15Q15 14 14 14H10Q9 14 9 15V21H6Q3 21 3 18Z")
    val Layers = Glyph("M2 7.5L12 2.5L22 7.5L12 12.5ZM2 12L12 17L22 12M2 16.5L12 21.5L22 16.5")
    val History = Glyph("M3 5V10H8M3.4 9.6A9 9 0 1 1 4.2 16.5M12 7V12L15.5 14")
    val Schedule = Glyph("M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12M12 7V12L15 14")
    val Settings = Glyph("M10 2.5H14L15 5L17 6L19.5 5.7L21.5 9.2L19.7 11V13L21.5 14.8L19.5 18.3L17 18L15 19L14 21.5H10L9 19L7 18L4.5 18.3L2.5 14.8L4.3 13V11L2.5 9.2L4.5 5.7L7 6L9 5ZM15.3 12A3.3 3.3 0 1 1 8.7 12A3.3 3.3 0 1 1 15.3 12")
    val Search = Glyph("M17.5 10.5A7 7 0 1 1 3.5 10.5A7 7 0 1 1 17.5 10.5M15.5 15.5L21 21")
    val Notifications = Glyph("M5.5 11Q5.5 4 12 4Q18.5 4 18.5 11V13L21 17H3L5.5 13ZM10 20Q12 22.4 14 20M12 4V2")
    val Shield = Glyph("M12 2L20 5V11Q20 18 12 22Q4 18 4 11V5ZM8.5 11.5L11 14L15.8 9")
    val Security = Glyph("M12 2L20 5V11Q20 18 12 22Q4 18 4 11V5ZM12 9V14")
    val FlashOn = Glyph("M14 2L3 14H11L10 22L21 10H13Z")
    val FastForward = Glyph("M4 5L13 12L4 19ZM18 5V19")
    val Insights = Glyph("M4 19V13M12 19V5M20 19V9")
    val Calendar = Glyph("M6 5H18Q21 5 21 8V18Q21 21 18 21H6Q3 21 3 18V8Q3 5 6 5ZM8 3V7M16 3V7M3 10H21M7 14H9M14 14H16")
    val AutoAwesome = Glyph("M10 3Q11 11 18 12Q11 13 10 21Q9 13 2 12Q9 11 10 3ZM19 2V8M16 5H22")
    val Sync = Glyph("M21 4V10H15M20.5 9A9 9 0 0 0 4 8M3 20V14H9M3.5 15A9 9 0 0 0 20 16")
    val Cloud = Glyph("M7 19C1 19 1 11 6 10C8 2 19 4 19 11C24 13 22 19 18 19Z")
    val Link = Glyph("M9 13L15 7M10 7L13 4A5 5 0 0 1 20 11L17 14M14 17L11 20A5 5 0 0 1 4 13L7 10")
    val Code = Glyph("M7 6L2 12L7 18M17 6L22 12L17 18M14 4L10 20")
    val Edit = Glyph("M4 15L16 3Q17 2 18 3L21 6Q22 7 21 8L9 20L3 21ZM14 5L19 10M14 20H21")
    val DeleteOutline = Glyph("M3 6H21M9 6V3H15V6M5 6L6 19Q6 21 8 21H16Q18 21 18 19L19 6M10 10V17M14 10V17")
    val Apps = Glyph("M3 3H10V10H3ZM14 3H21V10H14ZM3 14H10V21H3ZM14 14H21V21H14Z")
    val FileOpen = Glyph("M2 18V6Q2 4 4 4H9L12 7H19Q21 7 21 10M2 19L5 11H22L19 20H3Z")
    val FileUpload = Glyph("M12 16V3M7 8L12 3L17 8M4 15V19Q4 21 6 21H18Q20 21 20 19V15")
    val FilterList = Glyph("M3 5H21M6 12H18M10 19H14")
    val FormatListBulleted = Glyph("M8 5H21M8 12H21M8 19H21M3 5H3.5M3 12H3.5M3 19H3.5")
    val SystemUpdate = Glyph("M12 3V16M7 11L12 16L17 11M3 16V19Q3 21 5 21H19Q21 21 21 19V16")
    val TouchApp = Glyph("M8 13V6A2 2 0 0 1 12 6V12L18 13Q20 13 20 16L19 21H9L4 15Q3 12 5 12L8 14M4 8Q3 2 10 2Q16 2 16 8")
    val RocketLaunch = Glyph("M7 13Q10 3 21 3Q21 14 11 17ZM8 9H5L2 13H7M15 16V19L11 22V17M6 17L3 20M15 9L15.5 8.5")
    val DarkMode = Glyph("M20.5 14A9 9 0 1 1 10 3.5A8 8 0 0 0 20.5 14Z")
    val LightMode = Glyph("M17 12A5 5 0 1 1 7 12A5 5 0 1 1 17 12M12 2V4M2 12H4M12 20V22M20 12H22M5 5L6 6M18 18L19 19M5 19L6 18M18 6L19 5")
    val BrightnessAuto = Glyph("M3 12A9 9 0 1 1 21 12A9 9 0 1 1 3 12M12 3V21")
    val Palette = Glyph("M12 3C24 3 24 16 17 15C13 14 12 16 14 19Q15 22 10 21C0 19 0 4 12 3ZM7 12V12.5M10 8V8.5M15 8V8.5")
    val AccessibilityNew = Glyph("M14 4A2 2 0 1 1 10 4A2 2 0 1 1 14 4M3 8L12 10L21 8M12 10V14L8 22M12 14L16 22")
    val BatteryChargingFull = Glyph("M9 6H4Q2 6 2 8V16Q2 18 4 18H8M14 6H17Q19 6 19 8V16Q19 18 17 18H13M22 10V14M12 7L8 13H13L10 17")
    val VisibilityOff = Glyph("M3 3L21 21M5.5 6.5L2 12Q9 22 17 17M10 5Q17 4 22 12L19 15M9 10Q8 15 14 15")
}
