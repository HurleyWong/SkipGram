package com.hurleywong.skipgram.engine

import kotlin.math.*

/** A small shape classifier for the two white glyphs 跳过. No general OCR or network. */
internal object SkipGlyph {
    // 34 x 16 coarse stroke grid. Both glyphs must independently match.
    private val shape = listOf(
        ".........#.##.................#...",
        ".#####...#.##......##.........#...",
        ".#...##..#.##.#.....##........#...",
        ".#...##..#.##.#......#.###########",
        ".#..##.#.#.####...............#...",
        ".#####.###.###................#...",
        "...#.....#.##.....####...#....#...",
        ".#.#.....#.##.......##...##...#...",
        ".#.##...##.###......##....#...#...",
        ".#.#######.##.#.....##........#...",
        ".#.#..#.##.##.......##........#...",
        ".#.#....#..##.......##.....####...",
        ".#.#....#..##..#....##....####....",
        ".#.###.##..##..#...####...........",
        "#####.##...#####..##..############",
        "......#.....###...........#######."
    )
    data class Hit(val x:Int,val y:Int,val height:Int,val score:Double)
    fun find(rgb:IntArray,w:Int,h:Int):Hit? {
        require(w>0 && h>0 && rgb.size==w*h)
        val mask=ByteArray(rgb.size)
        val queue=IntArray(rgb.size)
        var best:Hit?=null
        for (level in intArrayOf(190,225,155)) {
            for (i in rgb.indices) {
                val c=rgb[i]
                mask[i]=if ((c and 255)>=level && (c shr 8 and 255)>=level && (c shr 16 and 255)>=level) 1 else 0
            }
            var attempts=0
            for (start in mask.indices) {
                if (mask[start].toInt()!=1) continue
                mask[start]=2
                var size=1
                var cursor=0
                queue[0]=start
                var left=start%w
                var right=left
                val top=start/w
                var bottom=top
                while (cursor<size) {
                    val i=queue[cursor++]
                    val x=i%w
                    val y=i/w
                    left=min(left,x);right=max(right,x);bottom=max(bottom,y)
                    for (row in max(0,y-1)..min(h-1,y+1)) {
                        for (j in row*w+max(0,x-1)..row*w+min(w-1,x+1)) {
                            if (mask[j].toInt()==1) {
                                mask[j]=2
                                queue[size++]=j
                            }
                        }
                    }
                }
                // The left radical 足 is a narrow component spanning most of the line.
                val dh=bottom-top+1
                if (dh !in 12..96 || (right-left+1)*100/dh !in 27..66 || size<dh*2) continue
                if (++attempts>80) break
                val pad=dh/4
                val end=left+dh*5/2
                if (left<2 || top<pad || end>=w || bottom+pad>=h) continue
                var x2=left
                var y1=top
                var y2=bottom
                for (y in top-pad..bottom+pad) for (x in left..end) {
                    if (mask[y*w+x].toInt()!=0) {
                        x2=max(x2,x);y1=min(y1,y);y2=max(y2,y)
                    }
                }
                val height=y2-y1+1
                val width=x2-left+1
                if (width*100/height !in 186..231 || height>dh*1.32) continue
                val score=min(similarity(mask,w,left,y1,width,height,0),similarity(mask,w,left,y1,width,height,17))
                if (score>(best?.score ?: 0.0)) best=Hit(left+width/2,y1+height/2,height,score)
            }
        }
        return best?.takeIf { it.score >= 0.61 }
    }

    private fun similarity(mask:ByteArray,stride:Int,x:Int,y:Int,w:Int,h:Int,offset:Int):Double {
        var ink=0.0
        var mass=0.0
        var square=0.0
        var overlap=0.0
        for (row in 0..15) for (col in offset until offset+17) {
            var n=0
            for (j in 0..1) for (i in 0..1) {
                val px=x+(col*4+1+i*2)*w/136
                val py=y+(row*4+1+j*2)*h/64
                if (mask[py*stride+px].toInt()!=0) n++
            }
            mass+=n
            square+=n*n
            if (shape[row][col]=='#') { ink++;overlap+=n }
        }
        val count=272.0
        return (overlap-ink*mass/count)/sqrt(max(1.0,(square-mass*mass/count)*(ink-ink*ink/count)))
    }
}
