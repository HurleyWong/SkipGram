package com.hurleywong.skipgram

import com.hurleywong.skipgram.data.*
import com.hurleywong.skipgram.engine.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class BuiltinsTest {
    private val file = RuleParser.parse(BUILTIN,File("src/main/assets/default_rules.json").readText())
    private val targets = listOf("com.douban.frodo","com.zhihu.android","com.netease.cloudmusic",
        "com.tencent.qqmusic","com.taobao.taobao","com.jingdong.app.mall","com.xunmeng.pinduoduo",
        "com.taobao.idlefish","ctrip.android.view","com.taobao.trip","com.sankuai.meituan",
        "com.xingin.xhs","com.autonavi.minimap","com.baidu.BaiduMap","tv.danmaku.bili","com.sina.weibo")

    private fun active(pkg:String, prefs:Options=Options())=listOf(file).rulesFor(pkg,prefs)
    private fun find(pkg:String, nodes:List<Node>, screen:String="$pkg.Splash", time:Long=1000):Node? =
        active(pkg).filter { it.applies(pkg,screen,time) }.firstNotNullOfOrNull { it.find(nodes) }

    @Test fun scopedSplashAndNoGenericBypass() {
        assertEquals(0,file.skipped)
        assertEquals(targets.toSet(),file.byApp.getValue(ALL).single().excludedApps)
        for (pkg in targets) {
            val appRules=active(pkg)
            assertTrue(pkg,appRules.isNotEmpty() && appRules.all { it.id.startsWith("builtin/$pkg/") })
            val group=file.byApp.getValue(pkg).first()
            val rule=group.rules.single()
            for (switch in listOf("builtin/$pkg","app/$pkg",group.id,rule.id,BUILTIN))
                assertTrue(switch,active(pkg,Options(off=setOf(switch))).none { it.applies(pkg,"$pkg.Splash",1000) })
            for (node in listOf(Node("跳过 5s"),Node("跳过（3秒）"),Node("广告 3秒后跳过"),
                Node("跳过 | 4"),Node("Skip Ad"),Node(desc="关闭广告"),Node(desc="跳过广告"))) {
                assertSame(pkg,node,find(pkg,listOf(node)))
                assertNull(pkg,find(pkg,listOf(node),time=10001))
            }
            for (node in listOf(Node("跳过此步"),Node("跳过片头"),Node("跳过支付"),Node("跳过"),Node("关闭"),
                Node("广告"),Node("跳过广告",visible=false),Node("跳过广告",enabled=false),
                Node("跳过广告领取奖励"),Node("跳过登录"))) assertNull(pkg,find(pkg,listOf(node)))
        }
        assertNotNull(find("org.demo.unknown",listOf(Node("跳过"))))
        assertTrue(active("com.tencent.mm").any { it.keyword != null })
    }

    @Test fun exclusionAndActivityGates() {
        val skip=Node("跳过 5s")
        val screens=mapOf("com.zhihu.android" to "com.zhihu.android.app.SearchActivity",
            "com.netease.cloudmusic" to "com.netease.cloudmusic.music.biz.search.activity.SearchActivity",
            "com.jingdong.app.mall" to "com.jd.lib.search.view.Activity.SearchActivity",
            "com.tencent.qqmusic" to "com.tencent.qqmusic.business.playernew.view.NewPlayerActivity",
            "com.xunmeng.pinduoduo" to "com.xunmeng.pinduoduo.activity.NewPageActivity")
        screens.forEach { (pkg,screen) -> assertNull(pkg,find(pkg,listOf(skip),screen)) }
        val cases=mapOf("com.douban.frodo" to "去绑定邮箱","com.sankuai.meituan" to "开启通知提醒",
            "com.taobao.idlefish" to "确认收货","com.xunmeng.pinduoduo" to "已获得现金",
            "com.taobao.taobao" to "提交订单","com.taobao.trip" to "确认预订","ctrip.android.view" to "选择乘客",
            "com.autonavi.minimap" to "开始导航","com.baidu.BaiduMap" to "退出导航","com.xingin.xhs" to "首页")
        cases.forEach { (pkg,marker) -> assertNull(pkg,find(pkg,listOf(skip,Node(marker)))) }
        assertEquals("clickCenter",active("com.tencent.qqmusic").first().action)
    }

    @Test fun identityAndTreeTargets() {
        val z=Node("跳过",id="com.zhihu.android:id/btn_skip")
        assertSame(z,find("com.zhihu.android",listOf(z)))
        assertNull(find("com.douban.frodo",listOf(z)))
        val video=Node(id="tv_ad_close",clickable=true)
        assertSame(video,find("com.zhihu.android",listOf(video),"com.zhihu.android.app.ui.activity.AdAlphaVideoActivity"))
        assertNull(find("com.zhihu.android",listOf(video)))
        val parent=Node(id="splash_close",count=1,clickable=true)
        val label=Node("跳过",parent=parent)
        assertSame(parent,find("com.taobao.taobao",listOf(parent,label)))
        assertNull(find("com.taobao.taobao",listOf(Node("跳过"))))
        val layer=Node(id="fish_layer_container_id")
        val fish=Node(desc="跳过",parent=layer)
        assertSame(fish,find("com.taobao.idlefish",listOf(layer,fish)))
        val ad=Node(desc="开屏广告")
        val skip=Node("跳过",parent=Node(parent=ad))
        assertSame(skip,find("com.taobao.trip",listOf(ad,skip)))
        assertNull(find("com.taobao.trip",listOf(Node("跳过"),ad)))
    }

    @Test fun promotionsRequireHomeAndSpecificContext() {
        val cases=listOf(
            Triple("com.xunmeng.pinduoduo","com.xunmeng.pinduoduo.ui.activity.HomeActivity","立即抽免单"),
            Triple("com.sankuai.meituan","com.meituan.android.pt.homepage.activity.MainActivity","半价神券"),
            Triple("ctrip.android.view","ctrip.android.publicproduct.home.view.CtripHomeActivity","旅行红包"),
            Triple("com.taobao.idlefish","com.taobao.idlefish.maincontainer.activity.MainActivity","立即领券"),
            Triple("com.taobao.taobao","com.taobao.tao.welcome.Welcome","新人专享"),
            Triple("com.jingdong.app.mall","com.jingdong.app.mall.MainFrameActivity","限时红包"))
        for ((pkg,home,promo) in cases) {
            val root=Node(name="android.webkit.WebView",text="Rax App")
            val button=Node(desc=if(pkg=="com.taobao.taobao") "关闭按钮" else "关闭",
                name="android.widget.FrameLayout",parent=root,clickable=true)
            val nodes=mutableListOf(root,button,Node(desc="关闭",parent=button))
            if (pkg=="com.taobao.taobao") nodes.add(Node(id="poplayer_native_state_id",index=1,parent=root))
            if (pkg !in setOf("com.taobao.taobao","com.taobao.idlefish"))
                assertNull(pkg,find(pkg,nodes+Node(promo),home))
            // Node construction also links the new child into its parent.
            assertNull(pkg,find(pkg,nodes,home))
            val ad=nodes+Node(promo,parent=root,index=if(pkg=="com.taobao.taobao") 2 else 1)
            assertSame(pkg,button,find(pkg,ad,home))
            assertNull(pkg,find(pkg,ad,"$pkg.Other"))
            assertNull(pkg,find(pkg,ad+Node("确认订单"),home))
            assertNull(pkg,find(pkg,ad,home,12001))
        }
    }

    @Test fun tutorialAndDryRun() {
        val raw=File("../docs/example.json5").readText()
        val sample=RuleSample("org.demo.fixture",".Splash","跳过 5s","","skip",true)
        assertTrue(sample.check(raw).startsWith("命中"))
        for (x in listOf(sample.copy(text="跳过此步"),sample.copy(text="跳过 5s 领红包"),
            sample.copy(pkg="org.elsewhere"),sample.copy(activity=".Profile"),
            sample.copy(viewId="save"),sample.copy(clickable=false)))
            assertTrue(x.toString(),x.check(raw).startsWith("未命中"))
    }
}
