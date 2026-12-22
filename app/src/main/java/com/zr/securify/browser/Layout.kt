package com.zr.securify.browser

/** Side by side ([HORIZONTAL]) or on top of each other ([VERTICAL]). */
enum class Axis { HORIZONTAL, VERTICAL }

/** A rectangle as fractions of the whole screen (0 to 1). */
data class FRect(val left: Double, val top: Double, val width: Double, val height: Double) {
    val centerX get() = left + width / 2
    val centerY get() = top + height / 2
}

/**
 * How the panes are arranged: a tree of splits. A split puts its children side
 * by side or on top of each other, sized by [SplitNode.weights].
 */
sealed class LayoutNode {
    /** Pane ids in reading order. */
    abstract val panes: List<String>
}

class PaneNode(val id: String) : LayoutNode() {
    override val panes get() = listOf(id)
}

class SplitNode(
    val axis: Axis,
    val children: MutableList<LayoutNode>,
    val weights: MutableList<Double> = MutableList(children.size) { 1.0 },
) : LayoutNode() {
    override val panes get() = children.flatMap { it.panes }
}

/** Layouts you can pick in one tap. */
enum class LayoutPreset(val label: String, val count: Int) {
    SINGLE("One", 1),
    COLUMNS2("Side by side", 2),
    ROWS2("Top and bottom", 2),
    COLUMNS3("Three columns", 3),
    ONE_PLUS_TWO("One plus two", 3),
    GRID2X2("2 x 2", 4),
    GRID3X2("3 x 2", 6),
}

object Layouts {
    /** Builds [preset] using [ids] (must have at least `preset.count` ids). */
    fun build(preset: LayoutPreset, ids: List<String>): LayoutNode {
        fun p(i: Int) = PaneNode(ids[i])
        fun s(axis: Axis, vararg c: LayoutNode) = SplitNode(axis, c.toMutableList())
        return when (preset) {
            LayoutPreset.SINGLE -> p(0)
            LayoutPreset.COLUMNS2 -> s(Axis.HORIZONTAL, p(0), p(1))
            LayoutPreset.ROWS2 -> s(Axis.VERTICAL, p(0), p(1))
            LayoutPreset.COLUMNS3 -> s(Axis.HORIZONTAL, p(0), p(1), p(2))
            LayoutPreset.ONE_PLUS_TWO -> SplitNode(
                Axis.HORIZONTAL,
                mutableListOf(p(0), s(Axis.VERTICAL, p(1), p(2))),
                mutableListOf(1.4, 1.0),
            )
            LayoutPreset.GRID2X2 -> s(Axis.VERTICAL, s(Axis.HORIZONTAL, p(0), p(1)), s(Axis.HORIZONTAL, p(2), p(3)))
            LayoutPreset.GRID3X2 -> s(
                Axis.VERTICAL,
                s(Axis.HORIZONTAL, p(0), p(1), p(2)),
                s(Axis.HORIZONTAL, p(3), p(4), p(5)),
            )
        }
    }

    /** A deep copy, so a preview can be split without touching the real layout. */
    fun copy(node: LayoutNode): LayoutNode = when (node) {
        is PaneNode -> PaneNode(node.id)
        is SplitNode -> SplitNode(node.axis, node.children.map { copy(it) }.toMutableList(), node.weights.toMutableList())
    }

    /**
     * Splits pane [target], putting [newId] after it along [axis] (or before
     * it, when [before] is true). Returns the new root.
     */
    fun split(root: LayoutNode, target: String, newId: String, axis: Axis, before: Boolean = false): LayoutNode {
        fun pair(a: LayoutNode): MutableList<LayoutNode> =
            if (before) mutableListOf(PaneNode(newId), a) else mutableListOf(a, PaneNode(newId))
        if (root is PaneNode) return if (root.id == target) SplitNode(axis, pair(root)) else root
        val node = root as SplitNode
        for (i in node.children.indices) {
            val child = node.children[i]
            if (child is PaneNode && child.id == target) {
                if (node.axis == axis) {
                    val half = node.weights[i] / 2
                    node.weights[i] = half
                    val at = if (before) i else i + 1
                    node.children.add(at, PaneNode(newId))
                    node.weights.add(at, half)
                } else {
                    node.children[i] = SplitNode(axis, pair(child))
                }
                return root
            }
            if (target in child.panes) {
                node.children[i] = split(child, target, newId, axis, before)
                return root
            }
        }
        return root
    }

    /** Removes pane [target]; its space goes to its neighbours. The last pane can't be removed. */
    fun remove(root: LayoutNode, target: String): LayoutNode {
        if (root is PaneNode) return root
        val node = root as SplitNode
        for (i in node.children.indices) {
            val child = node.children[i]
            if (child is PaneNode && child.id == target) {
                node.children.removeAt(i)
                node.weights.removeAt(i)
                return if (node.children.size == 1) node.children.first() else node
            }
            if (target in child.panes) {
                node.children[i] = remove(child, target)
                return node
            }
        }
        return node
    }

    /**
     * Moves the divider between children [i] and [i] + 1 by [fraction] of the
     * split's size, keeping each child at least [min] of it.
     */
    fun resize(node: SplitNode, i: Int, fraction: Double, min: Double = 0.12) {
        val total = node.weights.sum()
        val a = node.weights[i] / total
        val b = node.weights[i + 1] / total
        val na = (a + fraction).coerceIn(min, maxOf(min, a + b - min))
        node.weights[i] = na * total
        node.weights[i + 1] = (a + b - na) * total
    }

    /**
     * How near a divider is to closing a side: 0 while both have room, down to -1 for the one before
     * it and up to 1 for the one after it. [first] is the share the finger asks for out of the [both]
     * they have together. It starts once a side is down to [min], and is complete at [close].
     */
    fun closing(first: Double, both: Double, close: Double, min: Double = 0.12): Double {
        val small = minOf(min, both / 2)
        val end = minOf(close, small / 2)
        fun near(share: Double) = ((small - share) / (small - end)).coerceIn(0.0, 1.0)
        return if (first < both - first) -near(first) else near(both - first)
    }

    /** Gives every child of every split the same size. */
    fun even(node: LayoutNode) {
        if (node is SplitNode) {
            for (i in node.weights.indices) node.weights[i] = 1.0
            node.children.forEach { even(it) }
        }
    }

    /** Where each pane sits, as a fraction of the whole screen. */
    fun rects(node: LayoutNode, area: FRect = FRect(0.0, 0.0, 1.0, 1.0)): Map<String, FRect> {
        if (node is PaneNode) return mapOf(node.id to area)
        val split = node as SplitNode
        val total = split.weights.sum()
        val out = LinkedHashMap<String, FRect>()
        var start = 0.0
        for (i in split.children.indices) {
            val share = split.weights[i] / total
            val part = if (split.axis == Axis.HORIZONTAL) {
                FRect(area.left + area.width * start, area.top, area.width * share, area.height)
            } else {
                FRect(area.left, area.top + area.height * start, area.width, area.height * share)
            }
            out.putAll(rects(split.children[i], part))
            start += share
        }
        return out
    }

    /** Plain names for where each pane is: Top, Bottom left, Right and so on. */
    fun positionNames(root: LayoutNode): Map<String, String> {
        val r = rects(root)
        fun axisName(c: Double, a: String, mid: String, b: String) = if (c < 0.34) a else if (c > 0.66) b else mid
        val names = LinkedHashMap<String, String>()
        for ((id, rect) in r) {
            val v = if (rect.height > 0.9) "" else axisName(rect.centerY, "top", "middle", "bottom")
            val h = if (rect.width > 0.9) "" else axisName(rect.centerX, "left", "center", "right")
            var name = listOf(v, h).filter { it.isNotEmpty() }.joinToString(" ")
            if (name.isEmpty()) name = "whole screen"
            names[id] = name.replaceFirstChar { it.uppercase() }
        }
        // Two panes can land on the same name in odd layouts; number those.
        val counts = names.values.groupingBy { it }.eachCount()
        val seen = HashMap<String, Int>()
        for (id in root.panes) {
            val n = names.getValue(id)
            if ((counts[n] ?: 0) > 1) {
                val k = (seen[n] ?: 0) + 1
                seen[n] = k
                names[id] = "$n $k"
            }
        }
        return names
    }
}
