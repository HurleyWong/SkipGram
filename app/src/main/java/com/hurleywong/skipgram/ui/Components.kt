package com.hurleywong.skipgram.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

val Sky = Color(0xFF3769E9)
val Green = Color(0xFF079878)
val Coral = Color(0xFFD64B52)
val Purple = Color(0xFF8255D9)
val Gold = Color(0xFFD68216)
val CardShape = RoundedCornerShape(16.dp)
val SmallShape = RoundedCornerShape(10.dp)

@Immutable
data class Palette(val night: Boolean) {
    val page = if (night) Color(0xFF10151F) else Color(0xFFF4F6FA)
    val card = if (night) Color(0xFF1B2331) else Color.White
    val soft = if (night) Color(0xFF252F40) else Color(0xFFF3F5F9)
    val line = if (night) Color(0xFF303B4D) else Color(0xFFE6EBF2)
    val ink = if (night) Color(0xFFF4F7FF) else Color(0xFF171F31)
    val sub = if (night) Color(0xFFA6B3C8) else Color(0xFF657188)
    val accent = if (night) Color(0xFF719BFF) else Color(0xFF346BEE)
    val link = if (night) Color(0xFF96B6FF) else Color(0xFF295CDA)
    val muted = if (night) Color(0xFF91A1B8) else Color(0xFF7E8AA1)
}
val LocalPalette = staticCompositionLocalOf { Palette(false) }
val tg: Palette @Composable get() = LocalPalette.current

@Composable fun SkipTheme(night: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPalette provides remember(night) { Palette(night) },content=content)
}

@Composable fun Label(text: String, size: Int = 15, color: Color = tg.ink,
    weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) {
    BasicText(text,modifier,style=TextStyle(color=color,fontSize=size.sp,lineHeight=(size*1.4).sp,
        fontWeight=weight,letterSpacing=if (size>=22) (-.55).sp else 0.sp),maxLines=lines,overflow=TextOverflow.Ellipsis)
}

@Composable fun Panel(modifier: Modifier=Modifier,content: @Composable ColumnScope.()->Unit) {
    Column(modifier.fillMaxWidth().clip(CardShape).background(tg.card).border(1.dp,tg.line,CardShape),
        content=content)
}
@Composable fun Heading(title: String) {
    Label(title,15,tg.ink,FontWeight.SemiBold,Modifier.padding(start=3.dp,top=14.dp,bottom=9.dp).semantics { heading() })
}
@Composable fun Group(title: String="",content: @Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal=16.dp)) {
        if (title.isNotEmpty()) Heading(title)
        Panel(content=content)
    }
}
@Composable fun Foot(text: String) = Label(text,13,tg.sub,modifier=Modifier.padding(horizontal=19.dp,vertical=9.dp))
@Composable fun Line(left: Int = 60) = Box(Modifier.fillMaxWidth().padding(start=left.dp)
    .height(0.65.dp).background(tg.line))

@Composable fun BadgeIcon(icon: Glyph, color: Color, size: Int = 34) {
    val ink = if (tg.night) lerp(color,Color.White,.41f) else color
    Box(Modifier.size(size.dp).background(ink.copy(if (tg.night) .14f else .095f),SmallShape),Alignment.Center) {
        Icon(icon,null,Modifier.size((size*.58f).dp),ink)
    }
}

@Composable fun Toggle(on: Boolean) {
    val x by animateFloatAsState(if (on) 1f else 0f,spring(.74f,560f),label="toggle")
    val off = if (tg.night) Color(0xFF46546A) else Color(0xFFCBD3DF)
    val accent = tg.accent
    Box(Modifier.size(42.dp,25.dp).drawBehind {
        drawRoundRect(lerp(off,accent,x.coerceIn(0f,1f)),cornerRadius=androidx.compose.ui.geometry.CornerRadius(size.height/2))
    }) {
        Box(Modifier.padding(3.dp).offset { IntOffset((17*x).dp.roundToPx(),0) }
            .size(19.dp).shadow(1.dp,CircleShape).background(Color.White,CircleShape))
    }
}

@Composable fun Cell(icon: Glyph,color: Color,title: String,detail: String="",
    value: String="",checked: Boolean?=null,selected: Boolean=false,
    onToggle: ((Boolean)->Unit)?=null,click: (()->Unit)?=null) {
    val action = click ?: if (onToggle!=null) ({ onToggle(checked!=true) }) else null
    val behavior = when {
        action==null -> Modifier
        checked!=null && click==null -> Modifier.semantics {
            role=Role.Switch
            toggleableState=androidx.compose.ui.state.ToggleableState(checked)
        }.clickable(onClick=action)
        else -> Modifier.clickable(onClick=action)
    }
    val dense = LocalNarrow.current
    Row(Modifier.fillMaxWidth().background(if (selected) tg.accent.copy(.11f) else Color.Transparent)
        .then(behavior).heightIn(min=if(dense) 54.dp else 58.dp)
        .padding(horizontal=if (dense) 9.dp else 14.dp),verticalAlignment=Alignment.CenterVertically) {
        BadgeIcon(icon,color,if (dense) 29 else 34)
        Column(Modifier.weight(1f).padding(horizontal=if (dense) 8.dp else 12.dp,vertical=11.dp)) {
            Label(title,if (dense) 14 else 15,if(color==Coral && detail.isEmpty()) Coral else tg.ink,FontWeight.Medium,lines=2)
            if (detail.isNotBlank()) Label(detail,12,tg.sub,modifier=Modifier.padding(top=2.dp),lines=2)
        }
        if (value.isNotEmpty()) Label(value,if (dense) 12 else 13,tg.sub,lines=1)
        if (checked!=null) {
            val control = if (click!=null && onToggle!=null) Modifier.semantics {
                contentDescription=title+"开关"; role=Role.Switch
                toggleableState=androidx.compose.ui.state.ToggleableState(checked)
            }.clickable { onToggle(!checked) }.padding(start=6.dp,top=12.dp,bottom=12.dp) else Modifier
            Box(control) { Toggle(checked) }
        } else if (click!=null && !dense && color!=Coral) {
            Icon(icons.Next,null,Modifier.padding(start=5.dp).size(15.dp),tg.muted.copy(.73f))
        }
    }
}

@Composable fun TextAction(title: String,color: Color=tg.link,click: ()->Unit) {
    Box(Modifier.clip(SmallShape).clickable(onClick=click).heightIn(min=48.dp)
        .padding(horizontal=13.dp),Alignment.Center) {
        Label(title,15,color,FontWeight.SemiBold)
    }
}

@Composable fun Primary(title: String, color: Color=Sky, click: ()->Unit) {
    Box(Modifier.heightIn(min=44.dp).clip(RoundedCornerShape(12.dp)).background(color)
        .clickable(role=Role.Button,onClick=click).padding(horizontal=19.dp,vertical=10.dp),Alignment.Center) {
        Label(title,15,Color.White,FontWeight.SemiBold)
    }
}

@Composable fun AddButton(click: ()->Unit) {
    val interaction = remember { MutableInteractionSource() }
    val down by interaction.collectIsPressedAsState()
    val zoom by animateFloatAsState(if(down) .9f else 1f,spring(.6f),label="add")
    Box(Modifier.size(if(LocalNarrow.current) 42.dp else 48.dp).graphicsLayer { scaleX=zoom; scaleY=zoom }
        .shadow(3.dp,CardShape).background(Sky,CardShape).clip(CardShape)
        .clickable(interaction,null,role=Role.Button,onClick=click),Alignment.Center) {
        Icon(icons.Add,"添加规则或订阅",Modifier.size(25.dp),Color.White)
    }
}

@Composable fun Input(value: String,hint: String,code: Boolean=false,onChange:(String)->Unit) {
    val focus = remember { MutableInteractionSource() }
    val active by focus.collectIsFocusedAsState()
    Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=7.dp)) {
        Label(hint,13,if (active) tg.link else tg.sub,FontWeight.Medium)
        BasicTextField(value,onChange,Modifier.padding(top=5.dp).fillMaxWidth()
            .heightIn(min=if(code) 172.dp else 44.dp,max=if(code) 350.dp else 80.dp)
            .background(tg.soft,SmallShape).border(1.dp,if(active) tg.accent else tg.line,SmallShape)
            .padding(horizontal=12.dp,vertical=11.dp).semantics { contentDescription=hint },
            interactionSource=focus,singleLine=!code,cursorBrush=SolidColor(tg.accent),
            textStyle=TextStyle(color=tg.ink,fontSize=if(code) 14.sp else 15.sp,
                fontFamily=if(code) FontFamily.Monospace else FontFamily.Default))
    }
}

val LocalNarrow = staticCompositionLocalOf { false }
