package com.hurleywong.skipgram

import com.hurleywong.skipgram.data.*
import com.hurleywong.skipgram.engine.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class EngineTest {
    private fun defaults() = RuleParser.parse(BUILTIN,File("src/main/assets/default_rules.json").readText())
    @Test fun builtinAndFalsePositives() {
        val s = defaults()
        assertEquals(25, s.count)
        assertEquals(0,s.skipped)
        val r = s.byApp.getValue(ALL).single().rules.single()
        for (text in listOf("跳过","Skip","SKIP AD","关闭广告","5 秒 跳过","跳过 (3s)"))
            assertNotNull(text, r.find(listOf(Node(text))))
        for (text in listOf("跳过此步","跳过片头","跳过设置","skip this step","跳过此广告可以获得奖励","Skip this ad for a prize"))
            assertNull(text,r.find(listOf(Node(text))))
        assertFalse(r.applies("a","a.Main",12001))
        assertTrue(protectedText("继续或跳过此步"))
        assertFalse(allowedWindow("com.android.settings","Main"))
        assertFalse(allowedWindow("org.test","org.test.PaymentActivity"))
    }
    @Test fun hierarchyAndTarget() {
        val panel = Node(name="android.widget.FrameLayout",clickable=true,count=2)
        val close = Node("跳过 5s","跳过广告","pkg:id/close","android.widget.TextView",parent=panel)
        val second = Node(text="Ad",parent=panel,index=1)
        val nodes = listOf(panel,close,second)
        assertSame(panel,Selector("@FrameLayout[clickable=true] > TextView[vid='close'][text^='跳过']").find(nodes))
        assertSame(close,Selector("[text='Ad'] - [desc*='广告'][text.length<10]").find(nodes))
        assertSame(close,Selector("[text~='跳过 .*'||vid='other']").find(nodes))
        assertSame(panel,Selector("[vid='close'] < FrameLayout").find(nodes))
        assertNull(Selector("[text='Ad'] > [vid='close']").find(nodes))
    }
    @Test fun json5AndScope() {
        val raw = """{ // comment
            name:'demo', apps:[{id:'test.app',groups:[{key:2,name:'close',activityIds:'.Splash',
            rules:[{matches:'[vid="dismiss"]',excludeMatches:'[text="Login"]'},],},],},],}"""
        val s = RuleParser.parse("demo",raw)
        val r = s.groups.first().rules.single()
        assertTrue(r.applies("test.app","test.app.Splash",1))
        assertFalse(r.applies("test.app","test.app.Home",1))
        assertNull(r.find(listOf(Node(id="dismiss"),Node("Login"))))
        assertNotNull(r.find(listOf(Node(id="dismiss"))))
        for (id in listOf("app/test.app","demo","demo/test.app",s.groups.first().id,r.id))
            assertTrue(listOf(s).rulesFor("test.app",Options(off=setOf(id))).isEmpty())
        assertTrue(listOf(s).rulesFor("other",Options()).isEmpty())
    }
    @Test fun incompatibleConstraintsFailClosed() {
        for (text in listOf("{matches:'*'}", """{matches:'[text^=""]'}""", "{matches:'[vid=\"close\"]garbage'}", "{matches:'[bad=1]'}",
            "{matches:'[text=\"Ad\"]',action:'back'}","{matches:'[vid=\"ad\"]',preKeys:[1]}",
            "{matches:'[vid=\"ad\"]',position:{left:20}}","{matches:'[text=\"skip\"]',excludeMatches:'[x=1]'}"))
            assertTrue(text,runCatching { RuleParser.parse("x",text) }.isFailure)
    }
    @Test fun optionalExternalFixture() {
        val path = System.getenv("SKIPGRAM_FIXTURE") ?: return
        val source = RuleParser.parse("fixture",File(path).readText())
        println("Parsed " + source.count + " rules / " + source.byApp.size + " apps, skipped " + source.skipped)
        assertTrue(source.count>0)
    }
}
