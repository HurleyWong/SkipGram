package com.hurleywong.skipgram

import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import com.hurleywong.skipgram.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            TelegramTheme(isSystemInDarkTheme()) {
                Adaptive(this, { Group("SkipGram") { Foot("自动跳过") } }, { Group("跳过统计") {} })
            }
        }
    }
}
