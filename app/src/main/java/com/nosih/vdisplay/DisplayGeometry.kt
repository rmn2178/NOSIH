package com.nosih.vdisplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Rotation-aware geometry for a VirtualDisplay backed by a fixed physical [ImageReader] buffer.
 * `rotation` uses Android Surface constants (`0` = 0°, `1` = 90°, `2` = 180°, `3` = 270°).
 * The physical buffer keeps fixed dimensions while logical width/height swap at 90° and 270°.
 */
data class DisplayFrameGeometry(
    val bufferWidth: Int,
    val bufferHeight: Int,
    val rotation: Int,
) {
    private val sideways: Boolean get() = rotation == 1 || rotation == 3

    /** Logical width seen by apps and AccessibilityNodeInfo bounds. */
    val width: Int get() = if (sideways) bufferHeight else bufferWidth

    /** Logical height seen by apps and AccessibilityNodeInfo bounds. */
    val height: Int get() = if (sideways) bufferWidth else bufferHeight

    /** Resizes buffer dimensions while preserving the current logical rotation. */
    fun resized(targetLogicalWidth: Int, targetLogicalHeight: Int): DisplayFrameGeometry =
        if (sideways) copy(bufferWidth = targetLogicalHeight, bufferHeight = targetLogicalWidth)
        else copy(bufferWidth = targetLogicalWidth, bufferHeight = targetLogicalHeight)

    /** Caps preview scale by short side so landscape displays retain usable detail. */
    fun previewWidth(shortSide: Int): Int =
        if (width > height) maxOf(1, (width.toLong() * shortSide / height).toInt()) else shortSide

    fun previewSize(maxWidth: Int): Pair<Int, Int> {
        val w = minOf(maxWidth, width).coerceAtLeast(1)
        val h = maxOf(1, (height.toLong() * w / width.coerceAtLeast(1)).toInt())
        return w to h
    }
}

/**
 * Copies a strided RGBA_8888 [ImageReader] plane buffer into [target] (allocated at
 * `width = rowStride / pixelStride`).
 *
 * Some GPUs omit trailing row padding on the final scanline, making `src.remaining()` slightly
 * smaller than `target.byteCount` and causing `Bitmap.copyPixelsFromBuffer` to throw. When that
 * happens, [scratch] is reused (or allocated once) to pad the tail cleanly.
 */
fun copyStridedFrame(target: Bitmap, src: ByteBuffer, scratch: ByteBuffer?): ByteBuffer? {
    src.rewind()
    val needed = target.byteCount
    if (src.remaining() >= needed) {
        target.copyPixelsFromBuffer(src)
        return scratch
    }
    val padded = scratch?.takeIf { it.capacity() == needed } ?: ByteBuffer.allocateDirect(needed)
    padded.clear()
    padded.put(src)
    padded.rewind()
    target.copyPixelsFromBuffer(padded)
    return padded
}

/**
 * Un-rotates and crops an [ImageReader] physical [buffer] (excluding row-stride padding) into
 * upright logical coordinates scaled directly to [maxWidth], avoiding an intermediate full-size bitmap.
 */
fun uprightDisplayFrame(
    buffer: Bitmap,
    geometry: DisplayFrameGeometry,
    maxWidth: Int = geometry.width,
    paint: Paint = Paint(Paint.FILTER_BITMAP_FLAG),
): Bitmap {
    val (outW, outH) = geometry.previewSize(maxWidth)
    val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    Canvas(result).apply {
        scale(outW.toFloat() / geometry.width.coerceAtLeast(1), outH.toFloat() / geometry.height.coerceAtLeast(1))
        when (geometry.rotation) {
            1 -> {
                translate(0f, geometry.bufferWidth.toFloat())
                rotate(-90f)
            }
            2 -> {
                translate(geometry.bufferWidth.toFloat(), geometry.bufferHeight.toFloat())
                rotate(180f)
            }
            3 -> {
                translate(geometry.bufferHeight.toFloat(), 0f)
                rotate(90f)
            }
        }
        val content = Rect(0, 0, geometry.bufferWidth, geometry.bufferHeight)
        drawBitmap(buffer, content, content, paint)
    }
    return result
}

/** Logical viewport parameters for creating or resizing a hidden VirtualDisplay. */
data class PhoneViewport(
    val width: Int,
    val height: Int,
    val dpi: Int,
)

/**
 * Computes a safe VirtualDisplay resolution and density capped at 2048px on the long edge while
 * guaranteeing at least 320dp logical width so mobile layouts never collapse.
 */
fun phoneViewport(width: Int, height: Int, deviceDpi: Int): PhoneViewport {
    require(width > 0 && height > 0 && deviceDpi > 0) {
        "Invalid viewport parameters: ${width}x$height @ ${deviceDpi}dpi"
    }
    val scale = minOf(1f, 2048f / maxOf(width, height))
    val w = (width * scale).roundToInt().coerceAtLeast(1)
    val h = (height * scale).roundToInt().coerceAtLeast(1)
    val dpi = minOf(deviceDpi * scale, w * 160f / 320f).roundToInt().coerceIn(72, 1000)
    return PhoneViewport(w, h, dpi)
}

/** Normalizes a pixel coordinate inside a preview view into `[0f, 1f]`. */
fun normalizeTouchCoord(px: Float, extent: Int): Float {
    if (extent <= 0 || !px.isFinite()) return 0f
    return (px / extent.toFloat()).coerceIn(0f, 1f)
}

/** Maps a `[0f, 1f]` normalized touch coordinate into logical display pixels `[0, displayExtent - 1]`. */
fun scaleTouchToDisplay(norm: Float, displayExtent: Int): Float {
    if (displayExtent <= 1 || !norm.isFinite()) return 0f
    return (norm.coerceIn(0f, 1f) * (displayExtent - 1).toFloat())
        .coerceIn(0f, (displayExtent - 1).toFloat())
}

/** Maps a 0-999 normalized coordinate (used by `ScreenPort`) to a pixel in `[0, size - 1]`. */
fun normalizedToPixel(coord999: Int, size: Int): Int {
    if (size <= 1) return 0
    return (coord999.coerceIn(0, 999) * (size - 1) / 999.0).roundToInt().coerceIn(0, size - 1)
}

/** Maps a logical display pixel in `[0, size - 1]` to a 0-999 normalized coordinate. */
fun pixelToNormalized(px: Int, size: Int): Int {
    if (size <= 1) return 0
    return (px * 999.0 / (size - 1)).roundToInt().coerceIn(0, 999)
}

/**
 * Inverse transform for `ContentScale.Fit` centered inside a preview container.
 * Returns `null` for letterbox padding or out-of-bounds touches so stray edges are never injected.
 */
fun previewPoint(
    x: Float,
    y: Float,
    viewWidth: Int,
    viewHeight: Int,
    imageWidth: Int,
    imageHeight: Int,
): Pair<Int, Int>? {
    if (viewWidth <= 0 || viewHeight <= 0 || imageWidth <= 0 || imageHeight <= 0 ||
        !x.isFinite() || !y.isFinite()
    ) {
        return null
    }
    val scale = min(viewWidth.toFloat() / imageWidth, viewHeight.toFloat() / imageHeight)
    val left = (viewWidth - imageWidth * scale) / 2f
    val top = (viewHeight - imageHeight * scale) / 2f
    val px = (x - left) / scale
    val py = (y - top) / scale
    if (px < 0f || py < 0f || px >= imageWidth || py >= imageHeight) return null
    return px.toInt() to py.toInt()
}

/**
 * Lightweight, allocation-minimal frame luma and change detection algorithms (pure JVM-testable).
 */
object FrameMath {
    const val GRID_W = 12
    const val GRID_H = 24
    private const val CELL_SAMPLES = 4
    private const val CELL_DELTA = 16
    private const val MIN_CELLS = 3
    private const val PAGE_SHARE = 0.25
    private const val BLACK_SAMPLES = 24
    private const val BLACK_LEVEL = 8

    /** Local tap-spot grid (5x5 samples); at least 2 points must change to count as a local visual delta. */
    const val SPOT_SAMPLES = 5
    const val SPOT_MIN_POINTS = 2

    /** Samples the frame into a [GRID_W]x[GRID_H] luma grid (4x4 supersampled per cell). */
    fun lumaGrid(width: Int, height: Int, pixel: (Int, Int) -> Int): IntArray {
        val out = IntArray(GRID_W * GRID_H)
        val cw = width / GRID_W
        val ch = height / GRID_H
        if (cw == 0 || ch == 0) return out
        for (gy in 0 until GRID_H) {
            for (gx in 0 until GRID_W) {
                var sum = 0L
                for (sy in 0 until CELL_SAMPLES) {
                    for (sx in 0 until CELL_SAMPLES) {
                        val px = gx * cw + sx * cw / CELL_SAMPLES
                        val py = gy * ch + sy * ch / CELL_SAMPLES
                        sum += luma(pixel(px, py))
                    }
                }
                out[gy * GRID_W + gx] = (sum / (CELL_SAMPLES * CELL_SAMPLES)).toInt()
            }
        }
        return out
    }

    /** True if enough cells changed noticeably (ignores blinking cursors / minor ripples). */
    fun differs(a: IntArray?, b: IntArray?): Boolean {
        if (a == null || b == null || a.size != b.size) return false
        return a.indices.count { abs(a[it] - b[it]) > CELL_DELTA } >= MIN_CELLS
    }

    /** True if at least 25% of grid cells shifted (full page navigation or heavy transition). */
    fun pageChanged(a: IntArray?, b: IntArray?): Boolean {
        if (a == null || b == null || a.size != b.size) return false
        return a.indices.count { abs(a[it] - b[it]) > CELL_DELTA } >= a.size * PAGE_SHARE
    }

    /** True if >= 99.5% of evenly sampled pixels have all RGB channels <= [BLACK_LEVEL]. */
    fun isBlack(width: Int, height: Int, pixel: (Int, Int) -> Int): Boolean {
        if (width <= 1 || height <= 1) return false
        var dark = 0
        val total = BLACK_SAMPLES * BLACK_SAMPLES
        for (gy in 0 until BLACK_SAMPLES) {
            for (gx in 0 until BLACK_SAMPLES) {
                val p = pixel(
                    gx * (width - 1) / (BLACK_SAMPLES - 1),
                    gy * (height - 1) / (BLACK_SAMPLES - 1),
                )
                if ((p shr 16 and 0xff) <= BLACK_LEVEL &&
                    (p shr 8 and 0xff) <= BLACK_LEVEL &&
                    (p and 0xff) <= BLACK_LEVEL
                ) {
                    dark++
                }
            }
        }
        return dark * 1000 >= total * 995
    }

    /** Samples a 5x5 luma patch centered at `(x, y)` with width/height = 1/20 of the short side. */
    fun spot(width: Int, height: Int, pixel: (Int, Int) -> Int, x: Int, y: Int): IntArray {
        val half = maxOf(2, minOf(width, height) / 20 / 2)
        val out = IntArray(SPOT_SAMPLES * SPOT_SAMPLES)
        for (sy in 0 until SPOT_SAMPLES) {
            for (sx in 0 until SPOT_SAMPLES) {
                val px = (x - half + sx * half * 2 / (SPOT_SAMPLES - 1)).coerceIn(0, width - 1)
                val py = (y - half + sy * half * 2 / (SPOT_SAMPLES - 1)).coerceIn(0, height - 1)
                out[sy * SPOT_SAMPLES + sx] = luma(pixel(px, py))
            }
        }
        return out
    }

    /** True if at least [SPOT_MIN_POINTS] in the local tap spot shifted significantly. */
    fun spotDiffers(a: IntArray?, b: IntArray?): Boolean {
        if (a == null || b == null || a.size != b.size) return false
        return a.indices.count { abs(a[it] - b[it]) > CELL_DELTA } >= SPOT_MIN_POINTS
    }

    /** True when two consecutive post-action samples both differ from [before] and agree with each other. */
    fun spotSettled(before: IntArray?, first: IntArray?, second: IntArray?): Boolean =
        spotDiffers(before, first) && spotDiffers(before, second) && !spotDiffers(first, second)

    private fun luma(p: Int): Int =
        ((p shr 16 and 0xff) * 3 + (p shr 8 and 0xff) * 6 + (p and 0xff)) / 10
}

/**
 * Monotonic nanosecond freshness guard so screenshots or vision reads after an app launch never
 * return stale pre-launch frames buffered in the [ImageReader].
 */
object FrameFreshness {
    const val FRAME_WAIT_MS = 1_500L
    const val POLL_MS = 60L

    enum class Serve { Fresh, Guarded }

    suspend fun awaitNewFrame(
        nowMs: () -> Long,
        sleep: suspend (Long) -> Unit,
        frameAtNanos: () -> Long?,
        sinceNanos: Long,
        timeoutMs: Long = FRAME_WAIT_MS,
    ): Boolean {
        val deadline = nowMs() + timeoutMs
        while (true) {
            if ((frameAtNanos() ?: 0L) > sinceNanos) return true
            if (nowMs() >= deadline) return false
            sleep(minOf(POLL_MS, (deadline - nowMs()).coerceAtLeast(0L)))
        }
    }

    fun serve(frameAtNanos: () -> Long?, sinceNanos: Long?): Serve = when {
        sinceNanos == null || (frameAtNanos() ?: 0L) > sinceNanos -> Serve.Fresh
        else -> Serve.Guarded
    }
}
