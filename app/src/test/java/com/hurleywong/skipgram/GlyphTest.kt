package com.hurleywong.skipgram

import com.hurleywong.skipgram.engine.*
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import javax.imageio.ImageIO

class GlyphTest {
    @Test fun noText() {
        assertNull(SkipGlyph.find(IntArray(10000){-1},100,100))
        assertNull(SkipGlyph.find(IntArray(10000),100,100))
    }

    @Test fun requiresVisibleAdInsideParent() {
        val ad=Node(id="ad_parent")
        val sdk=Node(id="sdk_view",parent=ad,width=1080,height=1900)
        assertTrue(hasAdLayer(listOf(ad,sdk)))
        assertFalse(hasAdLayer(listOf(Node(id="sdk_view",width=1080,height=1900))))
        assertFalse(hasAdLayer(listOf(ad,sdk,Node(id="ad_loading_view"))))
        assertFalse(com.hurleywong.skipgram.data.Options().doubanVision)
    }

    @Test fun replayPixels() {
        val dir=File(System.getenv("SKIPGRAM_PIXELS") ?: return)
        val results=dir.listFiles()!!.filter { it.extension=="png" }.sorted().mapNotNull { f ->
            val img=ImageIO.read(f) ?: return@mapNotNull null
            val w=img.width*2/5
            val h=img.height/4
            val rgb=img.getRGB(img.width-w,0,w,h,null,0,w)
            val hit=SkipGlyph.find(rgb,w,h)
            val point=hit?.copy(x=hit.x+img.width-w)
            when (f.nameWithoutExtension) {
                "18423724" -> {
                    assertNotNull(point)
                    assertTrue(point!!.x in 899..967 && point.y in 126..158)
                }
                "23283375","29175754","29440952","35914412" -> assertNull(f.name,point)
            }
            f.name+" "+point
        }
        File(dir,"results.txt").writeText(results.joinToString("\n"))
    }
}
