package com.zr.securify.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * What the photo editor changes in a picture, and the sums behind it. It works the way zrGallery's
 * does, perspective included. No Android here, so the unit tests can run it: core/PhotoDraw draws it.
 *
 * The "source" is the picture the right way up. The "canvas" is the source after the quarter turns and
 * flips, so its size is the source's, swapped for 90 and 270 degrees. Perspective maps the canvas onto
 * itself, and the crop is a part of the canvas.
 */

/** What fills the corners that perspective leaves empty. */
enum class Fill(val label: String) {
    Crop("Crop"),
    Mirror("Mirror"),
    Stretch("Stretch"),
    Blur("Blur"),
    Black("Black"),
    White("White"),
}

/** A part of the canvas, each side 0..1. */
data class Crop(val l: Float = 0f, val t: Float = 0f, val r: Float = 1f, val b: Float = 1f) {
    val w: Float get() = r - l
    val h: Float get() = b - t
    val cx: Float get() = (l + r) / 2f
    val cy: Float get() = (t + b) / 2f
    val isFull: Boolean get() = l <= 0.0005f && t <= 0.0005f && r >= 0.9995f && b >= 0.9995f
    fun clamped(): Crop {
        val nl = l.coerceIn(0f, 1f); val nt = t.coerceIn(0f, 1f)
        return Crop(nl, nt, r.coerceIn(nl, 1f), b.coerceIn(nt, 1f))
    }
}

/**
 * Turns, flips, perspective and crop.
 *
 * [tiltX] turns the photo left or right in depth, [tiltY] leans its top
 * away or towards you, [rotate] turns it flat, [stretchX] and [stretchY]
 * stretch it, and [corners] moves each corner freely (top left, top right,
 * bottom right, bottom left; x then y, as a part of the canvas size).
 */
data class Geometry(
    val rot90: Int = 0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val tiltX: Float = 0f,
    val tiltY: Float = 0f,
    val rotate: Float = 0f,
    val stretchX: Float = 0f,
    val stretchY: Float = 0f,
    val corners: List<Float> = NO_CORNERS,
    val crop: Crop = Crop(),
    /** Width / height the crop keeps, in canvas pixels. 0 is free. */
    val aspect: Float = 0f,
    val fill: Fill = Fill.Mirror,
) {
    val hasPerspective: Boolean
        get() = tiltX != 0f || tiltY != 0f || rotate != 0f || stretchX != 0f || stretchY != 0f || corners.any { it != 0f }

    fun canvasSize(sw: Int, sh: Int): Pair<Int, Int> = if (rot90 % 2 == 1) sh to sw else sw to sh

    /** Same perspective with none of the perspective changes. */
    fun withoutPerspective() = copy(tiltX = 0f, tiltY = 0f, rotate = 0f, stretchX = 0f, stretchY = 0f, corners = NO_CORNERS)

    companion object {
        val NO_CORNERS: List<Float> = List(8) { 0f }
        const val MAX_TILT = 40f
        const val MAX_ROTATE = 45f
        const val MAX_STRETCH = 0.5f
    }
}

/** Light and colour. Each value is -1..1 (sharpen and fade 0..1), and 0 changes nothing. */
data class Tone(
    val exposure: Float = 0f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val saturation: Float = 0f,
    val vibrance: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val fade: Float = 0f,
    val sharpen: Float = 0f,
    val vignette: Float = 0f,
    val filter: String = "none",
    val filterAmount: Float = 1f,
)

/** One slider under Adjust: its name, whether it goes both ways, and the value it stands for. */
enum class Adjustment(val label: String, val get: (Tone) -> Float, val with: (Tone, Float) -> Tone, val twoWay: Boolean = true) {
    EXPOSURE("Exposure", { it.exposure }, { t, v -> t.copy(exposure = v) }),
    BRIGHTNESS("Brightness", { it.brightness }, { t, v -> t.copy(brightness = v) }),
    CONTRAST("Contrast", { it.contrast }, { t, v -> t.copy(contrast = v) }),
    HIGHLIGHTS("Highlights", { it.highlights }, { t, v -> t.copy(highlights = v) }),
    SHADOWS("Shadows", { it.shadows }, { t, v -> t.copy(shadows = v) }),
    SATURATION("Saturation", { it.saturation }, { t, v -> t.copy(saturation = v) }),
    VIBRANCE("Vibrance", { it.vibrance }, { t, v -> t.copy(vibrance = v) }),
    WARMTH("Warmth", { it.warmth }, { t, v -> t.copy(warmth = v) }),
    TINT("Tint", { it.tint }, { t, v -> t.copy(tint = v) }),
    FADE("Fade", { it.fade }, { t, v -> t.copy(fade = v) }, twoWay = false),
    SHARPEN("Sharpen", { it.sharpen }, { t, v -> t.copy(sharpen = v) }, twoWay = false),
    VIGNETTE("Vignette", { it.vignette }, { t, v -> t.copy(vignette = v) }),
}

/** Everything one edit holds. It never changes, so undo simply keeps whole copies. */
data class PhotoEdit(val geometry: Geometry = Geometry(), val tone: Tone = Tone()) {
    val isUnchanged: Boolean get() = copy(geometry = geometry.copy(fill = Fill.Mirror, aspect = 0f), tone = if (tone.filter == "none") tone.copy(filterAmount = 1f) else tone) == PhotoEdit()
}

/** A filter: a colour matrix plus optional tone changes, blended in by strength. */
class FilterPreset(val id: String, val name: String, val matrix: FloatArray, val fade: Float = 0f, val vignette: Float = 0f)

// ---------------------------------------------------------------------------
// 3 x 3 projective maps (row-major, like android.graphics.Matrix values).

object Homography {
    val IDENTITY = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

    /** The map that sends the 4 points [src] (x,y pairs) to [dst]. Null when they are degenerate. */
    fun solve(src: FloatArray, dst: FloatArray): FloatArray? {
        val a = Array(8) { DoubleArray(9) }
        for (i in 0 until 4) {
            val x = src[2 * i].toDouble(); val y = src[2 * i + 1].toDouble()
            val u = dst[2 * i].toDouble(); val v = dst[2 * i + 1].toDouble()
            a[2 * i] = doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y, u)
            a[2 * i + 1] = doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y, v)
        }
        // Gaussian elimination with partial pivoting.
        for (col in 0 until 8) {
            var pivot = col
            for (r in col + 1 until 8) if (abs(a[r][col]) > abs(a[pivot][col])) pivot = r
            if (abs(a[pivot][col]) < 1e-12) return null
            val tmp = a[col]; a[col] = a[pivot]; a[pivot] = tmp
            for (r in 0 until 8) {
                if (r == col) continue
                val f = a[r][col] / a[col][col]
                if (f == 0.0) continue
                for (c in col until 9) a[r][c] -= f * a[col][c]
            }
        }
        val h = FloatArray(9)
        for (i in 0 until 8) h[i] = (a[i][8] / a[i][i]).toFloat()
        h[8] = 1f
        return h
    }

    /** [a] after [b]: a point goes through [b] first. */
    fun concat(a: FloatArray, b: FloatArray): FloatArray {
        val r = FloatArray(9)
        for (i in 0 until 3) for (j in 0 until 3) {
            var s = 0f
            for (k in 0 until 3) s += a[i * 3 + k] * b[k * 3 + j]
            r[i * 3 + j] = s
        }
        return r
    }

    fun invert(m: FloatArray): FloatArray? {
        val a = m[0]; val b = m[1]; val c = m[2]
        val d = m[3]; val e = m[4]; val f = m[5]
        val g = m[6]; val h = m[7]; val i = m[8]
        val det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)
        if (abs(det) < 1e-12f) return null
        val k = 1f / det
        return floatArrayOf(
            (e * i - f * h) * k, (c * h - b * i) * k, (b * f - c * e) * k,
            (f * g - d * i) * k, (a * i - c * g) * k, (c * d - a * f) * k,
            (d * h - e * g) * k, (b * g - a * h) * k, (a * e - b * d) * k,
        )
    }

    /** Maps one point; returns (x, y) or null when it goes behind the horizon. */
    fun map(m: FloatArray, x: Float, y: Float): Pair<Float, Float>? {
        val w = m[6] * x + m[7] * y + m[8]
        if (w <= 1e-6f) return null
        return (m[0] * x + m[1] * y + m[2]) / w to (m[3] * x + m[4] * y + m[5]) / w
    }
}

object EditMath {
    /** The canvas corners (TL, TR, BR, BL) where the photo's corners land after perspective. */
    fun quad(g: Geometry, w: Float, h: Float): FloatArray {
        val focal = max(w, h) * 1.1f
        val a = Math.toRadians(g.tiltY.toDouble())
        val b = Math.toRadians(g.tiltX.toDouble())
        val r = Math.toRadians(g.rotate.toDouble())
        val ca = cos(a); val sa = sin(a); val cb = cos(b); val sb = sin(b); val cr = cos(r); val sr = sin(r)
        val base = floatArrayOf(-w / 2, -h / 2, w / 2, -h / 2, w / 2, h / 2, -w / 2, h / 2)
        val out = FloatArray(8)
        for (i in 0 until 4) {
            val x = base[2 * i] * (1f + g.stretchX).toDouble()
            val y = base[2 * i + 1] * (1f + g.stretchY).toDouble()
            // Lean the top away (tiltY > 0) about the middle line.
            val y1 = y * ca
            val z1 = -y * sa
            // Turn the right side away (tiltX > 0).
            val x2 = x * cb - z1 * sb
            val z2 = x * sb + z1 * cb
            val k = focal / (focal + z2)
            val px = x2 * k
            val py = y1 * k
            val qx = px * cr - py * sr
            val qy = px * sr + py * cr
            out[2 * i] = (qx + w / 2 + g.corners[2 * i] * w).toFloat()
            out[2 * i + 1] = (qy + h / 2 + g.corners[2 * i + 1] * h).toFloat()
        }
        return out
    }

    /** Source (sw x sh) to canvas: the quarter turns and flips. */
    fun orientation(g: Geometry, sw: Float, sh: Float): FloatArray {
        val (cw, ch) = if (g.rot90 % 2 == 1) sh to sw else sw to sh
        val canvas = floatArrayOf(0f, 0f, cw, 0f, cw, ch, 0f, ch)
        val src = floatArrayOf(0f, 0f, sw, 0f, sw, sh, 0f, sh)
        val dst = FloatArray(8)
        val turns = ((g.rot90 % 4) + 4) % 4
        for (i in 0 until 4) {
            val j = (i + turns) % 4
            var x = canvas[2 * j]; var y = canvas[2 * j + 1]
            if (g.flipH) x = cw - x
            if (g.flipV) y = ch - y
            dst[2 * i] = x; dst[2 * i + 1] = y
        }
        return Homography.solve(src, dst) ?: Homography.IDENTITY
    }

    /** Canvas to canvas: the perspective alone. */
    fun perspective(g: Geometry, w: Float, h: Float): FloatArray {
        if (!g.hasPerspective) return Homography.IDENTITY.copyOf()
        val src = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
        return Homography.solve(src, quad(g, w, h)) ?: Homography.IDENTITY.copyOf()
    }

    /** Source pixels to canvas pixels: turns and flips, then perspective. */
    fun full(g: Geometry, sw: Float, sh: Float): FloatArray {
        val (cw, ch) = if (g.rot90 % 2 == 1) sh to sw else sw to sh
        return Homography.concat(perspective(g, cw, ch), orientation(g, sw, sh))
    }

    private fun inside(q: FloatArray, x: Float, y: Float): Boolean {
        var sign = 0
        for (i in 0 until 4) {
            val ax = q[2 * i]; val ay = q[2 * i + 1]
            val bx = q[(2 * i + 2) % 8]; val by = q[(2 * i + 3) % 8]
            val cross = (bx - ax) * (y - ay) - (by - ay) * (x - ax)
            val s = if (cross > 1e-4f) 1 else if (cross < -1e-4f) -1 else 0
            if (s == 0) continue
            if (sign == 0) sign = s else if (s != sign) return false
        }
        return true
    }

    /**
     * The crop actually used. With [Fill.Crop] the crop shrinks about its
     * middle until no empty corner shows.
     */
    fun effectiveCrop(g: Geometry, w: Float, h: Float): Crop {
        val c = g.crop
        if (g.fill != Fill.Crop || !g.hasPerspective) return c
        val q = quad(g, w, h)
        fun fits(s: Float): Boolean {
            val hw = c.w * w * s / 2; val hh = c.h * h * s / 2
            val cx = c.cx * w; val cy = c.cy * h
            return inside(q, cx - hw, cy - hh) && inside(q, cx + hw, cy - hh) &&
                inside(q, cx + hw, cy + hh) && inside(q, cx - hw, cy + hh)
        }
        if (fits(1f)) return c
        var lo = 0f; var hi = 1f
        repeat(22) {
            val mid = (lo + hi) / 2
            if (fits(mid)) lo = mid else hi = mid
        }
        if (lo < 0.05f) return c
        val hw = c.w * lo / 2; val hh = c.h * lo / 2
        return Crop(c.cx - hw, c.cy - hh, c.cx + hw, c.cy + hh)
    }

    /** A crop of [aspect] (canvas pixels w/h) as big as fits, centred on [around]. */
    fun cropForAspect(aspect: Float, w: Float, h: Float, around: Crop = Crop()): Crop {
        if (aspect <= 0f) return around
        val canvasAspect = w / h
        // Parts of the canvas.
        var cw: Float; var chh: Float
        if (aspect > canvasAspect) { cw = 1f; chh = canvasAspect / aspect } else { chh = 1f; cw = aspect / canvasAspect }
        // Keep roughly the old size if it was smaller.
        val k = min(1f, max(around.w / cw, around.h / chh)).coerceAtLeast(0.2f)
        cw *= k; chh *= k
        val cx = around.cx.coerceIn(cw / 2, 1f - cw / 2)
        val cy = around.cy.coerceIn(chh / 2, 1f - chh / 2)
        return Crop(cx - cw / 2, cy - chh / 2, cx + cw / 2, cy + chh / 2)
    }

    /** Turns the canvas a quarter clockwise. The crop goes along; the perspective starts afresh. */
    fun turnClockwise(g: Geometry): Geometry {
        val c = g.crop
        val turned = Crop(1f - c.b, c.l, 1f - c.t, c.r)
        return g.copy(
            rot90 = (g.rot90 + 1) % 4,
            crop = turned,
            // A mirrored picture that turns is mirrored the other way: without this it would turn left.
            flipH = g.flipV, flipV = g.flipH,
            aspect = if (g.aspect > 0f) 1f / g.aspect else g.aspect,
            // Perspective is set up for the old way round; start it fresh.
            tiltX = 0f, tiltY = 0f, stretchX = 0f, stretchY = 0f, corners = Geometry.NO_CORNERS,
        )
    }

    /** The canvas size the saved photo will have, before scaling. */
    fun outputSize(g: Geometry, sw: Int, sh: Int): Pair<Int, Int> {
        val (cw, ch) = g.canvasSize(sw, sh)
        val c = effectiveCrop(g, cw.toFloat(), ch.toFloat())
        return max(1, (c.w * cw).roundToInt()) to max(1, (c.h * ch).roundToInt())
    }
}

// ---------------------------------------------------------------------------
// Colour.

/**
 * Colour matrices in Android's ColorMatrix layout: 4 rows of 5 (r, g, b, a,
 * offset), offsets in 0..255.
 */
object ColorMath {
    fun identity() = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )

    /** [a] after [b]. */
    fun concat(a: FloatArray, b: FloatArray): FloatArray {
        val r = FloatArray(20)
        for (i in 0 until 4) {
            for (j in 0 until 5) {
                var s = 0f
                for (k in 0 until 4) s += a[i * 5 + k] * b[k * 5 + j]
                if (j == 4) s += a[i * 5 + 4]
                r[i * 5 + j] = s
            }
        }
        return r
    }

    fun scale(r: Float, g: Float, b: Float) = floatArrayOf(
        r, 0f, 0f, 0f, 0f,
        0f, g, 0f, 0f, 0f,
        0f, 0f, b, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )

    fun saturation(s: Float): FloatArray {
        val lr = 0.2126f; val lg = 0.7152f; val lb = 0.0722f
        val i = 1f - s
        return floatArrayOf(
            lr * i + s, lg * i, lb * i, 0f, 0f,
            lr * i, lg * i + s, lb * i, 0f, 0f,
            lr * i, lg * i, lb * i + s, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    fun contrast(k: Float, offset: Float = 0f): FloatArray {
        val o = 128f * (1f - k) + offset
        return floatArrayOf(
            k, 0f, 0f, 0f, o,
            0f, k, 0f, 0f, o,
            0f, 0f, k, 0f, o,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    fun blend(m: FloatArray, amount: Float): FloatArray {
        val id = identity()
        return FloatArray(20) { id[it] + (m[it] - id[it]) * amount }
    }

    /** Everything in [t] that a colour matrix can do, plus the filter. */
    fun matrix(t: Tone): FloatArray {
        var m = identity()
        if (t.exposure != 0f) {
            val e = 2f.pow(t.exposure * 1.5f)
            m = concat(scale(e, e, e), m)
        }
        if (t.contrast != 0f || t.brightness != 0f) {
            val k = if (t.contrast >= 0f) 1f + t.contrast * 0.9f else 1f + t.contrast * 0.7f
            m = concat(contrast(k, t.brightness * 70f), m)
        }
        if (t.saturation != 0f) m = concat(saturation(1f + t.saturation), m)
        if (t.warmth != 0f || t.tint != 0f) {
            val w = t.warmth * 0.14f
            val ti = t.tint * 0.1f
            m = concat(scale(1f + w + ti * 0.5f, 1f - ti, 1f - w + ti * 0.5f), m)
        }
        val f = filterById(t.filter)
        if (f != null && t.filterAmount > 0f) m = concat(blend(f.matrix, t.filterAmount), m)
        return m
    }

    private fun clamp8(v: Float): Int = if (v <= 0f) 0 else if (v >= 255f) 255 else (v + 0.5f).toInt()

    private fun smooth(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Applies [t]'s colour work to ARGB [px] in place. The vignette is drawn over it later. */
    fun apply(px: IntArray, w: Int, h: Int, t: Tone) {
        if (t.sharpen > 0f) sharpen(px, w, h, t.sharpen)
        val preset = filterById(t.filter)
        val fade = t.fade + (preset?.fade ?: 0f) * t.filterAmount
        val m = matrix(t)
        val identity = m.contentEquals(identity())
        val curves = t.highlights != 0f || t.shadows != 0f || t.vibrance != 0f || fade != 0f
        if (identity && !curves) return
        val m0 = m[0]; val m1 = m[1]; val m2 = m[2]; val m4 = m[4]
        val m5 = m[5]; val m6 = m[6]; val m7 = m[7]; val m9 = m[9]
        val m10 = m[10]; val m11 = m[11]; val m12 = m[12]; val m14 = m[14]
        val hi = t.highlights; val sh = t.shadows; val vib = t.vibrance
        for (i in px.indices) {
            val c = px[i]
            val a = c ushr 24
            var r = ((c shr 16) and 255).toFloat()
            var g = ((c shr 8) and 255).toFloat()
            var b = (c and 255).toFloat()
            if (!identity) {
                val nr = m0 * r + m1 * g + m2 * b + m4
                val ng = m5 * r + m6 * g + m7 * b + m9
                val nb = m10 * r + m11 * g + m12 * b + m14
                r = nr; g = ng; b = nb
            }
            if (curves) {
                r = r.coerceIn(0f, 255f) / 255f; g = g.coerceIn(0f, 255f) / 255f; b = b.coerceIn(0f, 255f) / 255f
                if (hi != 0f || sh != 0f) {
                    val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    var nl = l
                    if (sh != 0f) {
                        val wgt = 1f - smooth(0f, 0.6f, l)
                        nl += sh * 0.45f * wgt * (if (sh > 0f) (1f - l) * 0.9f + 0.1f else l)
                    }
                    if (hi != 0f) {
                        val wgt = smooth(0.4f, 1f, l)
                        nl += hi * 0.45f * wgt * (if (hi > 0f) (1f - l) else l * 0.9f + 0.1f)
                    }
                    if (l > 0.002f) {
                        val k = nl / l
                        r *= k; g *= k; b *= k
                    } else {
                        r = nl; g = nl; b = nl
                    }
                }
                if (vib != 0f) {
                    val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
                    val sat = mx - mn
                    val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val k = 1f + vib * (1f - sat).coerceIn(0f, 1f) * (if (vib > 0) 1.1f else 1f)
                    r = l + (r - l) * k; g = l + (g - l) * k; b = l + (b - l) * k
                }
                if (fade != 0f) {
                    val lift = 0.11f * fade
                    val k = 1f - 0.2f * fade
                    r = lift + r * k; g = lift + g * k; b = lift + b * k
                }
                r *= 255f; g *= 255f; b *= 255f
            }
            px[i] = (a shl 24) or (clamp8(r) shl 16) or (clamp8(g) shl 8) or clamp8(b)
        }
    }

    /** Unsharp mask with a 3 x 3 box blur. */
    fun sharpen(px: IntArray, w: Int, h: Int, amount: Float) {
        if (w < 3 || h < 3) return
        val src = px.copyOf()
        val k = amount * 1.6f
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                var sr = 0; var sg = 0; var sb = 0
                for (dy in -1..1) {
                    val o = row + dy * w + x
                    for (dx in -1..1) {
                        val c = src[o + dx]
                        sr += (c shr 16) and 255; sg += (c shr 8) and 255; sb += c and 255
                    }
                }
                val c = src[row + x]
                val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
                val nr = r + k * (r - sr / 9f); val ng = g + k * (g - sg / 9f); val nb = b + k * (b - sb / 9f)
                px[row + x] = (c and -0x1000000) or (clamp8(nr) shl 16) or (clamp8(ng) shl 8) or clamp8(nb)
            }
        }
    }

    /**
     * A one-tap fix: brings the middle tones to a pleasant level and
     * stretches the contrast, from the photo's own brightness spread.
     */
    fun autoTone(px: IntArray): Tone {
        val hist = IntArray(256)
        var satSum = 0.0
        val step = max(1, px.size / 200_000)
        var n = 0
        var i = 0
        while (i < px.size) {
            val c = px[i]
            val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
            val l = (0.2126f * r + 0.7152f * g + 0.0722f * b).toInt().coerceIn(0, 255)
            hist[l]++
            satSum += (max(r, max(g, b)) - min(r, min(g, b))) / 255.0
            n++
            i += step
        }
        if (n == 0) return Tone()
        fun pct(p: Float): Int {
            val target = (n * p).toInt()
            var acc = 0
            for (v in 0 until 256) { acc += hist[v]; if (acc >= target) return v }
            return 255
        }
        val lo = pct(0.01f); val hi = pct(0.99f); val mid = pct(0.5f)
        val spread = (hi - lo).coerceAtLeast(16)
        val contrast = ((235f / spread - 1f) / 0.9f).coerceIn(-0.2f, 0.45f)
        val exposure = (ln2(118f / mid.coerceAtLeast(8)) / 1.5f).coerceIn(-0.5f, 0.6f)
        val shadows = if (lo < 12) 0.2f else 0f
        val highlights = if (hi > 248) -0.25f else 0f
        val sat = (satSum / n).toFloat()
        val vibrance = if (sat < 0.25f) 0.25f else 0.1f
        return Tone(
            exposure = round2(exposure), contrast = round2(contrast), shadows = shadows,
            highlights = highlights, vibrance = vibrance,
        )
    }

    private fun ln2(v: Float) = (kotlin.math.ln(v.toDouble()) / kotlin.math.ln(2.0)).toFloat()
    private fun round2(v: Float) = (v * 100).roundToInt() / 100f
}

private fun lum(r: Float, g: Float, b: Float) = floatArrayOf(
    r * 0.2126f, r * 0.7152f, r * 0.0722f, 0f, 0f,
    g * 0.2126f, g * 0.7152f, g * 0.0722f, 0f, 0f,
    b * 0.2126f, b * 0.7152f, b * 0.0722f, 0f, 0f,
    0f, 0f, 0f, 1f, 0f,
)

private fun m(vararg v: Float) = v

val filterPresets: List<FilterPreset> = listOf(
    FilterPreset("vivid", "Vivid", ColorMath.concat(ColorMath.contrast(1.12f), ColorMath.saturation(1.4f))),
    FilterPreset("pop", "Pop", ColorMath.concat(ColorMath.contrast(1.2f, 4f), ColorMath.saturation(1.6f))),
    FilterPreset("warm", "Warm", ColorMath.concat(ColorMath.scale(1.1f, 1.02f, 0.86f), ColorMath.saturation(1.1f))),
    FilterPreset("cool", "Cool", ColorMath.concat(ColorMath.scale(0.9f, 1.0f, 1.12f), ColorMath.contrast(1.05f))),
    FilterPreset("golden", "Golden", ColorMath.concat(ColorMath.contrast(1.08f, 6f), ColorMath.scale(1.14f, 1.04f, 0.8f))),
    FilterPreset(
        "teal", "Teal & orange",
        m(
            1.12f, 0.06f, -0.12f, 0f, 2f,
            -0.04f, 1.02f, 0.04f, 0f, 0f,
            -0.08f, 0.1f, 1.08f, 0f, 6f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
    FilterPreset("lush", "Lush", ColorMath.concat(ColorMath.scale(0.96f, 1.1f, 0.95f), ColorMath.saturation(1.25f))),
    FilterPreset("rose", "Rose", ColorMath.concat(ColorMath.scale(1.1f, 0.96f, 1.04f), ColorMath.contrast(0.96f, 8f)), fade = 0.15f),
    FilterPreset("matte", "Matte", ColorMath.concat(ColorMath.contrast(0.88f), ColorMath.saturation(0.85f)), fade = 0.5f),
    FilterPreset("vintage", "Vintage",
        ColorMath.concat(ColorMath.scale(1.08f, 1.0f, 0.82f), ColorMath.blend(lum(1.07f, 0.95f, 0.78f), 0.45f)), fade = 0.35f, vignette = 0.3f),
    FilterPreset("drama", "Drama", ColorMath.concat(ColorMath.contrast(1.38f), ColorMath.saturation(0.82f)), vignette = 0.35f),
    FilterPreset("portra", "Portra", ColorMath.concat(ColorMath.scale(1.06f, 1.01f, 0.93f), ColorMath.concat(ColorMath.contrast(0.95f, 7f), ColorMath.saturation(1.08f))), fade = 0.18f),
    FilterPreset("chrome", "Chrome", ColorMath.concat(ColorMath.contrast(1.18f), ColorMath.concat(ColorMath.scale(0.99f, 1.01f, 1.03f), ColorMath.saturation(0.78f)))),
    FilterPreset("cyber", "Cyber", ColorMath.concat(ColorMath.contrast(1.15f), m(
        1.1f, -0.05f, 0.18f, 0f, 4f, -0.06f, 0.92f, 0.16f, 0f, 0f, 0.1f, 0.05f, 1.2f, 0f, 10f, 0f, 0f, 0f, 1f, 0f,
    )), vignette = 0.2f),
    FilterPreset("dusk", "Dusk", ColorMath.concat(ColorMath.scale(1.08f, 0.94f, 1.08f), ColorMath.contrast(1.04f, -8f)), fade = 0.1f, vignette = 0.2f),
    FilterPreset("mint", "Mint", ColorMath.concat(ColorMath.scale(0.95f, 1.06f, 1.02f), ColorMath.concat(ColorMath.contrast(0.94f, 9f), ColorMath.saturation(0.9f))), fade = 0.2f),
    FilterPreset("mono", "Mono", lum(1f, 1f, 1f)),
    FilterPreset("noir", "Noir", ColorMath.concat(ColorMath.contrast(1.45f, -6f), lum(1f, 1f, 1f)), vignette = 0.4f),
    FilterPreset("silver", "Silver", ColorMath.concat(ColorMath.contrast(0.92f, 10f), lum(1f, 1f, 1.02f)), fade = 0.25f),
    FilterPreset("sepia", "Sepia", lum(1.07f, 0.95f, 0.78f)),
)

fun filterById(id: String): FilterPreset? = filterPresets.firstOrNull { it.id == id }

/** The vignette a filter adds on top of the slider. */
fun effectiveVignette(t: Tone): Float = (t.vignette + (filterById(t.filter)?.vignette ?: 0f) * t.filterAmount).coerceIn(-1f, 1.2f)

internal val DEG = (180.0 / PI).toFloat()

/** Moving the crop frame. Handles: 0-3 are corners (TL, TR, BR, BL), 4-7 edges (L, T, R, B) and 8 the whole frame. */
object CropDrag {
    /** The crop after dragging [handle] by (dx, dy) canvas parts, keeping the aspect if one is set. */
    fun drag(g: Geometry, handle: Int, dx: Float, dy: Float, cw: Float, ch: Float): Crop {
        val c = g.crop
        val minS = 0.06f
        if (handle == 8) {
            val nx = (c.l + dx).coerceIn(0f, 1f - c.w); val ny = (c.t + dy).coerceIn(0f, 1f - c.h)
            return Crop(nx, ny, nx + c.w, ny + c.h)
        }
        var l = c.l; var t = c.t; var r = c.r; var b = c.b
        when (handle) {
            0 -> { l += dx; t += dy }
            1 -> { r += dx; t += dy }
            2 -> { r += dx; b += dy }
            3 -> { l += dx; b += dy }
            4 -> l += dx
            5 -> t += dy
            6 -> r += dx
            7 -> b += dy
        }
        l = l.coerceIn(0f, c.r - minS); r = r.coerceIn(c.l + minS, 1f)
        t = t.coerceIn(0f, c.b - minS); b = b.coerceIn(c.t + minS, 1f)
        val aspect = if (g.aspect < 0f) cw / ch else g.aspect
        if (aspect <= 0f) return Crop(l, t, r, b)
        // Keep the shape: width leads for corners and side edges, height for top and bottom edges.
        val k = cw / (aspect * ch) // height part per width part
        return when (handle) {
            5, 7 -> {
                var h = b - t
                var w = h / k
                if (w > 1f) { w = 1f; h = w * k }
                val cx = c.cx.coerceIn(w / 2, 1f - w / 2)
                if (handle == 5) Crop(cx - w / 2, b - h, cx + w / 2, b) else Crop(cx - w / 2, t, cx + w / 2, t + h)
            }
            4, 6 -> {
                var w = r - l
                var h = w * k
                if (h > 1f) { h = 1f; w = h / k }
                val cy = c.cy.coerceIn(h / 2, 1f - h / 2)
                if (handle == 4) Crop(r - w, cy - h / 2, r, cy + h / 2) else Crop(l, cy - h / 2, l + w, cy + h / 2)
            }
            else -> {
                var w = r - l
                var h = w * k
                // Keep inside the canvas from the fixed corner.
                val anchorX = if (handle == 0 || handle == 3) c.r else c.l
                val anchorY = if (handle == 0 || handle == 1) c.b else c.t
                val maxW = if (handle == 0 || handle == 3) anchorX else 1f - anchorX
                val maxH = if (handle == 0 || handle == 1) anchorY else 1f - anchorY
                if (w > maxW) { w = maxW; h = w * k }
                if (h > maxH) { h = maxH; w = h / k }
                val nl = if (handle == 0 || handle == 3) anchorX - w else anchorX
                val nt = if (handle == 0 || handle == 1) anchorY - h else anchorY
                Crop(nl, nt, nl + w, nt + h)
            }
        }.clamped()
    }

}
