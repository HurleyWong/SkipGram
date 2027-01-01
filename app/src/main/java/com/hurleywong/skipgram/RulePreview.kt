package com.hurleywong.skipgram

import com.hurleywong.skipgram.data.Options
import com.hurleywong.skipgram.data.rulesFor
import com.hurleywong.skipgram.engine.*

/** Pure offline check. Never receives a real AccessibilityNodeInfo, Store or Context. */
data class RuleSample(
    val pkg: String, val activity: String, val text: String, val desc: String, val viewId: String,
    val clickable: Boolean
) {
    fun check(raw: String): String {
        val app = pkg.trim()
        require(app.isNotBlank() && app != ALL) { "请填写要模拟的应用包名" }
        val screen = activity.trim().let { if (it.startsWith('.')) app + it else it }
        if (!allowedWindow(app,screen) || protectedText(text) || protectedText(desc))
            return "未命中 · 触发了防误触保护"
        val source = RuleParser.parse("preview",raw)
        val node = Node(text.ifEmpty { null },desc.ifEmpty { null },
            viewId.trim().takeIf { it.isNotEmpty() }?.let { if ('/' in it) it else "$app:id/$it" },
            name="android.widget.TextView",clickable=clickable)
        val rules = listOf(source).rulesFor(app,Options())
        val eligible = rules.filter { it.applies(app,screen,1000) }
        val rule = eligible.firstOrNull { it.find(listOf(node)) != null }
        val result = when {
            rules.isEmpty() -> "未命中 · 检查包名或启用状态"
            eligible.isEmpty() -> "未命中 · 检查 Activity 和时间范围"
            rule == null -> "未命中 · 检查文字、描述、控件 ID 和排除条件"
            rule.action == "clickNode" && !clickable -> "已匹配，但节点不可点击，clickNode 不会执行"
            else -> "命中 · " + rule.name + " · " + rule.action
        }
        return result + if (source.skipped > 0) "（忽略 ${source.skipped} 条）" else ""
    }
}
