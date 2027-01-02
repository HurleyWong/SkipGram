package com.hurleywong.skipgram.engine

import android.accessibilityservice.*
import android.app.*
import android.content.*
import android.content.res.Configuration
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock.elapsedRealtime
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.hurleywong.skipgram.MainActivity
import com.hurleywong.skipgram.R
import com.hurleywong.skipgram.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private typealias Info = AccessibilityNodeInfo
private const val DEBOUNCE_MS = 110L

@OptIn(ExperimentalCoroutinesApi::class)
class SkipService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var generation = 0
    private var pkg = ""
    private var activity = ""
    private var window = -1
    private var started = 0L
    private var worker: Job? = null
    private var probes: Job? = null
    private var pictures = 0
    private var nextPicture = 0L
    private var dirty = false
    private var gestureReadyAt = 0L
    private var lastClick = 0L
    private var tapping = false
    private val selection = ActiveRules()
    private var allowed = false
    private val hits = mutableMapOf<String,Pair<Int,Long>>()
    private val notices by lazy { getSystemService(NotificationManager::class.java) }
    private val lock by lazy { getSystemService(KeyguardManager::class.java) }

    override fun onServiceConnected() {
        super.onServiceConnected()
        store.start()
        store.connected.value = true
        notices.createNotificationChannel(NotificationChannel("service","跳过状态",NotificationManager.IMPORTANCE_LOW))
        scope.launch {
            store.options.map { it.notice to it.active }.distinctUntilChanged()
                .flatMapLatest { (visible,active) ->
                    if (visible && notices.areNotificationsEnabled()) store.today.map { active to it }
                    else flowOf(null)
                }.collect { status ->
                if (status == null) {
                    notices.cancel(1)
                } else {
                    val (active,count) = status
                    val open = PendingIntent.getActivity(this@SkipService,0,
                        Intent(this@SkipService,MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                    val note = Notification.Builder(this@SkipService,"service")
                        .setSmallIcon(R.drawable.ic_status).setOngoing(true).setOnlyAlertOnce(true)
                        .setContentTitle(if (active) "SkipGram 正在运行" else "SkipGram 已暂停")
                        .setContentText("今日已跳过 $count 次").setContentIntent(open).build()
                    runCatching { notices.notify(1,note) }
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return
        val app = event.packageName?.toString() ?: return
        val previous = generation
        val previousActivity = activity
        if (pkg != app || window != event.windowId) {
            generation++
            if (pkg != app) {
                pkg = app
                activity = ""
                started = elapsedRealtime()
                hits.clear()
            }
            window = event.windowId
            gestureReadyAt = elapsedRealtime() + 600
        }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val cls = event.className?.toString().orEmpty()
            if (cls.isNotEmpty() && !cls.startsWith("android.") && cls != activity) {
                activity = cls
                generation++
            }
        }
        if (previous != generation) {
            probes?.cancel()
            allowed = allowedWindow(pkg,activity)
            if (isDoubanSplash(pkg,activity) && activity != previousActivity) {
                // A new hot splash may appear without any intervening package change.
                started = elapsedRealtime()
                hits.remove(DOUBAN_RULE)
                pictures = 0
                nextPicture = started + 600
                store.doubanStatus.value = "检测到豆瓣开屏，等待广告控件"
                val epoch = generation
                probes = scope.launch {
                    for (offset in splashProbes) {
                        delay((started + offset - elapsedRealtime()).coerceAtLeast(1))
                        if (generation != epoch || hits.containsKey(DOUBAN_RULE)) break
                        if (selection.forApp(pkg,store.sources.value,store.options.value).none { it.id==DOUBAN_RULE }) {
                            store.doubanStatus.value = "内置豆瓣规则未启用，请检查服务、白名单和规则开关"
                            continue
                        }
                        if (!tapping) enqueue()
                    }
                }
            }
        }
        if (!allowed || tapping) return
        // Check at the earliest scan time so delays that expire during debounce still run.
        val due = elapsedRealtime() + DEBOUNCE_MS
        if (due - lastClick < 1100) return
        val rules = selection.forApp(pkg,store.sources.value,store.options.value)
        // An exhausted splash rule should not wake a scan on each scroll event.
        if (rules.none { eligible(it,due) }) return
        enqueue()
    }

    private fun enqueue() {
        dirty = true
        if (worker?.isActive == true) return
        // Conflate bursts without starving continuous countdowns.
        worker = scope.launch {
            while (dirty) {
                delay(DEBOUNCE_MS)
                dirty = false
                try { scan() } catch (e: CancellationException) { throw e }
                catch (_: RuntimeException) { /* A moving window can invalidate a node mid-query. */ }
            }
        }
    }

    private fun eligible(rule: Rule, time: Long): Boolean {
        val hit = hits[rule.id]
        return (hit == null || (hit.first < rule.maximum && time-hit.second >= rule.cooldown)) &&
            rule.applies(pkg,activity,time-started)
    }

    private suspend fun scan() {
        val app = pkg
        val epoch = generation
        val time = elapsedRealtime()
        if (!allowed || tapping || time-lastClick < 1100) return
        val options = store.options.value
        val sources = store.sources.value
        val candidates = selection.forApp(app,sources,options).filter { eligible(it,time) }
        if (candidates.isEmpty() || lock.isKeyguardLocked) return
        val onlyWords = candidates.size == 1 && candidates[0].keyword != null
        val expected = window
        val splash = isDoubanSplash(app,activity) && candidates.any { it.id == DOUBAN_RULE }
        var visualCandidate = false
        val collected = ArrayList<Info>(64)
        try {
            val result = withContext(Dispatchers.IO) {
                val root = rootInActiveWindow ?: return@withContext null
                collected.add(root)
                if (root.packageName?.toString() != app || root.windowId != expected) return@withContext null
                // The home feed sits underneath the ad in the same Android window.
                // Inspect the dedicated splash subtree when uniquely identifiable.
                if (splash && candidates.size == 1) {
                    val layers = root.findAccessibilityNodeInfosByViewId("$DOUBAN:id/splash")
                    val layer = layers.singleOrNull()?.takeIf { it.isVisibleToUser &&
                        it.windowId == expected && it.packageName?.toString() == app &&
                        it.viewIdResourceName == "$DOUBAN:id/splash" }
                    if (layer != null) {
                        collected[0] = layer
                        if (root !== layer) recycle(root)
                    } else layers.filter { it !== root }.forEach(::recycle)
                }
                val nodes = ArrayList<Node>(64)
                // Parallel arrays keep the BFS order without a Triple and a hash entry per node.
                // Some splash overlays share a large window with the underlying home feed.
                val limit = scanLimit(app)
                val parents = if (onlyWords) null else arrayOfNulls<Node>(limit)
                val indices = if (onlyWords) null else IntArray(limit)
                val bounds = Rect()
                var partial = false
                var cursor = 0
                while (cursor < collected.size) {
                    ensureActive()
                    if (elapsedRealtime()-time > 380) { partial = true; break }
                    val slot = cursor++
                    val x = collected[slot]
                    if (x.isPassword) return@withContext null
                    if (x.packageName?.toString() != app) continue
                    val text = x.text?.take(256)?.toString()
                    val desc = x.contentDescription?.take(256)?.toString()
                    if (protectedText(text) || protectedText(desc)) return@withContext null
                    // Read text on every node for the exclusions. Skip geometry and tree construction
                    // on a keyword-only scan. Child and screen coordinates are never cached.
                    val n = if (onlyWords && text == null && desc == null) null else {
                        if (!onlyWords) x.getBoundsInScreen(bounds)
                        Node(text,desc,x.viewIdResourceName,if (onlyWords) "" else x.className?.toString().orEmpty(),
                            x.isClickable,x.isVisibleToUser,x.isEnabled && !x.isEditable,
                            indices?.get(slot) ?: 0, parents?.get(slot),x.childCount,
                            bounds.width(),bounds.height(),slot).also { nodes.add(it) }
                    }
                    for (i in 0 until x.childCount) {
                        if (collected.size >= limit) { partial = true; break }
                        val child = x.getChild(i) ?: continue
                        parents?.set(collected.size,n)
                        indices?.set(collected.size,i)
                        collected.add(child)
                    }
                }
                for (rule in candidates) {
                    if (partial && rule.except.isNotEmpty()) continue
                    val target = runCatching { rule.find(nodes) }.getOrNull() ?: continue
                    return@withContext Triple(rule,target,collected[target.slot])
                }
                if (splash) {
                    val rule = candidates.first { it.id == DOUBAN_RULE }
                    visualCandidate = options.doubanVision && !partial && hasAdLayer(nodes) &&
                        rule.except.none { it.find(nodes) != null }
                    val status = doubanStatus(nodes,partial) ?: "未检测到可匹配的广告控件"
                    withContext(Dispatchers.Main.immediate) {
                        if (epoch == generation) store.doubanStatus.value = status
                    }
                }
                null
            }
            if (result == null) {
                if (Build.VERSION.SDK_INT >= 34 && visualCandidate && epoch == generation &&
                    time >= nextPicture && pictures < 3 && time-started < 4400) {
                    collected.forEach(::recycle)
                    collected.clear()
                    val adRule = candidates.first { it.id == DOUBAN_RULE }
                    fun valid() = epoch == generation && options == store.options.value &&
                        sources === store.sources.value && !lock.isKeyguardLocked && !tapping &&
                        eligible(adRule,elapsedRealtime()) && isDoubanSplash(pkg,activity)
                    if (!valid()) return
                    val frame = adFrame(expected) ?: return
                    nextPicture = elapsedRealtime()+700
                    pictures++
                    val capturedAt = elapsedRealtime()
                    val hit = readSkipLabel(expected,frame.width(),frame.height())
                    if (!valid()) return
                    if (hit == null) {
                        store.doubanStatus.value = "本机识图未找到可靠的跳过文字，或系统限制了窗口截取"
                        return
                    }
                    if (elapsedRealtime()-capturedAt > 500 || adFrame(expected) != frame || !valid()) return
                    tap(frame.left+hit.x.toFloat(),frame.top+hit.y.toFloat(),app,adRule,epoch,"本机识图手势")
                }
                return
            }
            val (rule,n,x) = result
            // The launch animation can consume a successful gesture without delivering
            // it to the app. Release the nodes and rescan the live window once settled.
            val wait = gestureReadyAt - elapsedRealtime()
            if (wait > 0 && epoch == generation && (rule.action == "clickCenter" || !n.clickable)) {
                collected.forEach(::recycle)
                collected.clear()
                delay(wait)
                if (epoch == generation) dirty = true
                return
            }
            if (epoch != generation || store.options.value != options || store.sources.value !== sources ||
                lock.isKeyguardLocked || !x.refresh() || !x.isVisibleToUser || !x.isEnabled ||
                x.isPassword || x.isEditable || x.packageName?.toString() != app || x.windowId != window ||
                x.text?.take(256)?.toString() != n.text || x.contentDescription?.take(256)?.toString() != n.desc ||
                x.viewIdResourceName != n.id) return
            val current = rootInActiveWindow ?: return
            val valid = current.packageName?.toString() == app && current.windowId == expected
            val frame = Rect()
            current.getBoundsInScreen(frame)
            recycle(current)
            if (!valid) return
            // A structural SDK match is safe only for a compact, upper-right square.
            // Never infer the tap point from screen dimensions.
            if (rule.id.startsWith("builtin/") && (app=="com.douban.frodo" || app=="com.zhihu.android") &&
                n.name=="android.view.View" && n.text==null && n.desc==null) {
                val icon = Rect()
                x.getBoundsInScreen(icon)
                if (!frame.contains(icon) || icon.width() !in 48..190 || icon.width()!=icon.height() ||
                    icon.centerX() < frame.left + frame.width()*0.7f ||
                    icon.centerY() > frame.top + frame.height()*0.25f) return
            }
            if (rule.action != "clickCenter" && x.isClickable && x.performAction(Info.ACTION_CLICK)) {
                record(app,rule,"节点点击",epoch)
            } else if (rule.action != "clickNode") {
                // Only a fresh node in the same, still active window can supply the tap point.
                val rect = Rect()
                x.getBoundsInScreen(rect)
                if (rect.isEmpty || !frame.contains(rect.centerX(),rect.centerY())) return
                tap(rect.exactCenterX(),rect.exactCenterY(),app,rule,epoch,"中心点手势")
            }
        } finally { collected.forEach(::recycle) }
    }

    private fun adFrame(expected:Int):Rect? {
        val root = rootInActiveWindow ?: return null
        if (!root.refresh() || root.windowId!=expected || root.packageName?.toString()!=DOUBAN) return null
        val frame=Rect().also { root.getBoundsInScreen(it) }
        return frame.takeIf { !it.isEmpty && root.findAccessibilityNodeInfosByViewId("$DOUBAN:id/ad_parent")
            .any { ad -> ad.windowId==expected && ad.isVisibleToUser && ad.packageName?.toString()==DOUBAN &&
                Rect().also { r -> ad.getBoundsInScreen(r) }.contains(frame.centerX(),frame.centerY()) } }
    }

    private fun tap(x:Float,y:Float,app:String,rule:Rule,epoch:Int,method:String) {
        val path = Path().apply { moveTo(x,y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path,0,55)).build()
        tapping = dispatchGesture(gesture,object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription) {
                tapping = false
                record(app,rule,method,epoch)
            }
            override fun onCancelled(gestureDescription: GestureDescription) { tapping = false }
        },null)
    }

    @Suppress("DEPRECATION")
    private fun recycle(node: Info) { if (Build.VERSION.SDK_INT < 33) node.recycle() }

    private fun record(app: String, rule: Rule, method: String, epoch: Int) {
        if (rule.id == DOUBAN_RULE) store.doubanStatus.value = "已发送$method，请核对广告是否关闭"
        lastClick = elapsedRealtime()
        if (generation == epoch) hits[rule.id] = ((hits[rule.id]?.first ?: 0)+1) to lastClick
        scope.launch(Dispatchers.IO) {
            val label = runCatching {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(app,0)).toString()
            }.getOrDefault(app)
            store.events.add(Event(time = System.currentTimeMillis(),pkg = app,app = label,
                ruleId = rule.id,ruleName = rule.name,method = method))
        }
    }

    private fun reset() {
        generation++
        probes?.cancel()
        worker?.cancel()
        selection.clear()
        allowed=false
        dirty = false
        pkg = ""
        window = -1
        activity = ""
        hits.clear()
        if (Build.VERSION.SDK_INT >= 33) clearCache()
    }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        reset()
    }
    override fun onInterrupt() = reset()
    override fun onDestroy() {
        reset()
        store.connected.value = false
        scope.cancel()
        notices.cancel(1)
        super.onDestroy()
    }
}
