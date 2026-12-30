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
import kotlinx.coroutines.flow.combine

private typealias Info = AccessibilityNodeInfo

class SkipService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var generation = 0
    private var pkg = ""
    private var activity = ""
    private var window = -1
    private var started = 0L
    private var worker: Job? = null
    private var dirty = false
    private var lastClick = 0L
    private var tapping = false
    private val hits = mutableMapOf<String,Pair<Int,Long>>()
    private val notices by lazy { getSystemService(NotificationManager::class.java) }
    private val lock by lazy { getSystemService(KeyguardManager::class.java) }

    override fun onServiceConnected() {
        super.onServiceConnected()
        store.connected.value = true
        notices.createNotificationChannel(NotificationChannel("service","跳过状态",NotificationManager.IMPORTANCE_LOW))
        scope.launch {
            combine(store.options,store.today) { options, count -> options to count }.collect { (o,count) ->
                if (!o.notice || !notices.areNotificationsEnabled()) {
                    notices.cancel(1)
                } else {
                    val open = PendingIntent.getActivity(this@SkipService,0,
                        Intent(this@SkipService,MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                    val note = Notification.Builder(this@SkipService,"service")
                        .setSmallIcon(R.drawable.ic_status).setOngoing(true).setOnlyAlertOnce(true)
                        .setContentTitle(if (o.active) "SkipGram 正在运行" else "SkipGram 已暂停")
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
        if (pkg != app || window != event.windowId) {
            generation++
            if (pkg != app) {
                pkg = app
                activity = ""
                started = elapsedRealtime()
                hits.clear()
            }
            window = event.windowId
        }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val cls = event.className?.toString().orEmpty()
            if (cls.isNotEmpty() && !cls.startsWith("android.") && cls != activity) {
                activity = cls
                generation++
            }
        }
        if (!allowedWindow(pkg,activity) || !store.options.value.active) return
        dirty = true
        if (worker?.isActive == true) return
        // Conflate bursts without starving continuous countdowns.
        worker = scope.launch {
            while (dirty) {
                delay(110)
                dirty = false
                try { scan() } catch (e: CancellationException) { throw e }
                catch (_: RuntimeException) { /* A moving window can invalidate a node mid-query. */ }
            }
        }
    }

    private suspend fun scan() {
        val app = pkg
        val epoch = generation
        val time = elapsedRealtime()
        if (lock.isKeyguardLocked || tapping || time-lastClick < 1100 || !allowedWindow(app,activity)) return
        val options = store.options.value
        val sources = store.sources.value
        val candidates = sources.rulesFor(app,options).filter { rule ->
            val hit = hits[rule.id]
            rule.applies(app,activity,time-started) && (hit == null ||
                (hit.first < rule.maximum && time-hit.second >= rule.cooldown))
        }
        if (candidates.isEmpty()) return
        val expected = window
        val collected = mutableListOf<Info>()
        try {
            val result = withContext(Dispatchers.IO) {
                val root = rootInActiveWindow ?: return@withContext null
                collected.add(root)
                if (root.packageName?.toString() != app || root.windowId != expected) return@withContext null
                val nodes = ArrayList<Node>()
                val info = HashMap<Node,Info>()
                val queue = ArrayDeque<Triple<Info,Node?,Int>>()
                queue.add(Triple(root,null,0))
                var partial = false
                while (queue.isNotEmpty()) {
                    ensureActive()
                    if (elapsedRealtime()-time > 380) { partial = true; break }
                    val (x,parent,index) = queue.removeFirst()
                    if (x.isPassword) return@withContext null
                    if (x.packageName?.toString() != app) continue
                    val bounds = Rect()
                    x.getBoundsInScreen(bounds)
                    val n = Node(x.text?.take(256)?.toString(), x.contentDescription?.take(256)?.toString(),
                        x.viewIdResourceName, x.className?.toString().orEmpty(), x.isClickable,
                        x.isVisibleToUser, x.isEnabled && !x.isEditable, index, parent,
                        x.childCount, bounds.width(), bounds.height())
                    if (protectedText(n.text) || protectedText(n.desc)) return@withContext null
                    nodes.add(n)
                    info[n] = x
                    for (i in 0 until x.childCount) {
                        if (collected.size >= 220) { partial = true; break }
                        val child = x.getChild(i) ?: continue
                        collected.add(child)
                        queue.add(Triple(child,n,i))
                    }
                }
                for (rule in candidates) {
                    if (partial && rule.except.isNotEmpty()) continue
                    val target = runCatching { rule.find(nodes) }.getOrNull() ?: continue
                    return@withContext Triple(rule,target,info.getValue(target))
                }
                null
            } ?: return
            val (rule,n,x) = result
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
            if (rule.action != "clickCenter" && x.isClickable && x.performAction(Info.ACTION_CLICK)) {
                record(app,rule,"节点点击",epoch)
            } else if (rule.action != "clickNode") {
                // Only a fresh node in the same, still active window can supply the tap point.
                val rect = Rect()
                x.getBoundsInScreen(rect)
                if (rect.isEmpty || !frame.contains(rect.centerX(),rect.centerY())) return
                val path = Path().apply { moveTo(rect.exactCenterX(),rect.exactCenterY()) }
                val gesture = GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(path,0,55)).build()
                tapping = dispatchGesture(gesture,object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription) {
                        tapping = false
                        record(app,rule,"中心点手势",epoch)
                    }
                    override fun onCancelled(gestureDescription: GestureDescription) { tapping = false }
                },null)
            }
        } finally { collected.forEach(::recycle) }
    }

    @Suppress("DEPRECATION")
    private fun recycle(node: Info) { if (Build.VERSION.SDK_INT < 33) node.recycle() }

    private fun record(app: String, rule: Rule, method: String, epoch: Int) {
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
        worker?.cancel()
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
