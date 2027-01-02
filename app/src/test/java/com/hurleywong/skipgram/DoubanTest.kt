package com.hurleywong.skipgram

import com.hurleywong.skipgram.engine.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class DoubanTest {
    private val rule = RuleParser.parse(BUILTIN, File("src/main/assets/default_rules.json").readText())
        .byApp.getValue(DOUBAN).first().rules.single()

    @Test fun confinedToAdLayer() {
        assertEquals(DOUBAN_RULE,rule.id)
        val parent=Node(id="ad_parent")
        val container=Node(id="ad_view",parent=parent)
        val label=Node(desc="　跳过 ",parent=container,width=180,height=70)
        assertSame(label,rule.find(listOf(parent,container,label)))
        assertNull(rule.find(listOf(Node(desc="　跳过 ",width=180,height=70))))
        val small=Node(id="skip",clickable=true,parent=parent,width=216,height=83)
        assertSame(small,rule.find(listOf(parent,small)))
        for (large in listOf(Node(id="skip",clickable=true,parent=parent,width=1080,height=2340),
            Node(id="skip",parent=parent,width=210,height=80),Node("跳过此步",parent=container,width=200,height=90))) {
            assertNull(rule.find(listOf(parent,container,large)))
        }
    }

    @Test fun launchOnly() {
        assertTrue(isDoubanSplash(DOUBAN,"$DOUBAN.splash.SplashActivityHot"))
        assertFalse(isDoubanSplash(DOUBAN,"$DOUBAN.search.NewSearchActivity"))
        assertFalse(isDoubanSplash("other","$DOUBAN.activity.SplashActivity"))
        assertEquals(5,splashProbes.size)
        assertTrue(splashProbes.last() < 4000)
        assertTrue(doubanStatus(listOf(Node(id="ad_view")),false)!!.contains("未找到"))
        assertNull(doubanStatus(listOf(Node(id="ad_view",visible=false)),false))
    }
}
