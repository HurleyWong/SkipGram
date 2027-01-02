package com.hurleywong.skipgram.engine

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import androidx.annotation.RequiresApi
import kotlinx.coroutines.*
import kotlin.coroutines.resume

// API 34 allows capturing one specific window. Never fall back to display capture.
@RequiresApi(34)
internal suspend fun AccessibilityService.readSkipLabel(window:Int,width:Int,height:Int):SkipGlyph.Hit? =
    withTimeoutOrNull(600) {
        suspendCancellableCoroutine { pending ->
            takeScreenshotOfWindow(window, Dispatchers.Default.asExecutor(),
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onFailure(errorCode:Int) { pending.resume(null) }
                    override fun onSuccess(result:AccessibilityService.ScreenshotResult) {
                        val hit=try {
                            result.hardwareBuffer.use { buffer ->
                                if (!pending.isActive || buffer.width != width || buffer.height != height)
                                    return@use null
                                val hardware=Bitmap.wrapHardwareBuffer(buffer,result.colorSpace) ?: return@use null
                                try { classify(hardware) } finally { hardware.recycle() }
                            }
                        } catch (_:RuntimeException) { null }
                        pending.resume(hit)
                    }
                })
        }
    }

private fun classify(image:Bitmap):SkipGlyph.Hit? {
    val w=image.width*2/5
    val h=image.height/4
    if (w !in 80..1800 || h !in 60..1200 || w*h>1100000) return null
    val origin=image.width-w
    val crop=Bitmap.createBitmap(image,origin,0,w,h)
    val pixels=IntArray(w*h)
    try {
        val bitmap=crop.copy(Bitmap.Config.ARGB_8888,false) ?: return null
        try { bitmap.getPixels(pixels,0,w,0,0,w,h) } finally { bitmap.recycle() }
    } finally { crop.recycle() }
    val hit=try { SkipGlyph.find(pixels,w,h) } finally { pixels.fill(0) }
    return hit?.copy(x=hit.x+origin)
}
