package com.kkgosu.reasoned.ui.graph

import com.kkgosu.reasoned.model.GraphData
import com.kkgosu.reasoned.model.GraphNode
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class GraphPoint(val node: GraphNode, val x: Float, val y: Float, val degree: Int = 0)
data class GraphRegion(
    val label: String, val x: Float, val y: Float, val radius: Float, val cluster: Int,
    val labelCenter: Float, val nodeTop: Float
)
data class GraphBounds(val left: Float, val top: Float, val right: Float, val bottom: Float)
data class GraphSnapshot(
    val nodes: List<GraphPoint>,
    val edges: List<Pair<GraphPoint, GraphPoint>>,
    val regions: List<GraphRegion>,
    val bounds: GraphBounds,
) {
    /** A joint argument is one relationship, even though its geometry spans several edges. */
    fun relatedIds(selected: String): Set<String> {
        val related = hashSetOf(selected)
        for ((from, to) in edges) {
            if (from.node.id == selected) related.add(to.node.id)
            if (to.node.id == selected) related.add(from.node.id)
        }
        for ((from, to) in edges) {
            if (from.node.implication && from.node.id in related) related.add(to.node.id)
            if (to.node.implication && to.node.id in related) related.add(from.node.id)
        }
        return related
    }

    fun pick(x: Float, y: Float, radius: Float): GraphPoint? = nodes.asSequence()
        .filterNot { it.node.implication }
        .minByOrNull { (it.x - x) * (it.x - x) + (it.y - y) * (it.y - y) }
        ?.takeIf { hypot(it.x - x, it.y - y) <= radius }
}

object GraphLayout {
    // ponytail: bounded deterministic birth-session placement; use a graph-layout engine if larger graphs need it.
    fun compute(data: GraphData): GraphSnapshot {
        require(data.nodes.map { it.id }.distinct().size == data.nodes.size)
        require(data.nodes.all { it.cluster in data.clusters.indices })
        val groups = data.nodes.groupBy { it.cluster }.toSortedMap()
        val columns = ceil(sqrt(groups.size * 0.5)).toInt().coerceAtLeast(1)
        val regions = ArrayList<GraphRegion>(groups.size)
        val points = ArrayList<GraphPoint>(data.nodes.size)
        val degree = HashMap<String, Int>()
        for ((from, to) in data.edges) {
            degree[from] = (degree[from] ?: 0) + 1
            degree[to] = (degree[to] ?: 0) + 1
        }
        // Stagger compact rows; each row gets only the space needed by its largest group.
        var top = 0f
        for (row in groups.entries.chunked(columns)) {
            val radii = row.map { (_, members) -> 55f + sqrt(members.size - 1f) * 55f }
            val largest = radii.max()
            var left = -radii.sum() - 12f * (row.size - 1)
            row.forEachIndexed { column, (cluster, members) ->
                val radius = radii[column]
                val x = left + radius
                val y = top + largest + sin(cluster * 2.4).toFloat() * largest * 0.32f
                var minX = Float.POSITIVE_INFINITY
                var maxX = Float.NEGATIVE_INFINITY
                var nodeTop = Float.POSITIVE_INFINITY
                members.forEachIndexed { index, node ->
                    val angle = index * Math.PI * (3 - sqrt(5.0)) + cluster * 0.85
                    val distance = if (members.size == 1) 0f
                        else (radius - 30f) * sqrt((index + 0.5f) / members.size)
                    val point = GraphPoint(node, x + cos(angle).toFloat() * distance,
                        y + sin(angle).toFloat() * distance, degree[node.id] ?: 0)
                    points += point
                    if (!node.implication) {
                        minX = minOf(minX, point.x)
                        maxX = maxOf(maxX, point.x)
                        nodeTop = minOf(nodeTop, point.y)
                    }
                }
                if (nodeTop.isFinite()) {
                    regions += GraphRegion(data.clusters[cluster], x, y, radius, cluster,
                        (minX + maxX) / 2, nodeTop)
                }
                left += 2 * radius + 24f
            }
            top += largest * 2.65f
        }
        val byId = points.associateBy { it.node.id }
        val edges = data.edges.map { (from, to) ->
            require(from != to && from in byId && to in byId) { "Invalid graph edge: $from → $to" }
            byId.getValue(from) to byId.getValue(to)
        }
        val bounds = if (points.isEmpty()) GraphBounds(-1f, -1f, 1f, 1f)
        else if (points.size == 1) points.single().let {
            GraphBounds(it.x - 90f, it.y - 90f, it.x + 90f, it.y + 90f)
        } else GraphBounds(
            points.minOf { it.x } - 24f, points.minOf { it.y } - 24f,
            points.maxOf { it.x } + 24f, points.maxOf { it.y } + 24f
        )
        return GraphSnapshot(points, edges, regions, bounds)
    }
}

/** Screen = viewport center + (world - camera center) * scale. No View or layout ownership. */
data class GraphCamera(val x: Float, val y: Float, val scale: Float) {
    // Ignore subpixel drift after reversing a pan or zoom.
    fun isFittedTo(fit: GraphCamera) =
        abs(x - fit.x) * fit.scale < 1f && abs(y - fit.y) * fit.scale < 1f &&
            abs(scale - fit.scale) < fit.scale * 0.001f

    fun worldX(screen: Float, width: Int) = x + (screen - width / 2f) / scale
    fun worldY(screen: Float, height: Int) = y + (screen - height / 2f) / scale
    fun screenX(world: Float, width: Int) = width / 2f + (world - x) * scale
    fun screenY(world: Float, height: Int) = height / 2f + (world - y) * scale
    fun pan(dx: Float, dy: Float) = copy(x = x - dx / scale, y = y - dy / scale)
    fun zoom(
        factor: Float,
        focusX: Float,
        focusY: Float,
        width: Int,
        height: Int,
        minScale: Float,
        maxScale: Float
    ): GraphCamera {
        require(factor.isFinite() && factor > 0)
        val next = (scale * factor).coerceIn(minScale, maxScale)
        return GraphCamera(
            worldX(focusX, width) - (focusX - width / 2f) / next,
            worldY(focusY, height) - (focusY - height / 2f) / next, next
        )
    }

    companion object {
        fun fit(bounds: GraphBounds, width: Int, height: Int, padding: Float): GraphCamera {
            val scale = min(
                (width - 2 * padding).coerceAtLeast(1f) / (bounds.right - bounds.left),
                (height - 2 * padding).coerceAtLeast(1f) / (bounds.bottom - bounds.top)
            )
            return GraphCamera(
                (bounds.left + bounds.right) / 2,
                (bounds.top + bounds.bottom) / 2,
                scale
            )
        }
    }
}
