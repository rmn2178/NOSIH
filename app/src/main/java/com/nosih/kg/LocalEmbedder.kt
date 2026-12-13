package com.nosih.kg

import kotlin.math.sqrt

/**
 * Deterministic, zero-network on-device embedding engine.
 * Combines signed word unigrams, character 3-grams (for multilingual/Indic/Korean morphology),
 * and bigram features into an L2-normalized dense float32 vector.
 *
 * Hot-path design:
 * - Zero intermediate `String`, `List<String>`, `Regex`, or `ByteBuffer` heap allocations per query:
 *   token spans are scanned directly on [CharSequence] indices and streamed into 32-bit FNV-1a
 *   hashes bit-compatible with previously persisted SQLite `memory_vectors`.
 * - 4-way unrolled primitive [FloatArray] dot-product & norm loops eliminate boxing and per-element
 *   branching for sub-millisecond vector scoring.
 */
object LocalEmbedder {
    const val DEFAULT_DIM = 128

    private const val FNV_OFFSET_BASIS = 0x811C9DC5.toInt()
    private const val FNV_PRIME = 0x01000193

    // Precomputed FNV-1a seeds for "w:", "g:", and "b:" feature namespaces.
    private val FNV_SEED_WORD = fnv1aChar(fnv1aChar(FNV_OFFSET_BASIS, 'w'), ':')
    private val FNV_SEED_GRAM = fnv1aChar(fnv1aChar(FNV_OFFSET_BASIS, 'g'), ':')
    private val FNV_SEED_BIGRAM = fnv1aChar(fnv1aChar(FNV_OFFSET_BASIS, 'b'), ':')

    private const val WORD_WEIGHT = 1.5f
    private const val GRAM_WEIGHT = 0.45f
    private const val BIGRAM_WEIGHT = 1.1f

    fun embed(text: String, dim: Int = DEFAULT_DIM): FloatArray {
        require(dim > 0) { "Embedding dimension must be positive, got $dim" }
        return embedInto(text, FloatArray(dim))
    }

    /**
     * Zero-allocation variant that writes the L2-normalized embedding directly into a caller-supplied
     * [out] buffer, scanning [CharSequence] index spans without creating token Strings or Lists.
     */
    fun embedInto(text: CharSequence, out: FloatArray): FloatArray {
        val dim = out.size
        require(dim > 0) { "Embedding dimension must be positive, got $dim" }
        out.fill(0f)

        val len = text.length
        if (len == 0) return out

        var prevStart = -1
        var prevEnd = -1
        var hasFeatures = false
        var i = 0

        while (i < len) {
            while (i < len && !text[i].isLetterOrDigit()) i++
            if (i >= len) break
            val start = i
            while (i < len && text[i].isLetterOrDigit()) i++
            val end = i
            val tokLen = end - start
            if (tokLen < 2) continue

            hasFeatures = true

            // 1. Signed word unigram: "w:<tok>"
            val wordHash = fnv1aSpanLower(FNV_SEED_WORD, text, start, end)
            accumulateHash(out, dim, wordHash, WORD_WEIGHT)

            // 2. Signed character 3-grams over virtual padded "^<tok>$" without allocating Strings.
            if (tokLen >= 3) {
                for (j in 0 until tokLen) {
                    val c0 = if (j == 0) '^' else text[start + j - 1].lowercaseChar()
                    val c1 = text[start + j].lowercaseChar()
                    val c2 = if (j == tokLen - 1) '$' else text[start + j + 1].lowercaseChar()
                    var gh = fnv1aChar(FNV_SEED_GRAM, c0)
                    gh = fnv1aChar(gh, c1)
                    gh = fnv1aChar(gh, c2)
                    accumulateHash(out, dim, gh, GRAM_WEIGHT)
                }
            }

            // 3. Signed word bigram: "b:<prevTok>|<tok>"
            if (prevStart >= 0) {
                var bh = fnv1aSpanLower(FNV_SEED_BIGRAM, text, prevStart, prevEnd)
                bh = fnv1aChar(bh, '|')
                bh = fnv1aSpanLower(bh, text, start, end)
                accumulateHash(out, dim, bh, BIGRAM_WEIGHT)
            }

            prevStart = start
            prevEnd = end
        }

        return if (hasFeatures) normalizeInPlace(out) else out
    }

    /**
     * Computes true L2-normalized cosine similarity via a 4-way unrolled primitive loop in double
     * precision so both unit and non-unit vectors are handled accurately with zero boxing and
     * complete NaN/Inf safety.
     */
    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        val n = a.size
        if (n != b.size || n == 0) return 0f

        var dot0 = 0.0
        var dot1 = 0.0
        var dot2 = 0.0
        var dot3 = 0.0
        var normA0 = 0.0
        var normA1 = 0.0
        var normB0 = 0.0
        var normB1 = 0.0

        var i = 0
        val limit = n and 3.inv()
        while (i < limit) {
            val a0 = a[i].toDouble()
            val b0 = b[i].toDouble()
            val a1 = a[i + 1].toDouble()
            val b1 = b[i + 1].toDouble()
            val a2 = a[i + 2].toDouble()
            val b2 = b[i + 2].toDouble()
            val a3 = a[i + 3].toDouble()
            val b3 = b[i + 3].toDouble()

            dot0 += a0 * b0
            dot1 += a1 * b1
            dot2 += a2 * b2
            dot3 += a3 * b3

            normA0 += a0 * a0 + a1 * a1
            normA1 += a2 * a2 + a3 * a3
            normB0 += b0 * b0 + b1 * b1
            normB1 += b2 * b2 + b3 * b3
            i += 4
        }

        var dot = (dot0 + dot1) + (dot2 + dot3)
        var normA = normA0 + normA1
        var normB = normB0 + normB1

        while (i < n) {
            val va = a[i].toDouble()
            val vb = b[i].toDouble()
            dot += va * vb
            normA += va * va
            normB += vb * vb
            i++
        }

        // Any NaN/Inf in either input propagates to non-finite normA or normB (squares are >= 0).
        if (!dot.isFinite() || !normA.isFinite() || !normB.isFinite()) return 0f
        val denom = sqrt(normA * normB)
        if (!denom.isFinite() || denom <= 1e-12) return 0f
        val sim = (dot / denom).toFloat()
        return if (sim.isFinite()) sim.coerceIn(-1f, 1f) else 0f
    }

    /**
     * 4-way unrolled primitive dot product for pre-normalized unit vectors.
     */
    fun dotProduct(a: FloatArray, b: FloatArray): Float {
        val n = a.size
        if (n != b.size || n == 0) return 0f
        var s0 = 0.0
        var s1 = 0.0
        var s2 = 0.0
        var s3 = 0.0
        var i = 0
        val limit = n and 3.inv()
        while (i < limit) {
            s0 += a[i].toDouble() * b[i].toDouble()
            s1 += a[i + 1].toDouble() * b[i + 1].toDouble()
            s2 += a[i + 2].toDouble() * b[i + 2].toDouble()
            s3 += a[i + 3].toDouble() * b[i + 3].toDouble()
            i += 4
        }
        var sum = (s0 + s1) + (s2 + s3)
        while (i < n) {
            sum += a[i].toDouble() * b[i].toDouble()
            i++
        }
        return if (sum.isFinite()) sum.toFloat() else 0f
    }

    /**
     * Zero-allocation cosine similarity directly between a query vector and a raw little-endian
     * float32 SQLite BLOB, avoiding per-row [FloatArray] and `ByteBuffer` allocations during scans.
     */
    fun cosineSimilarityBytes(query: FloatArray, bytes: ByteArray): Float {
        val n = query.size
        if (n == 0 || bytes.size != (n shl 2)) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        var o = 0
        for (i in 0 until n) {
            val va = query[i].toDouble()
            val bits = (bytes[o].toInt() and 0xFF) or
                ((bytes[o + 1].toInt() and 0xFF) shl 8) or
                ((bytes[o + 2].toInt() and 0xFF) shl 16) or
                ((bytes[o + 3].toInt() and 0xFF) shl 24)
            val vbFloat = Float.fromBits(bits)
            val vb = if (vbFloat.isFinite()) vbFloat.toDouble() else 0.0
            dot += va * vb
            normA += va * va
            normB += vb * vb
            o += 4
        }
        if (!dot.isFinite() || !normA.isFinite() || !normB.isFinite()) return 0f
        val denom = sqrt(normA * normB)
        if (!denom.isFinite() || denom <= 1e-12) return 0f
        val sim = (dot / denom).toFloat()
        return if (sim.isFinite()) sim.coerceIn(-1f, 1f) else 0f
    }

    fun toBytes(vector: FloatArray): ByteArray {
        val out = ByteArray(vector.size shl 2)
        var o = 0
        for (i in vector.indices) {
            val v = vector[i]
            val bits = if (v.isFinite()) v.toRawBits() else 0
            out[o] = bits.toByte()
            out[o + 1] = (bits ushr 8).toByte()
            out[o + 2] = (bits ushr 16).toByte()
            out[o + 3] = (bits ushr 24).toByte()
            o += 4
        }
        return out
    }

    fun fromBytes(bytes: ByteArray): FloatArray {
        val count = bytes.size ushr 2
        if (count <= 0) return FloatArray(0)
        val out = FloatArray(count)
        var o = 0
        for (i in 0 until count) {
            val bits = (bytes[o].toInt() and 0xFF) or
                ((bytes[o + 1].toInt() and 0xFF) shl 8) or
                ((bytes[o + 2].toInt() and 0xFF) shl 16) or
                ((bytes[o + 3].toInt() and 0xFF) shl 24)
            val v = Float.fromBits(bits)
            out[i] = if (v.isFinite()) v else 0f
            o += 4
        }
        return out
    }

    private fun accumulateHash(vec: FloatArray, dim: Int, h1: Int, weight: Float) {
        // Exact FNV-1a continuation for "$feature#sign" without allocating a String.
        var h2 = fnv1aChar(h1, '#')
        h2 = fnv1aChar(h2, 's')
        h2 = fnv1aChar(h2, 'i')
        h2 = fnv1aChar(h2, 'g')
        h2 = fnv1aChar(h2, 'n')
        val idx = (h1 and 0x7FFFFFFF) % dim
        vec[idx] += if ((h2 and 1) == 0) weight else -weight
    }

    private fun normalizeInPlace(vec: FloatArray): FloatArray {
        val n = vec.size
        var s0 = 0.0
        var s1 = 0.0
        var s2 = 0.0
        var s3 = 0.0
        var i = 0
        val limit = n and 3.inv()
        while (i < limit) {
            val v0 = vec[i].toDouble()
            val v1 = vec[i + 1].toDouble()
            val v2 = vec[i + 2].toDouble()
            val v3 = vec[i + 3].toDouble()
            s0 += v0 * v0
            s1 += v1 * v1
            s2 += v2 * v2
            s3 += v3 * v3
            i += 4
        }
        var normSq = (s0 + s1) + (s2 + s3)
        while (i < n) {
            val v = vec[i].toDouble()
            normSq += v * v
            i++
        }
        val norm = sqrt(normSq)
        if (norm.isFinite() && norm > 1e-8) {
            val inv = (1.0 / norm).toFloat()
            for (k in 0 until n) {
                val scaled = vec[k] * inv
                vec[k] = if (scaled.isFinite()) scaled else 0f
            }
        } else {
            vec.fill(0f)
        }
        return vec
    }

    /** Streams a lowercased [CharSequence] index span `[start, end)` into a 32-bit FNV-1a state. */
    private fun fnv1aSpanLower(seed: Int, text: CharSequence, start: Int, end: Int): Int {
        var hash = seed
        for (k in start until end) {
            hash = (hash xor text[k].lowercaseChar().code) * FNV_PRIME
        }
        return hash
    }

    /** Single-character 32-bit FNV-1a transition. */
    private fun fnv1aChar(seed: Int, ch: Char): Int = (seed xor ch.code) * FNV_PRIME
}
