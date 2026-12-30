package com.hurleywong.skipgram.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

val Sky = Color(0xFF2AABEE)
val Green = Color(0xFF38BB82)
val Coral = Color(0xFFE66866)
val Purple = Color(0xFF9374E5)
val Gold = Color(0xFFF2A047)
@Immutable
data class Palette(val night: Boolean) {
    val page = if (night) Color(0xFF17212B) else Color(0xFFF0F2F5)
    val card = if (night) Color(0xFF1E2C3A) else Color.White
    val bar = if (night) Color(0xFF213447) else Color(0xFF517DA2)
    val line = if (night) Color(0xFF101921) else Color(0xFFE5E5E5)
    val ink = if (night) Color(0xFFF3F6FA) else Color(0xFF192731)
    val sub = if (night) Color(0xFF9BAEBE) else Color(0xFF8E8E93)
    val accent = if (night) Color(0xFF5288C1) else Sky
    val link = if (night) Color(0xFF79BCF5) else Color(0xFF247FBB)
}
val LocalPalette = staticCompositionLocalOf { Palette(false) }
val tg: Palette @Composable get() = LocalPalette.current

@Composable fun TelegramTheme(night: Boolean, content: @Composable () -> Unit) {
    val colors = remember(night) { Palette(night) }
    CompositionLocalProvider(LocalPalette provides colors, LocalContentColor provides colors.ink) {
        MaterialTheme(colorScheme = (if (night) darkColorScheme() else lightColorScheme())
            .copy(primary = colors.link, surface = colors.card, onSurface = colors.ink,
                background = colors.page, onBackground = colors.ink), content = content)
    }
}

@Composable fun Label(text: String, size: Int = 16, color: Color = tg.ink,
    weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) {
    Text(text, modifier, color, fontSize = size.sp, lineHeight = (size * 1.4).sp,
        fontWeight = weight, maxLines = lines, overflow = TextOverflow.Ellipsis, letterSpacing = 0.sp)
}

@Composable fun Group(title: String = "", content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(tg.card)) {
        if (title.isNotBlank()) Label(title, 14, tg.link, FontWeight.SemiBold,
            Modifier.padding(start = 18.dp, top = 14.dp, bottom = 4.dp))
        content()
    }
}

@Composable fun Foot(text: String) = Label(text, 13, if (tg.night) tg.sub else Color(0xFF717D88),
    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))

@Composable fun Line(left: Int = 64) =
    Box(Modifier.fillMaxWidth().padding(start = left.dp).height(0.7.dp).background(tg.line))

@Composable fun BadgeIcon(icon: ImageVector, color: Color, size: Int = 32) {
    Box(Modifier.size(size.dp).background(color, RoundedCornerShape((size * .28f).dp)), Alignment.Center) {
        Icon(icon, null, Modifier.size((size * .64f).dp), Color.White)
    }
}

@Composable fun TelegramSwitch(on: Boolean) {
    val x by animateFloatAsState(if (on) 1f else 0f, spring(.65f, 520f), label = "switch")
    val track = lerp(if (tg.night) Color(0xFF506475) else Color(0xFFBCC6CD), tg.accent, x.coerceIn(0f,1f))
    Box(Modifier.size(40.dp, 24.dp).clip(CircleShape).background(track).border(1.dp, track, CircleShape)) {
        Box(Modifier.padding(3.dp).offset { IntOffset((16*x).dp.roundToPx(),0) }.size(18.dp).background(Color.White,CircleShape))
    }
}

@Composable fun Cell(icon: ImageVector, color: Color, title: String, detail: String = "",
    value: String = "", checked: Boolean? = null, selected: Boolean = false,
    onToggle: ((Boolean) -> Unit)? = null, click: (() -> Unit)? = null) {
    val action = click ?: if (onToggle != null) ({ onToggle(checked != true) }) else null
    val behavior = when {
        action == null -> Modifier
        checked != null && click == null -> Modifier.semantics {
            role = Role.Switch
            toggleableState = androidx.compose.ui.state.ToggleableState(checked)
        }.clickable(onClick = action)
        else -> Modifier.clickable(onClick = action)
    }
    Row(Modifier.fillMaxWidth().background(if (selected) tg.accent.copy(.11f) else tg.card)
        .then(behavior).heightIn(min = 56.dp).padding(start = 16.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        BadgeIcon(icon, color)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 11.dp)) {
            Label(title, lines = 2)
            if (detail.isNotBlank()) Label(detail, 13, tg.sub, lines = 2)
        }
        if (value.isNotEmpty()) Label(value, 14, tg.link, lines = 1)
        if (checked != null) {
            val separate = if (click != null && onToggle != null) Modifier
                .semantics { contentDescription = title + "开关"; role = Role.Switch
                    toggleableState = androidx.compose.ui.state.ToggleableState(checked) }
                .clickable { onToggle(!checked) }.padding(start = 8.dp, top = 13.dp, bottom = 13.dp)
                else Modifier
            Box(separate) { TelegramSwitch(checked) }
        }
    }
}

@Composable fun TextAction(title: String, color: Color = tg.link, click: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = click)
        .heightIn(min = 48.dp).padding(horizontal = 14.dp), Alignment.Center) {
        Label(title, 15, color, FontWeight.SemiBold)
    }
}

@Composable fun RoundButton(icon: ImageVector, name: String, click: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val down by interaction.collectIsPressedAsState()
    val zoom by animateFloatAsState(if (down) .89f else 1f, spring(.55f), label = "fab")
    Box(Modifier.padding(16.dp).scale(zoom).shadow(5.dp,CircleShape).size(56.dp)
        .background(Sky,CircleShape).clip(CircleShape)
        .clickable(interaction, ripple(), role = Role.Button, onClick = click), Alignment.Center) {
        Icon(icon, name, Modifier.size(29.dp), Color.White)
    }
}

@Composable fun Input(value: String, hint: String, code: Boolean = false, onChange: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 7.dp)) {
        Label(hint, 13, tg.link, FontWeight.Medium)
        BasicTextField(value, onChange, Modifier.fillMaxWidth().heightIn(min = if (code) 172.dp else 42.dp,
            max = if (code) 350.dp else 80.dp).padding(vertical = 9.dp),
            singleLine = !code, cursorBrush = SolidColor(tg.accent),
            textStyle = TextStyle(color = tg.ink, fontSize = if (code) 14.sp else 16.sp,
                fontFamily = if (code) FontFamily.Monospace else FontFamily.Default))
        Line(0)
    }
}
