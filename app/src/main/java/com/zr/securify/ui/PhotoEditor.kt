package com.zr.securify.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Details
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Vignette
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.zr.securify.core.PhotoDraw
import com.zr.securify.core.PhotoFormat
import com.zr.securify.core.PhotoSource
import com.zr.securify.data.Adjustment
import com.zr.securify.data.AutoMode
import com.zr.securify.data.AutoStraighten
import com.zr.securify.data.ColorMath
import com.zr.securify.data.Crop
import com.zr.securify.data.CropDrag
import com.zr.securify.data.EditMath
import com.zr.securify.data.Fill
import com.zr.securify.data.FolderPath
import com.zr.securify.data.Geometry
import com.zr.securify.data.PhotoEdit
import com.zr.securify.data.Tone
import com.zr.securify.data.filterPresets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** Longest side of the copy that's worked on. The saved picture is made from the original. */
private const val PREVIEW_PX = 1800

/** What came out of the editor: a new file, or null when the picture itself was changed. */
class PhotoSaved(val copy: ViewerItem?)

/**
 * Opens the editor. [id] is the file it came from, as the downloads know it, or null for a picture that's
 * only on a page. Answers with what was saved, or null when nothing was.
 */
suspend fun AppState.editPhoto(source: PhotoSource, id: String?): PhotoSaved? = ui.screen(Enter.FADE) { PhotoEditor(source, id) }

/** Edits a picture from the downloads or the phone's files. */
suspend fun AppState.editFile(d: Map<String, Any?>): PhotoSaved? {
    val name = d["name"] as? String ?: "Picture"
    val path = d["path"] as? String
    val source = if (path != null) PhotoSource(name, file = File(path)) else {
        val bytes = withContext(Dispatchers.IO) { runCatching { activity.contentResolver.openInputStream(android.net.Uri.parse(d["uri"] as String))?.use { it.readBytes() } }.getOrNull() }
        if (bytes == null) { ui.notify("Couldn't open this picture", Icons.Rounded.ReportProblem, tone = NoticeTone.BAD); return null }
        PhotoSource(name, bytes = bytes)
    }
    return editPhoto(source, d["id"] as String)
}

/** Undo and redo, over whole copies of the edit. */
private class EditSteps {
    private val all = mutableStateListOf(PhotoEdit())
    private var at by mutableIntStateOf(0)
    val now get() = all[at]
    val canUndo get() = at > 0
    val canRedo get() = at < all.lastIndex
    fun add(e: PhotoEdit) {
        if (e == now) return
        while (all.lastIndex > at) all.removeAt(all.lastIndex)
        all.add(e)
        if (all.size > 80) all.removeAt(0)
        at = all.lastIndex
    }
    fun undo() { if (canUndo) at-- }
    fun redo() { if (canRedo) at++ }
}

private enum class EditTool(val label: String, val icon: ImageVector) {
    CROP("Crop", Icons.Rounded.Crop),
    PERSPECTIVE("Perspective", PerspectiveIcon),
    ADJUST("Adjust", Icons.Rounded.Tune),
    LOOKS("Looks", Icons.Rounded.AutoAwesome),
}

/** What a drag on the picture does while the Perspective tool is open. */
private enum class Lean { TILT, ROTATE, SCALE, FREE, AUTO, FILL }

private val aspects = listOf(
    "Free" to 0f, "Original" to -1f, "Square" to 1f, "4:5" to 0.8f, "3:4" to 0.75f, "2:3" to 2f / 3f,
    "9:16" to 9f / 16f, "16:9" to 16f / 9f, "3:2" to 1.5f, "4:3" to 4f / 3f, "5:4" to 1.25f,
)

private val Adjustment.icon get() = when (this) {
    Adjustment.EXPOSURE -> Icons.Rounded.Exposure
    Adjustment.BRIGHTNESS -> Icons.Rounded.LightMode
    Adjustment.CONTRAST -> Icons.Rounded.Contrast
    Adjustment.HIGHLIGHTS -> Icons.Rounded.WbSunny
    Adjustment.SHADOWS -> Icons.Rounded.DarkMode
    Adjustment.SATURATION -> Icons.Rounded.Palette
    Adjustment.VIBRANCE -> Icons.Rounded.ColorLens
    Adjustment.WARMTH -> Icons.Rounded.Thermostat
    Adjustment.TINT -> Icons.Rounded.Gradient
    Adjustment.FADE -> Icons.Rounded.Opacity
    Adjustment.SHARPEN -> Icons.Rounded.Details
    Adjustment.VIGNETTE -> Icons.Rounded.Vignette
}

private fun degrees(v: Float) = String.format(Locale.getDefault(), "%.1f°", if (kotlin.math.abs(v) < 0.05f) 0f else v)
private fun tenth(v: Float) = (v * 10).roundToInt() / 10f

/**
 * The picture editor: crop, turn and straighten, perspective (Tilt, Rotate, Scale, Free, Automatic and
 * Fill, as in zrGallery), light and colour, and ready-made looks.
 */
@Composable
private fun OverlayScope.PhotoEditor(source: PhotoSource, id: String?) {
    val app = LocalApp.current
    val ui = app.ui
    val cache = LocalContext.current.cacheDir
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val steps = remember { EditSteps() }
    // The edit while a finger is still changing it.
    var live by remember { mutableStateOf<PhotoEdit?>(null) }
    val edit = live ?: steps.now
    val g = edit.geometry

    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var moves by remember { mutableStateOf(false) }
    var toned by remember { mutableStateOf<Bitmap?>(null) }
    var blur by remember { mutableStateOf<Bitmap?>(null) }
    // The two pictures are drawn on in turn, so this is what says there's something new in one.
    var drawn by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var comparing by remember { mutableStateOf(false) }

    var tool by remember { mutableStateOf(EditTool.CROP) }
    var lean by remember { mutableStateOf(Lean.TILT) }
    var adjusting by remember { mutableStateOf(Adjustment.EXPOSURE) }
    var lines by remember { mutableStateOf(true) }
    var looks by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var box by remember { mutableStateOf(IntSize.Zero) }

    fun change(e: PhotoEdit) { live = e }
    fun change(n: Geometry) = change(edit.copy(geometry = n))
    fun change(n: Tone) = change(edit.copy(tone = n))
    fun done() { live?.let { steps.add(it) }; live = null }
    fun set(e: PhotoEdit) { live = null; steps.add(e) }
    fun set(n: Geometry) = set(edit.copy(geometry = n))
    fun set(n: Tone) = set(edit.copy(tone = n))
    fun bad(text: String, detail: String? = null) = ui.notify(text, Icons.Rounded.ReportProblem, tone = NoticeTone.BAD, detail = detail)

    LaunchedEffect(source) {
        try {
            val d = PhotoDraw.decode(source, maxLong = PREVIEW_PX)
            moves = d.moves
            photo = d.bitmap
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            failed = true
        }
    }
    // Colours are worked out off the main thread, whenever one of them changes. Crop and perspective are only drawn.
    LaunchedEffect(photo) {
        val b = photo ?: return@LaunchedEffect
        val two = arrayOf(b.copy(Bitmap.Config.ARGB_8888, true), b.copy(Bitmap.Config.ARGB_8888, true))
        var next = 0
        // The vignette is drawn on top, so its slider needn't redo the rest.
        snapshotFlow { (live ?: steps.now).tone.copy(vignette = 0f) }.distinctUntilChanged().collectLatest { tone ->
            val target = two[next]
            blur = withContext(Dispatchers.Default) {
                android.graphics.Canvas(target).drawBitmap(b, 0f, 0f, android.graphics.Paint().apply { blendMode = android.graphics.BlendMode.SRC })
                PhotoDraw.develop(target, tone)
                PhotoDraw.blurSeed(target)
            }
            toned = target
            next = 1 - next
            drawn++
        }
    }
    LaunchedEffect(photo, tool) {
        val b = photo ?: return@LaunchedEffect
        if (tool != EditTool.LOOKS || looks.isNotEmpty()) return@LaunchedEffect
        looks = withContext(Dispatchers.Default) {
            val k = 200f / max(b.width, b.height)
            val small = Bitmap.createScaledBitmap(b, max(1, (b.width * k).roundToInt()), max(1, (b.height * k).roundToInt()), true)
            (listOf("none") + filterPresets.map { it.id }).map { look -> small.copy(Bitmap.Config.ARGB_8888, true).also { PhotoDraw.develop(it, Tone(filter = look)) }.asImageBitmap() }
        }
    }

    fun leave() {
        if (busy != null) return
        if (steps.now.isUnchanged) return close()
        scope.launch { if (ui.confirm("Leave without saving?", "Your changes will be lost", "Leave", "Keep editing", danger = true)) close() }
    }
    // An unchanged picture needs no question, so there Back follows the finger as on any other screen.
    BackHandler((busy != null || !edit.isUnchanged) && ui.topIsScreen) { leave() }

    fun save() = scope.launch {
        val format = PhotoFormat.of(source.mime)
        val replace = ui.dialog<Boolean>(tapOutside = true) {
            SaveCard(source.name, still = moves, canReplace = id != null && format.mime == source.mime && !moves, inDownloads = id == null) { close(it) }
        } ?: return@launch
        if (replace && !ui.confirm("Replace the original?", "It can't be brought back", "Replace", danger = true, icon = Icons.Rounded.SwapHoriz)) return@launch
        busy = "Saving"
        val made = File(cache, "edit-${System.nanoTime()}.${format.ext}")
        try {
            val out = PhotoDraw.export(source, steps.now, format)
            PhotoDraw.write(source, out, format, made)
            out.recycle()
            if (replace) {
                if (app.model.native.call("photoReplace", mapOf("id" to id, "made" to made.path)) == true) {
                    ui.notify("Picture replaced", Icons.Rounded.SwapHoriz, tone = NoticeTone.GOOD)
                    close(PhotoSaved(null))
                } else bad("Couldn't change this picture", "Save a copy instead")
            } else {
                val base = FolderPath.clean(source.name.substringBeforeLast('.')) ?: "Picture"
                val got = app.model.native.call("photoSave", mapOf("id" to id, "made" to made.path, "name" to "${base}_edited.${format.ext}", "mime" to format.mime)) as? Map<*, *>
                if (got != null) {
                    ui.notify("Saved a copy", Icons.Rounded.AddPhotoAlternate, tone = NoticeTone.GOOD, detail = got["name"] as String)
                    close(PhotoSaved(ViewerItem(got["id"] as String, got["name"] as String, got["path"] as String)))
                } else bad("Couldn't save this picture")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: OutOfMemoryError) {
            bad("This picture is too big to save")
        } catch (e: Exception) {
            com.zr.securify.Diag.error("photo", "Saving an edited picture failed", e)
            bad("Couldn't save this picture")
        } finally {
            made.delete()
            busy = null
        }
    }

    fun straighten(mode: AutoMode) {
        val b = photo ?: return
        scope.launch {
            busy = "Finding straight lines"
            val was = steps.now
            val found = withContext(Dispatchers.Default) {
                // Looked at the way it's turned now, and small.
                val base = was.geometry.withoutPerspective()
                val (cw, ch) = base.canvasSize(b.width, b.height)
                val k = 640f / max(cw, ch)
                val w = max(16, (cw * k).roundToInt()); val h = max(16, (ch * k).roundToInt())
                val small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                android.graphics.Canvas(small).apply { scale(w / cw.toFloat(), h / ch.toFloat()); PhotoDraw.geometry(this, b, base, null) }
                val px = IntArray(w * h)
                small.getPixels(px, 0, w, 0, 0, w, h)
                AutoStraighten.solve(AutoStraighten.findSegments(px, w, h), w.toFloat(), h.toFloat(), was.geometry, mode)
            }
            busy = null
            if (found == null) ui.notify("No straight lines to go by", Icons.Rounded.Straighten) else set(was.copy(geometry = found))
        }
    }

    val b = photo
    val (cwI, chI) = if (b != null) g.canvasSize(b.width, b.height) else 1 to 1
    val cw = cwI.toFloat(); val ch = chI.toFloat()
    val crop = EditMath.effectiveCrop(g, cw, ch)
    // These two show the whole picture with a frame on it, the others only what's inside the frame.
    val framing = tool == EditTool.CROP || tool == EditTool.PERSPECTIVE
    val pad = with(density) { (if (framing) 22.dp else 6.dp).toPx() }
    val map = if (comparing && b != null) ViewMap(b.width.toFloat(), b.height.toFloat(), Crop(), box.width.toFloat(), box.height.toFloat(), pad)
    else ViewMap(cw, ch, if (framing) Crop() else crop, box.width.toFloat(), box.height.toFloat(), pad)
    val editNow by rememberUpdatedState(edit)
    val mapNow by rememberUpdatedState(map)
    val accent = MaterialTheme.colorScheme.primary

    EditorFrame(
        steps, live != null, source.name,
        canSave = b != null && !edit.isUnchanged && busy == null,
        onBack = { leave() }, onReset = { set(PhotoEdit()) }, onCompare = { comparing = it }, onSave = { save() },
        tool = tool, onTool = { done(); tool = it }, busy = busy ?: if (b == null && !failed) "Opening" else null,
        preview = {
            if (failed) EmptyState(Icons.Rounded.BrokenImage, "Couldn't open this picture")
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "Picture" }.onSizeChanged { box = it }.pointerInput(b, tool, lean, adjusting) {
                    if (b == null) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val start = editNow
                        val sg = start.geometry
                        val m = mapNow
                        val handle = if (tool == EditTool.CROP) cropHandleAt(sg.crop, m, down.position, 28.dp.toPx()) else -1
                        val corner = if (tool != EditTool.PERSPECTIVE || lean != Lean.FREE) -1
                        else EditMath.quad(sg, m.cw, m.ch).let { q -> (0..3).minBy { (m.toView(q[2 * it], q[2 * it + 1]) - down.position).getDistance() } }
                        var total = Offset.Zero
                        var moved = false
                        while (true) {
                            val pressed = awaitPointerEvent().changes.filter { it.pressed }
                            val c = pressed.firstOrNull { it.id == down.id } ?: break
                            total += c.positionChange()
                            if (total.getDistance() > viewConfiguration.touchSlop) moved = true
                            if (!moved || busy != null) continue
                            c.consume()
                            val x = total.x / size.width; val y = total.y / size.height
                            // The same in parts of the picture.
                            val px = total.x / (m.s * m.cw); val py = total.y / (m.s * m.ch)
                            when (tool) {
                                EditTool.CROP -> if (handle >= 0) change(start.copy(geometry = sg.copy(crop = CropDrag.drag(sg, handle, px, py, m.cw, m.ch))))
                                EditTool.PERSPECTIVE -> when (lean) {
                                    Lean.TILT -> sg.copy(
                                        tiltX = tenth(sg.tiltX + x * 60f).coerceIn(-Geometry.MAX_TILT, Geometry.MAX_TILT),
                                        tiltY = tenth(sg.tiltY - y * 60f).coerceIn(-Geometry.MAX_TILT, Geometry.MAX_TILT),
                                    )
                                    Lean.ROTATE -> sg.copy(rotate = tenth(sg.rotate + x * 40f).coerceIn(-Geometry.MAX_ROTATE, Geometry.MAX_ROTATE))
                                    Lean.SCALE -> sg.copy(
                                        stretchX = (sg.stretchX + x * 0.8f).coerceIn(-Geometry.MAX_STRETCH, Geometry.MAX_STRETCH),
                                        stretchY = (sg.stretchY - y * 0.8f).coerceIn(-Geometry.MAX_STRETCH, Geometry.MAX_STRETCH),
                                    )
                                    Lean.FREE -> sg.copy(corners = sg.corners.toMutableList().also {
                                        it[2 * corner] = (it[2 * corner] + px).coerceIn(-0.5f, 0.5f)
                                        it[2 * corner + 1] = (it[2 * corner + 1] + py).coerceIn(-0.5f, 0.5f)
                                    })
                                    else -> null
                                }?.let { change(start.copy(geometry = it)) }
                                EditTool.ADJUST -> change(start.copy(tone = adjusting.with(start.tone, (adjusting.get(start.tone) + x * 1.4f).coerceIn(if (adjusting.twoWay) -1f else 0f, 1f))))
                                EditTool.LOOKS -> {}
                            }
                        }
                        if (moved) done()
                    }
                },
            ) {
                @Suppress("UNUSED_EXPRESSION") drawn
                val picture = (if (comparing) b else toned) ?: return@Canvas
                drawIntoCanvas { on ->
                    val c = on.nativeCanvas
                    c.save()
                    c.translate(map.ox, map.oy)
                    c.scale(map.s, map.s)
                    c.translate(-map.region.l * map.cw, -map.region.t * map.ch)
                    c.clipRect(map.region.l * map.cw, map.region.t * map.ch, map.region.r * map.cw, map.region.b * map.ch)
                    PhotoDraw.draw(c, picture, if (comparing) PhotoEdit() else edit, blur)
                    c.restore()
                }
                if (framing && !comparing) {
                    frame(map, crop, if (tool == EditTool.CROP) 3 else if (lines) 8 else 0, handles = tool == EditTool.CROP)
                    if (tool == EditTool.PERSPECTIVE && lean == Lean.FREE) corners(map, EditMath.quad(g, cw, ch), accent)
                }
            }
        },
    ) {
        if (b == null) return@EditorFrame
        when (tool) {
            EditTool.CROP -> {
                TileRow {
                    for ((label, a) in aspects) {
                        val ratio = if (a < 0f) cw / ch else a
                        EditTile(label, g.aspect == a, onClick = { set(g.copy(aspect = a, crop = if (a == 0f) g.crop else EditMath.cropForAspect(ratio, cw, ch, g.crop))) }) { AspectShape(ratio, g.aspect == a) }
                    }
                }
                TileRow {
                    EditTile(Icons.Rounded.Rotate90DegreesCw, "Turn") { set(EditMath.turnClockwise(g)) }
                    EditTile(Icons.Rounded.Flip, "Mirror", g.flipH) { set(g.copy(flipH = !g.flipH)) }
                    EditTile(Icons.Rounded.Flip, "Flip", g.flipV, turned = 90f) { set(g.copy(flipV = !g.flipV)) }
                    EditTile(Icons.Rounded.RestartAlt, "Reset", enabled = g.crop != Crop() || g.rot90 != 0 || g.flipH || g.flipV || g.rotate != 0f) {
                        set(g.copy(crop = Crop(), aspect = 0f, rot90 = 0, flipH = false, flipV = false, rotate = 0f))
                    }
                }
                EditSlider(
                    Icons.Rounded.Straighten, "Straighten", degrees(g.rotate), g.rotate, -Geometry.MAX_ROTATE..Geometry.MAX_ROTATE,
                    { change(g.copy(rotate = tenth(it))) }, { done() }, { set(g.copy(rotate = 0f)) },
                )
            }
            EditTool.PERSPECTIVE -> {
                TileRow {
                    EditTile(Icons.Rounded.ViewInAr, "Tilt", lean == Lean.TILT, g.tiltX != 0f || g.tiltY != 0f) { lean = Lean.TILT }
                    EditTile(Icons.AutoMirrored.Rounded.RotateRight, "Rotate", lean == Lean.ROTATE, g.rotate != 0f) { lean = Lean.ROTATE }
                    EditTile(Icons.Rounded.OpenWith, "Scale", lean == Lean.SCALE, g.stretchX != 0f || g.stretchY != 0f) { lean = Lean.SCALE }
                    EditTile(Icons.Rounded.CropFree, "Free", lean == Lean.FREE, g.corners.any { it != 0f }) { lean = Lean.FREE }
                    TileGap()
                    EditTile(Icons.Rounded.AutoFixHigh, "Automatic", lean == Lean.AUTO) { lean = Lean.AUTO }
                    EditTile(Icons.Rounded.FormatColorFill, "Fill", lean == Lean.FILL, g.fill != Fill.Mirror) { lean = Lean.FILL }
                    EditTile(Icons.Rounded.GridOn, "Grid", lines) { lines = !lines }
                    EditTile(Icons.Rounded.RestartAlt, "Reset", enabled = g.hasPerspective) { set(g.withoutPerspective()) }
                }
                val tilt = -Geometry.MAX_TILT..Geometry.MAX_TILT
                val stretch = -Geometry.MAX_STRETCH..Geometry.MAX_STRETCH
                when (lean) {
                    Lean.TILT -> {
                        EditSlider(Icons.Rounded.SwapVert, "Tilt up and down", degrees(g.tiltY), g.tiltY, tilt, { change(g.copy(tiltY = tenth(it))) }, { done() }, { set(g.copy(tiltY = 0f)) })
                        EditSlider(Icons.Rounded.SwapHoriz, "Tilt left and right", degrees(g.tiltX), g.tiltX, tilt, { change(g.copy(tiltX = tenth(it))) }, { done() }, { set(g.copy(tiltX = 0f)) })
                    }
                    Lean.ROTATE -> EditSlider(
                        Icons.AutoMirrored.Rounded.RotateRight, "Rotate", degrees(g.rotate), g.rotate, -Geometry.MAX_ROTATE..Geometry.MAX_ROTATE,
                        { change(g.copy(rotate = tenth(it))) }, { done() }, { set(g.copy(rotate = 0f)) },
                    )
                    Lean.SCALE -> {
                        EditSlider(Icons.Rounded.UnfoldMore, "Stretch wide", "${signed(g.stretchX * 100)}%", g.stretchX, stretch, { change(g.copy(stretchX = it)) }, { done() }, { set(g.copy(stretchX = 0f)) }, turned = 90f)
                        EditSlider(Icons.Rounded.Height, "Stretch tall", "${signed(g.stretchY * 100)}%", g.stretchY, stretch, { change(g.copy(stretchY = it)) }, { done() }, { set(g.copy(stretchY = 0f)) })
                    }
                    Lean.FREE -> TileRow {
                        EditTile(Icons.Rounded.RestartAlt, "Corners", enabled = g.corners.any { it != 0f }) { set(g.copy(corners = Geometry.NO_CORNERS)) }
                    }
                    Lean.AUTO -> TileRow {
                        EditTile(Icons.Rounded.Straighten, AutoMode.Level.label) { straighten(AutoMode.Level) }
                        EditTile(Icons.Rounded.Apartment, AutoMode.Upright.label) { straighten(AutoMode.Upright) }
                        EditTile(Icons.Rounded.Transform, AutoMode.Full.label) { straighten(AutoMode.Full) }
                    }
                    Lean.FILL -> TileRow {
                        for (f in Fill.entries) EditTile(f.label, g.fill == f, onClick = { set(g.copy(fill = f)) }) { FillSample(f) }
                    }
                }
            }
            EditTool.ADJUST -> {
                val t = edit.tone
                TileRow {
                    EditTile(Icons.Rounded.AutoFixHigh, "Auto") {
                        scope.launch {
                            val auto = withContext(Dispatchers.Default) { ColorMath.autoTone(IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }) }
                            val now = steps.now.tone
                            set(auto.copy(filter = now.filter, filterAmount = now.filterAmount, vignette = now.vignette, sharpen = now.sharpen))
                        }
                    }
                    TileGap()
                    for (a in Adjustment.entries) EditTile(a.icon, a.label, adjusting == a, a.get(t) != 0f) { adjusting = a }
                }
                val v = adjusting.get(t)
                EditSlider(
                    adjusting.icon, adjusting.label, signed(v * 100), v, if (adjusting.twoWay) -1f..1f else 0f..1f,
                    { change(adjusting.with(t, it)) }, { done() }, { set(adjusting.with(t, 0f)) },
                )
            }
            EditTool.LOOKS -> {
                val t = edit.tone
                val all = listOf("none" to "Original") + filterPresets.map { it.id to it.name }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    itemsIndexed(all) { i, (look, name) ->
                        val on = t.filter == look
                        LookTile(name, looks.getOrNull(i), on) { if (!on) set(t.copy(filter = look, filterAmount = 1f)) }
                    }
                }
                if (t.filter != "none") EditSlider(
                    Icons.Rounded.Opacity, "Strength", "${(t.filterAmount * 100).roundToInt()}%", t.filterAmount, 0f..1f, { change(t.copy(filterAmount = it)) }, { done() },
                )
            }
        }
    }
}

/** The crop frame, with what it leaves out in the shade. */
private fun DrawScope.frame(m: ViewMap, crop: Crop, lines: Int, handles: Boolean) {
    val a = m.toView(0f, 0f); val z = m.toView(m.cw, m.ch)
    val tl = m.toView(crop.l * m.cw, crop.t * m.ch); val br = m.toView(crop.r * m.cw, crop.b * m.ch)
    val shade = Color.Black.copy(alpha = 0.55f)
    drawRect(shade, a, Size(z.x - a.x, tl.y - a.y))
    drawRect(shade, Offset(a.x, br.y), Size(z.x - a.x, z.y - br.y))
    drawRect(shade, Offset(a.x, tl.y), Size(tl.x - a.x, br.y - tl.y))
    drawRect(shade, Offset(br.x, tl.y), Size(z.x - br.x, br.y - tl.y))
    val w = br.x - tl.x; val h = br.y - tl.y
    for (i in 1 until lines) {
        val x = tl.x + w * i / lines; val y = tl.y + h * i / lines
        // Dark beside light, so the lines show on any picture.
        for ((ink, off) in listOf(Color.Black.copy(alpha = 0.2f) to 1.dp.toPx(), Color.White.copy(alpha = 0.5f) to 0f)) {
            drawLine(ink, Offset(x + off, tl.y), Offset(x + off, br.y), 1.dp.toPx())
            drawLine(ink, Offset(tl.x, y + off), Offset(br.x, y + off), 1.dp.toPx())
        }
    }
    drawRect(Color.Black.copy(alpha = 0.35f), tl, Size(w, h), style = Stroke(3.dp.toPx()))
    drawRect(Color.White, tl, Size(w, h), style = Stroke(1.5.dp.toPx()))
    if (!handles) return
    val l = 20.dp.toPx()
    for ((c, dx, dy) in listOf(Triple(tl, 1, 1), Triple(Offset(br.x, tl.y), -1, 1), Triple(br, -1, -1), Triple(Offset(tl.x, br.y), 1, -1))) for ((ink, wide) in listOf(Color.Black.copy(alpha = 0.35f) to 7.dp, Color.White to 4.5.dp)) {
        val path = Path().apply { moveTo(c.x + l * dx, c.y); lineTo(c.x, c.y); lineTo(c.x, c.y + l * dy) }
        drawPath(path, ink, style = Stroke(wide.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

/** The four corners that can be dragged in perspective's Free. */
private fun DrawScope.corners(m: ViewMap, q: FloatArray, accent: Color) {
    val at = List(4) { m.toView(q[2 * it], q[2 * it + 1]) }
    val path = Path().apply { moveTo(at[0].x, at[0].y); for (v in at.drop(1)) lineTo(v.x, v.y); close() }
    drawPath(path, accent, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))))
    for (v in at) {
        drawCircle(Color.Black.copy(alpha = 0.3f), 12.5.dp.toPx(), v)
        drawCircle(Color.White, 11.dp.toPx(), v)
        drawCircle(accent, 7.dp.toPx(), v)
    }
}

/** The bar on top, the picture, and the tools: under it, or beside it when the screen is wide. */
@Composable
private fun EditorFrame(
    steps: EditSteps, changing: Boolean, name: String, canSave: Boolean,
    onBack: () -> Unit, onReset: () -> Unit, onCompare: (Boolean) -> Unit, onSave: () -> Unit,
    tool: EditTool, onTool: (EditTool) -> Unit, busy: String?,
    preview: @Composable BoxScope.() -> Unit, panel: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val wide = maxWidth > maxHeight && maxWidth >= 700.dp
        val roomy = maxWidth >= 560.dp
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                if (roomy) Text(name, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) else Spacer(Modifier.weight(1f))
                @Composable fun step(icon: ImageVector, label: String, on: Boolean, run: () -> Unit) =
                    IconButton(run, enabled = on) { Icon(icon, label, tint = cs.onSurface.copy(alpha = if (on) 1f else 0.35f)) }
                step(Icons.AutoMirrored.Rounded.Undo, "Undo", steps.canUndo && !changing && busy == null) { steps.undo() }
                step(Icons.AutoMirrored.Rounded.Redo, "Redo", steps.canRedo && !changing && busy == null) { steps.redo() }
                step(Icons.Rounded.RestartAlt, "Start over", !steps.now.isUnchanged && !changing && busy == null, onReset)
                val compare by rememberUpdatedState(onCompare)
                Box(
                    Modifier.size(48.dp).clip(CircleShape).pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown()
                            compare(true)
                            try { while (awaitPointerEvent().changes.any { it.pressed }) Unit } finally { compare(false) }
                        }
                    },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Compare, "Hold to see the original") }
                Spacer(Modifier.width(6.dp))
                Button(onSave, enabled = canSave) { Text("Save") }
            }
            @Composable fun Picture(modifier: Modifier) = Box(modifier, contentAlignment = Alignment.Center) {
                preview()
                androidx.compose.animation.AnimatedVisibility(busy != null, enter = fadeIn(Motion.fade()), exit = fadeOut(Motion.fade())) {
                    Surface(shape = RoundedCornerShape(22.dp), color = cs.surfaceContainerHigh, shadowElevation = 6.dp) {
                        Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(busy ?: "")
                        }
                    }
                }
            }
            if (wide) Row(Modifier.weight(1f).fillMaxWidth()) {
                Picture(Modifier.weight(1f).fillMaxHeight())
                Surface(Modifier.width(404.dp).fillMaxHeight().padding(end = 12.dp, bottom = 12.dp), shape = RoundedCornerShape(28.dp), color = cs.surfaceContainer) {
                    Column(Modifier.padding(14.dp)) {
                        Row(Modifier.fillMaxWidth()) { for (t in EditTool.entries) ToolTab(t.icon, t.label, t == tool, Modifier.weight(1f)) { onTool(t) } }
                        Column(Modifier.padding(top = 14.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp), content = panel)
                    }
                }
            } else {
                Picture(Modifier.weight(1f).fillMaxWidth())
                Surface(
                    Modifier.align(Alignment.CenterHorizontally).padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 8.dp).widthIn(max = 640.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp), color = cs.surfaceContainer,
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                        // As tall for every tool, so the picture stays where it is.
                        Column(Modifier.fillMaxWidth().height(if (this@BoxWithConstraints.maxHeight < 640.dp) 156.dp else 220.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), content = panel)
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) { for (t in EditTool.entries) ToolTab(t.icon, t.label, t == tool, Modifier.weight(1f)) { onTool(t) } }
                    }
                }
            }
        }
    }
}

/** A look, shown on the picture itself. */
@Composable
private fun LookTile(name: String, picture: ImageBitmap?, on: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    EditTile(name, on, onClick = onClick) {
        if (picture != null) Image(
            picture, null,
            Modifier.fillMaxSize().padding(if (on) 3.dp else 0.dp).clip(RoundedCornerShape(if (on) 14.dp else 17.dp)), contentScale = ContentScale.Crop,
        )
        if (on) Canvas(Modifier.fillMaxSize()) {
            drawRoundRect(cs.primary, style = Stroke(5.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(17.dp.toPx()))
        }
    }
}

/** Asks how to keep an edit. Answers true for replacing the original. */
@Composable
private fun SaveCard(name: String, still: Boolean, canReplace: Boolean, inDownloads: Boolean, onPick: (Boolean) -> Unit) = DialogCard {
    DialogHeader("Save picture", name, Icons.Rounded.Save)
    Column(Modifier.padding(top = 12.dp)) {
        SheetRow(Icons.Rounded.AddPhotoAlternate, "Save a copy", if (still) "Without its movement" else if (inDownloads) "In Downloads" else "Next to the original") { onPick(false) }
        if (canReplace) SheetRow(Icons.Rounded.SwapHoriz, "Replace the original") { onPick(true) }
    }
}
