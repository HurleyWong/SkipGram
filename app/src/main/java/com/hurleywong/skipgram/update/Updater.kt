package com.hurleywong.skipgram.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONObject
import com.hurleywong.skipgram.BuildConfig
import com.hurleywong.skipgram.data.Remote
import com.hurleywong.skipgram.data.readRuleFile
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

const val LATEST = "https://api.github.com/repos/HurleyWong/SkipGram/releases/latest"
data class Release(val tag: String, val code: Int, val body: String, val size: Long,
                   val address: String, val sha256: String)
data class UpdateState(val release: Release? = null, val progress: Int? = null,
                       val verified: File? = null, val error: String? = null)

fun versionCode(tag: String): Int {
    require(tag.matches(Regex("v?\\d{1,4}\\.\\d{1,3}\\.\\d{1,3}"))) { "不支持的版本标签" }
    val (a,b,c) = tag.removePrefix("v").split('.').map { it.toInt() }
    require(a <= 2099)
    return a*1_000_000+b*1000+c
}

fun parseRelease(json: String, localName: String, localCode: Int): Release? {
    val root = JSONObject(json)
    val tag = root.getString("tag_name")
    val code = versionCode(tag)
    if (code <= localCode || code <= versionCode(localName)) return null
    val assets = root.getJSONArray("assets")
    val asset = (0 until assets.length()).firstNotNullOfOrNull { index ->
        val candidate = assets.getJSONObject(index)
        val name = candidate.getString("name")
        candidate.takeIf { name.endsWith(".apk",true) && !name.contains("debug",true) }
    } ?: error("该版本未提供 APK")
    val url = asset.getString("browser_download_url").toHttpUrl()
    require(url.isHttps && url.host=="github.com" && url.encodedPath.startsWith("/HurleyWong/SkipGram/releases/download/$tag/")) {
        "安装包来源不匹配"
    }
    val size = asset.getLong("size")
    require(size in 1..256L*1024*1024) { "安装包大小异常" }
    val digest = asset.optString("digest")
    require(digest.matches(Regex("sha256:[a-fA-F0-9]{64}"))) { "此版本缺少 GitHub SHA-256 校验值" }
    return Release(tag,code,if (root.isNull("body")) "" else root.getString("body"),size,url.toString(),digest.substringAfter(':'))
}


fun copyVerified(input: InputStream, target: File, release: Release, report: (Int)->Unit) {
    val sha = MessageDigest.getInstance("SHA-256")
    var written = 0L
    try {
        target.outputStream().buffered().use { out ->
            val buffer = ByteArray(32*1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                written += count
                require(written <= release.size) { "下载内容超出声明大小" }
                out.write(buffer,0,count)
                sha.update(buffer,0,count)
                report((written*100/release.size).toInt())
            }
        }
        require(written==release.size) { "下载不完整" }
        val actual = sha.digest().joinToString("") { "%02x".format(it) }
        require(actual.equals(release.sha256,true)) { "SHA-256 校验不通过" }
    } catch (e: Exception) {
        target.delete()
        throw e
    }
}

@Suppress("DEPRECATION")
private fun Context.checkArchive(file: File, release: Release) {
    val flags = if (Build.VERSION.SDK_INT>=28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    fun PackageInfo.signers() = (if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners
        else signatures)?.toSet().orEmpty()
    val apk = requireNotNull(packageManager.getPackageArchiveInfo(file.absolutePath,flags)) { "无法验证 APK" }
    val installed = packageManager.getPackageInfo(packageName,flags)
    require(apk.packageName==packageName) { "包名不匹配" }
    val code = if (Build.VERSION.SDK_INT >= 28) apk.longVersionCode else apk.versionCode.toLong()
    require(code==release.code.toLong() && code>BuildConfig.VERSION_CODE &&
        apk.versionName==release.tag.removePrefix("v")) { "APK 版本与发布标签不一致" }
    require(installed.signers().isNotEmpty() && apk.signers()==installed.signers()) {
        "签名与已安装版本不一致，已停止更新"
    }
}

class Updater(private val context: Context, private val scope: CoroutineScope, private val notify: (String)->Unit) {
    private val data = MutableStateFlow(UpdateState())
    val state = data.asStateFlow()
    private val pending = Channel<File>(Channel.CONFLATED)
    val installs = pending.receiveAsFlow()
    var waitingForPermission: File? = null
    private var job: Job? = null
    fun check(open: ()->Unit) {
        if (job?.isActive==true) {
            if (data.value.release!=null) open() else notify("正在检查更新…")
            return
        }
        job=scope.launch {
            notify("正在检查更新…")
            try {
                val info = withContext(Dispatchers.IO) {
                    Remote.api.get(LATEST).use {
                        parseRelease(it.byteStream().readRuleFile(),BuildConfig.VERSION_NAME,BuildConfig.VERSION_CODE)
                    }
                }
                data.value = UpdateState(info)
                if (info == null) notify("已是最新版本 v"+BuildConfig.VERSION_NAME) else open()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { notify("检查失败 · "+e.message.orEmpty().take(120)) }
        }
    }
    fun download() {
        val current = data.value
        val release = current.release ?: return
        if (job?.isActive==true) return
        current.verified?.takeIf { it.isFile }?.let { pending.trySend(it); return }
        data.value = UpdateState(release,0)
        job = scope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir,"updates").apply { mkdirs() }
                    val tmp = File(dir,"pending.apk")
                    val dest = File(dir,"SkipGram.apk")
                    try {
                        Remote.api.get(release.address).use { body ->
                            copyVerified(body.byteStream(),tmp,release) { p ->
                                ensureActive()
                                if (p!=data.value.progress) data.value=UpdateState(release,p)
                            }
                        }
                        context.checkArchive(tmp,release)
                        check(tmp.renameTo(dest)) { "无法保存安装包" }
                        dest
                    } finally { tmp.delete() }
                }
                data.value=UpdateState(release,verified=file)
                pending.send(file)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { data.value=UpdateState(release,error=e.message ?: "下载失败") }
        }
    }
    fun cancel() {
        if (data.value.progress != null) {
            job?.cancel()
            data.value=UpdateState(data.value.release)
        }
    }
}
