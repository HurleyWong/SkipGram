package com.hurleywong.skipgram

import com.hurleywong.skipgram.data.*
import com.hurleywong.skipgram.engine.*
import org.junit.Assert.*
import org.junit.Test

class OptimizationTest {
    private val raw = """{appId:'org.demo', groups:[
        {key:1, rules:[{matches:'[vid="close"]'}]},
        {key:2, rules:[{matches:'[vid="close"]'}]}
    ]}"""

    @Test fun reuseSelectorsWithoutSharingTargets() {
        val groups = RuleParser.parse("demo",raw).groups
        val a=groups[0].rules.single()
        val b=groups[1].rules.single()
        assertSame(a.matches[0],b.matches[0])
        assertNotEquals(a.id,b.id)
        val one=Node(id="org.demo:id/close",slot=3)
        val two=Node(id="org.demo:id/close",slot=5)
        assertSame(one,a.find(listOf(one)))
        assertSame(two,b.find(listOf(two)))
        assertNull(a.find(emptyList()))
    }

    @Test fun invalidatesWhenPackageRulesOrOptionsChange() {
        val cache=ActiveRules()
        val files=listOf(RuleParser.parse("local",raw))
        val prefs=Options()
        val first=cache.forApp("org.demo",files,prefs)
        assertEquals(2,first.size)
        repeat(500) { assertSame(first,cache.forApp("org.demo",files,prefs)) }
        assertEquals(1,cache.forApp("org.demo",files,prefs.copy(off=setOf(first[0].id))).size)
        assertTrue(cache.forApp("org.demo",files,prefs.copy(active=false)).isEmpty())
        assertTrue(cache.forApp("other",files,prefs).isEmpty())
        assertTrue(cache.forApp("org.demo",emptyList(),prefs).isEmpty())
        cache.clear()
        assertNotSame(first,cache.forApp("org.demo",files,prefs))
    }

    @Test fun androidJsonWriterPreservesSelectorEscapes() {
        val input=Draft(name="Test / 广告",pkg="org.demo",activity=".Splash",
            selector="""[text="Skip ad"]""",center=true)
        val output=input.raw()
        assertEquals(input,input.copy(code=output).form())
        val rule=RuleParser.parse("demo",output).groups.single().rules.single()
        assertNotNull(rule.find(listOf(Node("Skip ad"))))
        assertEquals("clickCenter",rule.action)
    }
}
