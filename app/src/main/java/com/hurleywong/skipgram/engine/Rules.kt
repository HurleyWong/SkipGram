package com.hurleywong.skipgram.engine

import com.google.re2j.Pattern
import de.marhali.json5.Json5
import de.marhali.json5.Json5Element
import de.marhali.json5.Json5Object as Obj

const val BUILTIN = "builtin"
const val ALL = "*"

data class GroupSpec(val id: String, val name: String, val pkg: String, val appName: String,
    val enabled: Boolean, val rules: List<Rule>, val excludedApps: Set<String> = emptySet())

class Source(val id: String, val name: String, val raw: String, val url: String,
    val groups: List<GroupSpec>, val skipped: Int, val modified: Long) {
    val count = groups.sumOf { it.rules.size }
    val local get() = url.isEmpty() && id != BUILTIN
    val byApp = groups.groupBy { it.pkg }
    val appEntries = byApp.toList()
}

class Rule(
    val id: String, val name: String, val activityIds: List<String>, val excluded: List<String>,
    val action: String, val timeout: Long, val maximum: Int, val cooldown: Long,
    val delay: Long, val matches: List<Selector>, val any: List<Selector>, val except: List<Selector>,
    val keyword: Pattern?, val maxLength: Int, val enabled: Boolean
) {
    fun applies(pkg: String, activity: String, elapsed: Long): Boolean {
        fun same(a: String) = activity == if (a.startsWith('.')) pkg+a else a
        return elapsed in delay..timeout && (activityIds.isEmpty() || activityIds.any(::same)) &&
            excluded.none(::same) && (excluded.isEmpty() || activity.isNotBlank())
    }

    private fun matchesWord(value: String?): Boolean =
        value != null && value.length <= maxLength && keyword!!.matcher(value.trim()).matches()

    fun find(nodes: List<Node>): Node? {
        if (keyword != null) return nodes.firstOrNull {
            it.visible && it.enabled && (matchesWord(it.text) || matchesWord(it.desc))
        }
        if (except.any { it.find(nodes) != null }) return null
        var hit: Node? = null
        for (selector in matches) hit = selector.find(nodes) ?: return null
        if (any.isNotEmpty()) hit = any.firstNotNullOfOrNull { it.find(nodes) } ?: return null
        return hit?.takeIf { it.visible && it.enabled }
    }
}

private fun Obj.str(key: String) = get(key)?.takeUnless { it.isJson5Null }?.asString
private fun Obj.many(key: String): List<Json5Element> = get(key)?.let {
    if (it.isJson5Array) it.asJson5Array.toList() else listOf(it)
}.orEmpty()
private fun Obj.strings(key: String) = many(key).map { it.asString }
private fun Obj.objects(key: String) = many(key).map { it.asJson5Object }

object RuleParser {
    private val keyPattern = Regex("[a-zA-Z0-9_-]+")
    private val appPattern = Regex("[a-zA-Z0-9_.]+")
    private val actions = setOf("click","clickCenter","clickNode")
    private val unsupported = listOf("preKeys","position","actionDelay","versionCode","versionName",
        "matchRoot","actionMaximumKey","actionCdKey","disableIfAppGroupMatch","matchLauncher",
        "matchSystemApp","matchAnyApp","includeVersionCodes","excludeVersionCodes",
        "includeVersionNames","excludeVersionNames","apps")

    fun parse(id: String, raw: String, url: String = "", modified: Long = 0): Source {
        require(raw.length in 1..4_194_304) { "文件为空或超过 4 MiB" }
        val root = try {
            Json5().parse(raw.removePrefix("\uFEFF")).asJson5Object
        } catch (_: StackOverflowError) { error("JSON5 层级过深") }
        // One compiled instance for each selector string in this source.
        val selectors = HashMap<String, Selector>()
        fun selector(text: String) = selectors.getOrPut(text) { Selector(text) }
        val groups = mutableListOf<GroupSpec>()
        val categories = root.objects("categories")
        var skipped = 0
        var failure = ""
        val ids = hashSetOf<String>()
        fun group(g: Obj, pkg: String, app: String, index: Int) {
            require(pkg == ALL || pkg.matches(appPattern)) { "无效包名" }
            val key = g.str("key") ?: index.toString()
            require(key.matches(keyPattern)) { "规则组 key 无效" }
            val excludedApps = g.strings("excludeAppIds").toSet()
            require(excludedApps.all { it.matches(appPattern) }) { "无效的排除包名" }
            val groupId = "$id/$pkg/$key"
            require(ids.add(groupId)) { "规则组 key 重复" }
            val name = g.str("name") ?: "自定义规则"
            val category = categories.firstOrNull { o ->
                o.str("name")?.let { name.startsWith(it) } == true
            }
            val enabled = (g.str("enable") ?: category?.str("enable")) != "false"
            val rules = g.many("rules").ifEmpty { listOf(g) }.mapIndexedNotNull { i, item ->
                try {
                    val r = if (item.isJson5Primitive) Obj().apply { add("matches", item) }
                        else item.asJson5Object
                    fun option(k: String) = r.str(k) ?: g.str(k)
                    fun list(k: String) = if (r.has(k)) r.strings(k) else g.strings(k)
                    fun long(k: String, default: Long) = option(k)?.toLong() ?: default
                    require(unsupported.none { (g !== root && g.has(it)) || r.has(it) }) { "包含暂不支持的条件" }
                    require(r === g || !r.has("excludeAppIds")) { "excludeAppIds 请放在规则组上" }
                    val action = option("action") ?: "click"
                    require(action in actions) { "不支持该动作" }
                    val matches = r.strings("matches").map(::selector)
                    val any = r.strings("anyMatches").map(::selector)
                    val except = list("excludeMatches").map(::selector)
                    val pattern = r.str("keywordRegex")?.let {
                        require(it.length in 1..256)
                        Pattern.compile(it)
                    }
                    require((pattern != null && matches.isEmpty() && any.isEmpty() && except.isEmpty()) ||
                        (pattern == null && (matches.isNotEmpty() || any.isNotEmpty()))) { "请填写选择器" }
                    require((matches + any + except).size <= 32)
                    require((matches + any).none { it.source.trim().let { t -> t=="*" || t=="@*" } }) { "请限定点击目标" }
                    val ruleKey = r.str("key") ?: i.toString()
                    require(ruleKey.matches(keyPattern)) { "规则 key 无效" }
                    val ruleId = "$groupId/$ruleKey"
                    require(ids.add(ruleId)) { "规则 key 重复" }
                    Rule(ruleId, r.str("name") ?: name, list("activityIds"), list("excludeActivityIds"),
                        action, long("matchTime", Long.MAX_VALUE), long("actionMaximum", 1).toInt().coerceIn(1,10),
                        long("actionCd", 1600).coerceAtLeast(1000), long("matchDelay", 0),
                        matches, any, except, pattern, long("maxLength", 12).toInt().coerceIn(1,40),
                        r === g || r.str("enable") != "false")
                } catch (e: Exception) {
                    failure = e.message.orEmpty().take(90)
                    skipped++
                    null
                }
            }
            if (rules.isNotEmpty()) groups.add(GroupSpec(groupId,name,pkg,app,enabled,rules,excludedApps))
        }
        root.objects("globalGroups").forEachIndexed { i,g -> group(g, ALL, "全部应用", i) }
        root.objects("apps").forEach { a ->
            val pkg = requireNotNull(a.str("id") ?: a.str("appId"))
            a.objects("groups").forEachIndexed { i,g -> group(g,pkg,a.str("name") ?: pkg,i) }
        }
        if (!root.has("apps") && !root.has("globalGroups")) {
            val pkg = root.str("appId") ?: ALL
            root.objects("groups").ifEmpty { listOf(root) }.forEachIndexed { i,g ->
                group(g,pkg,if (pkg == ALL) "全部应用" else pkg,i)
            }
        }
        require(groups.isNotEmpty()) { "没有可执行的规则。$failure" }
        return Source(id,root.str("name") ?: groups.first().name,raw,url,groups,skipped,modified)
    }
}

private val protectedPackages = arrayOf("permissioncontroller","packageinstaller","securitycenter","safecenter",
    "systemui","launcher","keyguard","inputmethod","installer","bank","wallet","alipay","password")
private val protectedActivities = arrayOf("setting","permission","password","payment","checkout","wallet","login",
    "register","setupwizard","onboarding","keyguard","biometric")
private val protectedTerms = arrayOf("跳过此步","跳过这一步","跳过设置","跳过验证","跳过登录","跳过片头",
    "跳过片尾","skip this step","skip setup","确认支付","授权登录","allow access","允许安装")

fun allowedWindow(pkg: String, activity: String): Boolean =
    pkg != "android" && pkg != "com.hurleywong.skipgram" && !pkg.startsWith("com.android.") &&
        !pkg.startsWith("com.google.android.permissioncontroller") &&
        protectedPackages.none { pkg.contains(it,true) } &&
        protectedActivities.none { activity.contains(it,true) }

fun protectedText(s: String?) = s != null && s.length >= 4 &&
    protectedTerms.any { s.contains(it,true) }

// Keep the time budget unchanged even for large home pages.
internal fun scanLimit(pkg: String) = when (pkg) {
    "com.jingdong.app.mall", "com.taobao.taobao", "com.baidu.BaiduMap" -> 540
    "tv.danmaku.bili", "com.douban.frodo" -> 300
    else -> 220
}
