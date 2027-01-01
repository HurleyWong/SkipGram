package com.hurleywong.skipgram

import com.hurleywong.skipgram.data.*
import com.hurleywong.skipgram.engine.*
import java.io.File
import org.json.JSONObject
import org.junit.Test
import org.junit.Assert.*

class SnapshotReplayTest {
    private val current = RuleParser.parse(BUILTIN,File("src/main/assets/default_rules.json").readText())

    @Test fun doubanSdk() {
        val pkg="com.douban.frodo"
        val rule=listOf(current).rulesFor(pkg,Options()).first()
        val sdk=Node(id="sdk_view")
        val ad=Node(parent=sdk,name="android.widget.FrameLayout",count=3)
        val row=Node(parent=ad,name="android.widget.LinearLayout")
        val text=Node("跳过 ",parent=row,name="android.widget.TextView",width=83,height=74)
        assertSame(text,rule.find(listOf(sdk,ad,row,text)))
        fun icon(index:Int,size:Int,parentNode:Node=ad)=Node(name="android.view.View",
            clickable=true,parent=parentNode,index=index,width=size,height=size)
        val button=icon(2,131)
        assertSame(button,rule.find(listOf(sdk,ad,button)))
        for (bad in listOf(icon(1,131),icon(2,1080),icon(2,131,Node()),Node(id="skip",width=1080,height=2400),
                Node("跳过 ",id="cancel"))) assertNull(rule.find(listOf(bad)))
        assertNull(rule.find(listOf(button,Node("去绑定邮箱"))))
        assertEquals(25,current.count)
        val wechat=current.byApp.getValue("com.tencent.mm").first().rules.single()
        assertNotNull(wechat.find(listOf(Node(desc="关闭广告",clickable=true))))
        assertNull(wechat.find(listOf(Node(desc="关闭",clickable=true))))
    }

    // Local, opt-in replay. Never write user text or screenshots into the report.
    @Test fun replay() {
        val dir=File(System.getenv("SKIPGRAM_REPLAY") ?: return)
        val old=RuleParser.parse(BUILTIN,File(dir,"old.json").readText())
        val cases=JSONObject(File(dir,"cases.json").readText())
        val results=cases.keys().asSequence().sorted().map { id ->
            require(id.all { it.isDigit() })
            val raw=JSONObject(File(dir,"nodes/$id.json").readText())
            val pkg=raw.getString("appId")
            val activity=raw.optString("activityId","")
            val items=raw.getJSONArray("nodes")
            val children=(0 until items.length()).map { items.getJSONObject(it) }.groupBy { it.getInt("pid") }
            fun match(source:Source, limit:Int):String {
                if (!allowedWindow(pkg,activity)) return "window"
                val queue=ArrayDeque<Pair<JSONObject,Node?>>()
                children.getValue(-1).forEach { queue.add(it to null) }
                val nodes=mutableListOf<Node>()
                while (queue.isNotEmpty() && nodes.size<limit) {
                    val (x,parent)=queue.removeFirst()
                    val a=x.optJSONObject("attr") ?: continue
                    fun value(k:String)=if(a.isNull(k)) null else a.getString(k).take(256)
                    val node=Node(value("text"),value("desc"),value("id") ?: value("vid"),a.optString("name"),
                        a.optBoolean("clickable"),a.optBoolean("visibleToUser",true),!a.optBoolean("editable"),
                        a.optInt("index"),parent,a.optInt("childCount"),a.optInt("width"),a.optInt("height"),x.getInt("id"))
                    if (protectedText(node.text)||protectedText(node.desc)) return "protected"
                    nodes.add(node)
                    children[node.slot]?.forEach { queue.add(it to node) }
                }
                for (rule in listOf(source).rulesFor(pkg,Options())) {
                    if (!rule.applies(pkg,activity,1000) || (queue.isNotEmpty() && rule.except.isNotEmpty())) continue
                    val target=rule.find(nodes) ?: continue
                    val action=if (target.clickable && rule.action!="clickCenter") "node" else "gesture"
                    return "${rule.id}:${target.slot}:$action"
                }
                return if(queue.isEmpty()) "miss" else "limit"
            }
            listOf(id,pkg,cases.getJSONArray(id).getString(1),match(old,220),match(current,scanLimit(pkg))).joinToString("\t")
        }.toList()
        File(dir,"report.tsv").writeText(results.joinToString("\n")+"\n")
        assertTrue(results.isNotEmpty())
        // Known public controls. A different node is a regression even if a selector fires.
        val targets=mapOf("15981630" to 156,"17687115" to 20,"26608409" to 140,
            "29440951" to 160,"34211578" to 150,"34494192" to 159,"34514159" to 55,
            "30968922" to 47,"31332983" to 46,"17056504" to 27,"17068758" to 13,
            "16323111" to 12,"17602356" to 12,"17578451" to 24,"23742641" to 357)
        results.forEach { line ->
            val row=line.split('\t')
            val choice=row.last()
            if (row[2]=="negative") assertFalse(line,choice.startsWith("builtin/"))
            targets[row.first()]?.let { assertEquals(line,it.toString(),choice.split(':').getOrNull(1)) }
        }
    }
}
