package com.hurleywong.skipgram

import android.app.ActivityManager
import android.content.*
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hurleywong.skipgram.ui.*

class MainActivity : ComponentActivity() {
    val model by viewModels<AppModel>()
    private val importer = registerForActivityResult(OpenDocument()) { uri -> uri?.let(model::importFile) }
    private val exporter = registerForActivityResult(CreateDocument("*/*")) { uri ->
        if (uri == null) model.exporting = null else model.export(uri)
    }
    private val permission = registerForActivityResult(RequestPermission()) { granted ->
        model.flag("notice",granted)
        if (!granted) model.message("需允许通知才能显示今日次数")
    }
    fun importFile() = importer.launch(arrayOf("*/*"))
    fun exportFile(text: String) {
        model.exporting = text
        exporter.launch("SkipGram-rules.json5")
    }
    fun notice(on: Boolean) {
        if (on && Build.VERSION.SDK_INT >= 33) permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        else model.flag("notice",on)
    }
    fun system(action: String, link: String? = null) {
        runCatching { startActivity(Intent(action,link?.let(Uri::parse))) }
            .onFailure { model.message("无法打开该页面，请从系统设置进入") }
    }
    fun appInfo() = system(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,"package:$packageName")
    fun access() = system(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    fun battery() = system(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    fun checkUpdate() { model.message("当前版本 v" + BuildConfig.VERSION_NAME) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            val options by model.repo.options.collectAsStateWithLifecycle()
            val night = when (options.theme) {
                "夜间蓝" -> true
                "日间" -> false
                else -> isSystemInDarkTheme()
            }
            LaunchedEffect(options.hidden) {
                getSystemService(ActivityManager::class.java).appTasks.firstOrNull()
                    ?.setExcludeFromRecents(options.hidden)
            }
            LaunchedEffect(Unit) {
                model.messages.collect { Toast.makeText(this@MainActivity,it,Toast.LENGTH_LONG).show() }
            }
            TelegramTheme(night) { Shell(this,model,options) }
        }
    }
}
