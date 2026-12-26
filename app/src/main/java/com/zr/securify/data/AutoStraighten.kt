package com.zr.securify.data

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A straight edge found in the photo, in canvas pixels. */
data class Segment(val x1: Float, val y1: Float, val x2: Float, val y2: Float) {
    val length: Float get() = hypot(x2 - x1, y2 - y1)
    /** Direction in degrees, 0..180 (0 is level, 90 upright). */
    val angle: Float get() {
        var a = atan2(y2 - y1, x2 - x1) * DEG
        if (a < 0f) a += 180f
        if (a >= 180f) a -= 180f
        return a
    }
}

/** What "Automatic" straightens. */
enum class AutoMode(val label: String) {
    Level("Level"),
    Upright("Upright"),
    Full("Full"),
}

/**
 * Snapseed-style Automatic perspective: finds the long straight edges in
 * the photo (Hough transform on the edges), then searches for the turn and
 * tilt that make upright edges upright and level edges level.
 */
object AutoStraighten {
    /** Finds up to [maxLines] long straight edges in an ARGB picture. */
    fun findSegments(px: IntArray, w: Int, h: Int, maxLines: Int = 40): List<Segment> {
        if (w < 16 || h < 16) return emptyList()
        val raw = FloatArray(w * h)
        for (i in raw.indices) {
            val c = px[i]
            raw[i] = 0.299f * ((c shr 16) and 255) + 0.587f * ((c shr 8) and 255) + 0.114f * (c and 255)
        }
        // A light blur first, so edge directions follow the line rather than its pixel steps.
        val gray = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var sum = 0f; var n = 0
            for (dy in -1..1) {
                val yy = y + dy
                if (yy < 0 || yy >= h) continue
                for (dx in -1..1) {
                    val xx = x + dx
                    if (xx < 0 || xx >= w) continue
                    sum += raw[yy * w + xx]; n++
                }
            }
            gray[y * w + x] = sum / n
        }
        // Sobel edges.
        val mag = FloatArray(w * h)
        val dir = FloatArray(w * h)
        val hist = IntArray(512)
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = y * w + x
                val gx = (gray[i - w + 1] + 2 * gray[i + 1] + gray[i + w + 1]) - (gray[i - w - 1] + 2 * gray[i - 1] + gray[i + w - 1])
                val gy = (gray[i + w - 1] + 2 * gray[i + w] + gray[i + w + 1]) - (gray[i - w - 1] + 2 * gray[i - w] + gray[i - w + 1])
                val m = sqrt(gx * gx + gy * gy)
                mag[i] = m
                var a = atan2(gy, gx) * DEG
                if (a < 0f) a += 180f
                if (a >= 180f) a -= 180f
                dir[i] = a
                hist[(m / 3f).toInt().coerceIn(0, 511)]++
            }
        }
        val total = (w - 2) * (h - 2)
        var acc = 0
        var cut = 511
        for (b in 511 downTo 0) {
            acc += hist[b]
            if (acc >= total * 0.09f) { cut = b; break }
        }
        val threshold = max(60f, cut * 3f)
        // Thin the edges a little: keep a point only if it is the strongest across the edge.
        val ex = ArrayList<Int>()
        for (y in 2 until h - 2) {
            for (x in 2 until w - 2) {
                val i = y * w + x
                val m = mag[i]
                if (m < threshold) continue
                val a = dir[i]
                val (dx, dy) = when {
                    a < 22.5f || a >= 157.5f -> 1 to 0
                    a < 67.5f -> 1 to 1
                    a < 112.5f -> 0 to 1
                    else -> -1 to 1
                }
                if (m < mag[i + dy * w + dx] || m < mag[i - dy * w - dx]) continue
                ex += i
            }
        }
        if (ex.size < 20) return emptyList()

        // Hough votes: each edge point votes near its own normal direction.
        val bins = 360 // 0.5 degree steps
        val diag = ceil(hypot(w.toFloat(), h.toFloat())).toInt()
        val rhoN = 2 * diag + 1
        val votes = IntArray(bins * rhoN)
        val cosT = FloatArray(bins) { cos(Math.toRadians(it * 0.5)).toFloat() }
        val sinT = FloatArray(bins) { sin(Math.toRadians(it * 0.5)).toFloat() }
        for (i in ex) {
            val x = i % w; val y = i / w
            val center = (dir[i] * 2f).roundToInt()
            for (o in -10..10) {
                val t = ((center + o) % bins + bins) % bins
                val rho = (x * cosT[t] + y * sinT[t]).roundToInt() + diag
                votes[t * rhoN + rho]++
            }
        }
        val minVotes = (min(w, h) * 0.1f).toInt().coerceAtLeast(12)
        val minLen = min(w, h) * 0.1f
        val segments = ArrayList<Segment>()
        var tries = 0
        while (segments.size < maxLines && tries < maxLines * 3) {
            tries++
            var best = -1; var bestV = 0
            for (k in votes.indices) if (votes[k] > bestV) { bestV = votes[k]; best = k }
            if (best < 0 || bestV < minVotes) break
            val t = best / rhoN
            val rho = (best % rhoN - diag).toFloat()
            // Clear the neighbourhood so the same line isn't picked twice.
            for (dt in -6..6) {
                val tt = t + dt
                if (tt < 0 || tt >= bins) continue
                for (dr in -10..10) {
                    val rr = best % rhoN + dr
                    if (rr in 0 until rhoN) votes[tt * rhoN + rr] = 0
                }
            }
            val ct = cosT[t]; val st = sinT[t]
            val theta = t * 0.5f
            // The edge points on this line, along it.
            val along = ArrayList<Float>()
            for (i in ex) {
                val x = i % w; val y = i / w
                if (abs(x * ct + y * st - rho) > 1.5f) continue
                var da = abs(dir[i] - theta)
                if (da > 90f) da = 180f - da
                if (da > 12f) continue
                along += -x * st + y * ct
            }
            if (along.size < minVotes / 2) continue
            along.sort()
            var runStart = 0
            var bestA = 0f; var bestB = 0f; var bestLen = 0f
            for (k in 1..along.size) {
                if (k == along.size || along[k] - along[k - 1] > 7f) {
                    val len = along[k - 1] - along[runStart]
                    if (len > bestLen && (k - runStart) >= len * 0.45f) { bestLen = len; bestA = along[runStart]; bestB = along[k - 1] }
                    runStart = k
                }
            }
            if (bestLen < minLen) continue
            val bx = rho * ct; val by = rho * st
            segments += Segment(bx - bestA * st, by + bestA * ct, bx - bestB * st, by + bestB * ct)
        }
        return segments
    }

    private class Line(val s: Segment, val upright: Boolean, val weight: Float)

    private fun classify(segments: List<Segment>): List<Line> = segments.mapNotNull { s ->
        val a = s.angle
        val fromLevel = min(a, 180f - a)
        val fromUpright = abs(a - 90f)
        when {
            fromUpright <= 32f -> Line(s, true, s.length)
            fromLevel <= 28f -> Line(s, false, s.length)
            else -> null
        }
    }

    private fun cost(lines: List<Line>, g: Geometry, w: Float, h: Float, useLevel: Boolean, useUpright: Boolean): Float {
        val m = EditMath.perspective(g, w, h)
        var sum = 0f
        for (l in lines) {
            if (l.upright && !useUpright) continue
            if (!l.upright && !useLevel) continue
            val p = Homography.map(m, l.s.x1, l.s.y1) ?: return Float.MAX_VALUE
            val q = Homography.map(m, l.s.x2, l.s.y2) ?: return Float.MAX_VALUE
            var a = atan2(q.second - p.second, q.first - p.first) * DEG
            if (a < 0f) a += 180f
            if (a >= 180f) a -= 180f
            val dev = if (l.upright) abs(a - 90f) else min(a, 180f - a)
            val capped = min(dev, 9f)
            sum += l.weight * capped * capped
        }
        // A small pull towards no change, so it doesn't twist for nothing.
        val total = lines.sumOf { it.weight.toDouble() }.toFloat()
        sum += total * 0.004f * (abs(g.tiltX) + abs(g.tiltY) + abs(g.rotate) * 0.5f)
        return sum
    }

    /**
     * The turn and tilts that straighten [segments] (found on a canvas of
     * [w] x [h]), on top of [base]'s quarter turns and flips. Null when the
     * photo has too few straight edges to go by.
     */
    fun solve(segments: List<Segment>, w: Float, h: Float, base: Geometry, mode: AutoMode): Geometry? {
        val lines = classify(segments)
        val upright = lines.count { it.upright }
        val level = lines.size - upright
        if (lines.size < 2) return null
        val start = base.withoutPerspective()
        val useTiltY = mode != AutoMode.Level && upright >= 2
        val useTiltX = mode == AutoMode.Full && level >= 2
        val useLevel = level > 0
        val useUpright = upright > 0
        fun g(r: Float, ty: Float, tx: Float) = start.copy(rotate = r, tiltY = ty, tiltX = tx)
        fun c(r: Float, ty: Float, tx: Float) = cost(lines, g(r, ty, tx), w, h, useLevel, useUpright)

        var best = Triple(0f, 0f, 0f)
        var bestC = c(0f, 0f, 0f)
        val rs = (-16..16).map { it.toFloat() }
        val tys = if (useTiltY) (-14..14).map { it * 2.5f } else listOf(0f)
        val txs = if (useTiltX) (-8..8).map { it * 4f } else listOf(0f)
        for (tx in txs) for (ty in tys) for (r in rs) {
            val v = c(r, ty, tx)
            if (v < bestC) { bestC = v; best = Triple(r, ty, tx) }
        }
        // Fine search around the best.
        var step = floatArrayOf(0.5f, if (useTiltY) 1.25f else 0f, if (useTiltX) 2f else 0f)
        repeat(7) {
            var improved = true
            while (improved) {
                improved = false
                for (axis in 0 until 3) {
                    if (step[axis] == 0f) continue
                    for (sign in intArrayOf(-1, 1)) {
                        val cand = when (axis) {
                            0 -> Triple(best.first + sign * step[0], best.second, best.third)
                            1 -> Triple(best.first, best.second + sign * step[1], best.third)
                            else -> Triple(best.first, best.second, best.third + sign * step[2])
                        }
                        if (abs(cand.first) > Geometry.MAX_ROTATE || abs(cand.second) > Geometry.MAX_TILT || abs(cand.third) > Geometry.MAX_TILT) continue
                        val v = c(cand.first, cand.second, cand.third)
                        if (v < bestC - 1e-4f) { bestC = v; best = cand; improved = true }
                    }
                }
            }
            step = floatArrayOf(step[0] / 2f, step[1] / 2f, step[2] / 2f)
        }
        fun r1(v: Float) = (v * 10f).roundToInt() / 10f
        return base.copy(
            rotate = r1(best.first), tiltY = r1(best.second), tiltX = r1(best.third),
            stretchX = 0f, stretchY = 0f, corners = Geometry.NO_CORNERS,
        )
    }

    /** How far, in degrees on average (by length), the segments are from level or upright after [g]. */
    fun residual(segments: List<Segment>, g: Geometry, w: Float, h: Float): Float {
        val lines = classify(segments)
        if (lines.isEmpty()) return 0f
        val m = EditMath.perspective(g, w, h)
        var sum = 0f; var wsum = 0f
        for (l in lines) {
            val p = Homography.map(m, l.s.x1, l.s.y1) ?: continue
            val q = Homography.map(m, l.s.x2, l.s.y2) ?: continue
            var a = atan2(q.second - p.second, q.first - p.first) * DEG
            if (a < 0f) a += 180f
            if (a >= 180f) a -= 180f
            val dev = if (l.upright) abs(a - 90f) else min(a, 180f - a)
            sum += dev * l.weight; wsum += l.weight
        }
        return if (wsum > 0f) sum / wsum else 0f
    }
}
