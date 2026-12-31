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
import androidx.lifecycle.*
import androidx.core.content.FileProvider
import androidx.core.view.doOnPreDraw
import kotlinx.coroutines.launch
import java.io.File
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
    fun checkUpdate() = model.updater.check {
        if (model.popup==Popup.NONE) model.popup=Popup.UPDATE
        else model.message("发现新版本，可在设置中重新打开")
    }

    private val unknownSources = registerForActivityResult(StartActivityForResult()) {
        val file = model.updater.waitingForPermission
        model.updater.waitingForPermission = null
        if (file!=null && packageManager.canRequestPackageInstalls()) launchInstaller(file)
        else model.message("未获安装授权，可稍后重试")
    }
    private fun launchInstaller(file: File) {
        runCatching {
            require(file.isFile) { "缓存已清除，请重新下载" }
            if (!packageManager.canRequestPackageInstalls()) {
                model.updater.waitingForPermission=file
                unknownSources.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:$packageName")))
            } else {
                val uri = FileProvider.getUriForFile(this,"$packageName.files",file)
                startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }
        }.onFailure { model.message("无法启动安装程序 · "+it.message.orEmpty()) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                model.updater.installs.collect { launchInstaller(it) }
            }
        }
        // Defer subscription parsing until the interactive shell has drawn. If the
        // accessibility service is already active, the store has started independently.
        val repo = model.repo
        window.decorView.doOnPreDraw { view -> view.post { repo.start() } }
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
            androidx.compose.runtime.SideEffect {
                val bars = androidx.core.view.WindowCompat.getInsetsController(window,window.decorView)
                bars.isAppearanceLightStatusBars = !night
                bars.isAppearanceLightNavigationBars = !night
            }
            SkipTheme(night) { Shell(this,model,options) }
        }
    }
}
