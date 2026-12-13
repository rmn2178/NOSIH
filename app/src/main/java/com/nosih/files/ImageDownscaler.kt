package com.nosih.files

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Size math for attached images: they are sent with the long edge at most [MAX_EDGE] px, as JPEG
 * [JPEG_QUALITY]%. Pure, so the Android decoding around it stays thin.
 */
object ImageDownscaler {
    const val MAX_EDGE = 1280
    const val JPEG_QUALITY = 80

    /**
     * The size that fits [width]×[height] into a [maxEdge] square, keeping the aspect ratio. Smaller images keep
     * their size unless [upscale] (a PDF page given in points). Each side is at least 1.
     */
    fun targetSize(width: Int, height: Int, maxEdge: Int = MAX_EDGE, upscale: Boolean = false): Pair<Int, Int> {
        val safeMax = maxEdge.coerceAtLeast(1)
        val longest = max(width, height)
        if (longest <= 0) return 1 to 1
        if (longest <= safeMax && !upscale) return width.coerceAtLeast(1) to height.coerceAtLeast(1)
        val f = safeMax.toDouble() / longest
        return (width * f).roundToInt().coerceIn(1, safeMax) to (height * f).roundToInt().coerceIn(1, safeMax)
    }

    /** The largest power-of-two decode sample size whose result still has a long edge of at least [minLongEdge]. */
    fun sampleSize(width: Int, height: Int, minLongEdge: Int): Int {
        val longest = max(width, height)
        if (longest <= 0 || minLongEdge <= 0) return 1
        var sample = 1
        while (sample <= Int.MAX_VALUE / 2 && longest / (sample * 2) >= minLongEdge) sample *= 2
        return sample
    }
}
