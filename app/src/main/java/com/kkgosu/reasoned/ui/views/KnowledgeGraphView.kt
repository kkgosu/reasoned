package com.kkgosu.reasoned.ui.views

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Parcel
import android.os.Parcelable
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import com.kkgosu.reasoned.R
import com.kkgosu.reasoned.model.GraphNode
import com.kkgosu.reasoned.ui.graph.GraphCamera
import com.kkgosu.reasoned.ui.graph.GraphPoint
import com.kkgosu.reasoned.ui.graph.GraphSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class KnowledgeGraphView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {
    var snapshot: GraphSnapshot? = null
        private set
    var camera = GraphCamera(0f, 0f, 1f)
        private set
    var selectedId: String? = null
        private set
    var onSelection: ((GraphNode?) -> Unit)? = null
    private val density = resources.displayMetrics.density
    private var fittedCamera = camera
    private val fitScale get() = fittedCamera.scale
    val canFit get() = initialized && snapshot?.nodes?.isNotEmpty() == true && !camera.isFittedTo(fittedCamera)
    private val labelSize = resources.getDimension(R.dimen.text_14)
    private var fadingSelectionId: String? = null
    private var selectionProgress = 1f
    private var selectionAnimator: ValueAnimator? = null
    private var initialized = false
    private var restored: SavedState? = null
    private var matches: Set<String> = emptySet()
    private val ink = context.getColor(R.color.foreground)
    private val muted = context.getColor(R.color.muted_foreground)
    private val palette = intArrayOf(
        R.color.graph_region_0, R.color.graph_region_1, R.color.graph_region_2,
        R.color.graph_region_3, R.color.graph_region_4, R.color.graph_region_5
    ).map(context::getColor).toIntArray()
    internal var selectedPoint: GraphPoint? = null
        private set
    private var related: Set<String> = emptySet()
    private val backdrop = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.background) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = resources.getFont(R.font.prose)
        textSize = labelSize
    }
    private val regionLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = resources.getFont(R.font.prose)
        textSize = labelSize
        textAlign = Paint.Align.CENTER
        color = ink
    }
    private val fitPadding = maxOf(20 * density, regionLabelPaint.descent() - regionLabelPaint.ascent() + 16 * density)
    private var regionPaints: List<Paint> = emptyList()
    private var labels: List<String> = emptyList()
    private var labelWidths = FloatArray(0)
    private var regionLabels: List<String> = emptyList()
    private var regionWidths = FloatArray(0)
    private val cell = 4f * density
    private var columns = 0
    private var occupied = BooleanArray(0)
    private val scratch = RectF()
    private val tooltipBounds = RectF()

    fun reserveTooltip(tooltip: View) {
        if (!tooltip.isEnabled || tooltip.visibility != VISIBLE) tooltipBounds.setEmpty()
        else tooltipBounds.set(tooltip.x - left, tooltip.y - top,
            tooltip.x - left + tooltip.width, tooltip.y - top + tooltip.height)
        invalidate()
    }

    private var lastFocusX = 0f
    private var lastFocusY = 0f
    private val scaleDetector =
        ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                lastFocusX = detector.focusX
                lastFocusY = detector.focusY
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                camera = camera.pan(detector.focusX - lastFocusX, detector.focusY - lastFocusY)
                zoomBy(detector.scaleFactor, detector.focusX, detector.focusY)
                lastFocusX = detector.focusX
                lastFocusY = detector.focusY
                return true
            }
        })
    private val gestures =
        GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float
            ): Boolean {
                if (!scaleDetector.isInProgress && e2.pointerCount == 1) {
                    camera = camera.pan(-distanceX, -distanceY)
                    updateSelection()
                }
                return true
            }

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                val point = snapshot?.pick(
                    camera.worldX(e.x, width),
                    camera.worldY(e.y, height),
                    24 * density / camera.scale
                )
                select(point?.node?.id)
                performClick()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                zoomBy(2f, e.x, e.y)
                return true
            }
        })

    init {
        isClickable = true
        // Every proposition is available in the native, accessible full-screen search list.
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private class Labels(nodes: List<GraphPoint>, paint: TextPaint, width: Float) {
        val text = nodes.map {
            TextUtils.ellipsize(it.node.label, paint, width, TextUtils.TruncateAt.END).toString()
        }
        val widths = FloatArray(text.size) { paint.measureText(text[it]) }
    }

    private fun measurementPaint() = TextPaint(labelPaint).apply { textSize = labelSize }

    internal suspend fun showSnapshot(value: GraphSnapshot) {
        if (value.nodes.isEmpty()) return setSnapshot(value)
        // Zoom mutates labelPaint on every frame. Only its private copy can leave the UI thread.
        val paint = measurementPaint()
        val width = 132 * density
        val prepared = withContext(Dispatchers.Default) { Labels(value.nodes, paint, width) }
        setSnapshot(value, prepared)
    }

    fun setSnapshot(value: GraphSnapshot) =
        setSnapshot(value, Labels(value.nodes, measurementPaint(), 132 * density))

    private fun setSnapshot(value: GraphSnapshot, prepared: Labels) {
        snapshot = value
        regionPaints = value.regions.map { region ->
            val tint = palette[region.cluster % palette.size]
            // Dither low-alpha gradients to avoid visible color bands on dark backgrounds.
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                shader = RadialGradient(
                    region.x,
                    region.y,
                    region.radius,
                    tint and 0x00ffffff or 0x18000000,
                    tint and 0x00ffffff,
                    Shader.TileMode.CLAMP
                )
            }
        }
        labels = prepared.text
        labelWidths = prepared.widths
        regionLabelPaint.textSize = labelSize
        regionLabels = value.regions.map {
            TextUtils.ellipsize(it.label, regionLabelPaint, 144 * density, TextUtils.TruncateAt.END).toString()
        }
        regionWidths = FloatArray(regionLabels.size) { regionLabelPaint.measureText(regionLabels[it]) }
        selectedPoint = null
        related = emptySet()
        initializeCamera()
        updateSelection()
    }

    fun highlight(ids: Set<String>) {
        if (matches == ids) return
        matches = ids
        invalidate()
    }

    fun select(id: String?, focus: Boolean = false) {
        val point = snapshot?.nodes?.firstOrNull { it.node.id == id && !it.node.implication }
        if (selectedId != point?.node?.id) {
            selectionAnimator?.cancel()
            fadingSelectionId = selectedId
            selectedId = point?.node?.id
            tooltipBounds.setEmpty()
            selectionProgress = 1f
            if (isShown && ValueAnimator.areAnimatorsEnabled()) {
                selectionProgress = 0f
                selectionAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = resources.getInteger(R.integer.motion_short_ms).toLong()
                    addUpdateListener {
                        selectionProgress = it.animatedValue as Float; invalidate()
                    }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            fadingSelectionId = null
                            selectionProgress = 1f
                            invalidate()
                        }
                    })
                    start()
                }
            } else fadingSelectionId = null
        }
        if (focus && point != null) camera = GraphCamera(point.x, point.y, fitScale * 3f)
        updateSelection()
    }

    fun fit() {
        if (!initialized) return
        camera = fittedCamera
        updateSelection()
    }

    fun zoomBy(factor: Float, focusX: Float = width / 2f, focusY: Float = height / 2f) {
        if (!initialized) return
        camera = camera.zoom(factor, focusX, focusY, width, height, fitScale * 0.5f, fitScale * 12f)
        updateSelection()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        columns = (w / cell).toInt() + 1
        occupied = BooleanArray(columns * ((h / cell).toInt() + 1))
        initializeCamera()
        updateSelection()
    }

    private fun updateSelection() {
        val point = selectedId?.let { id ->
            selectedPoint?.takeIf { it.node.id == id } ?: snapshot?.nodes?.firstOrNull { it.node.id == id && !it.node.implication }
        }
        if (point !== selectedPoint) {
            selectedPoint = point
            related = if (point == null) emptySet() else snapshot!!.relatedIds(point.node.id)
        }
        selectedId = point?.node?.id
        onSelection?.invoke(point?.node)
        invalidate()
    }

    override fun jumpDrawablesToCurrentState() {
        super.jumpDrawablesToCurrentState()
        selectionAnimator?.end()
    }

    override fun onDetachedFromWindow() {
        selectionAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    private fun initializeCamera() {
        val bounds = snapshot?.bounds ?: return
        if (width <= 0 || height <= 0) return
        val fit = GraphCamera.fit(bounds, width, height, fitPadding)
        val saved = restored
        camera = when {
            saved != null && saved.hasCamera -> GraphCamera(
                saved.x,
                saved.y,
                fit.scale * saved.zoom.coerceIn(0.5f, 12f)
            )

            initialized && !camera.isFittedTo(fittedCamera) -> camera.copy(scale = fit.scale * (camera.scale / fitScale))
            else -> fit
        }
        if (saved != null) selectedId = saved.selectedId
        fittedCamera = fit
        initialized = true
        restored = null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(
            true
        )
        scaleDetector.onTouchEvent(event)
        gestures.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            parent?.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick(); return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val data = snapshot ?: return
        if (!initialized) return
        canvas.save()
        canvas.translate(
            width / 2f - camera.x * camera.scale,
            height / 2f - camera.y * camera.scale
        )
        canvas.scale(camera.scale, camera.scale)
        for (index in data.regions.indices) {
            val region = data.regions[index]
            canvas.drawCircle(region.x, region.y, region.radius, regionPaints[index])
        }
        val normalStroke = density * 0.75f / camera.scale
        val activeStroke = density * 1.25f / camera.scale
        for (index in data.edges.indices) {
            val (from, to) = data.edges[index]
            val active = from === selectedPoint || to === selectedPoint ||
                (from.node.implication && from.node.id in related) ||
                (to.node.implication && to.node.id in related)
            val intra = from.node.cluster == to.node.cluster
            paint.color = when {
                active -> ink
                intra -> palette[from.node.cluster % palette.size]
                else -> muted
            }
            paint.alpha = when {
                active -> 200
                selectedPoint != null -> 36
                intra -> 102
                else -> 82
            }
            paint.strokeWidth = if (active) activeStroke else normalStroke
            canvas.drawLine(from.x, from.y, to.x, to.y, paint)
        }
        canvas.restore()
        val zoom = camera.scale / fitScale
        val labelScale = zoom.coerceIn(1f, 1.35f)
        labelPaint.textSize = labelSize * labelScale
        regionLabelPaint.textSize = labelPaint.textSize
        occupied.fill(false)
        if (selectedPoint != null) {
            scratch.set(tooltipBounds)
            occupy(check = false)
        }
        for (index in data.nodes.indices) {
            val point = data.nodes[index]
            if (point.node.implication) continue
            val x = camera.screenX(point.x, width)
            val y = camera.screenY(point.y, height)
            val extent = 10 * density
            if (x < -extent || y < -extent || x > width + extent || y > height + extent) continue
            val selected = when (point.node.id) {
                selectedId -> selectionProgress
                fadingSelectionId -> 1f - selectionProgress
                else -> 0f
            }
            val emphasis = if (point.node.id in matches) 1f else selected
            paint.color = if (emphasis > 0) ink else palette[point.node.cluster % palette.size]
            if (emphasis > 0f) {
                paint.alpha = (230 * emphasis).toInt()
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = density
                canvas.drawCircle(x, y, 9 * density, paint)
                paint.style = Paint.Style.FILL
            }
            paint.alpha = when {
                emphasis > 0f || point.node.id in related -> 255
                selectedPoint != null || matches.isNotEmpty() -> 86
                else -> 220
            }
            val radius = (3.25f + point.degree.coerceAtMost(6) * 0.6f + emphasis) * density
            canvas.drawCircle(x, y, radius, paint)
            scratch.set(x - radius, y - radius, x + radius, y + radius)
            occupy(check = false)
        }
        // Home already labels the selected point in the actionable tooltip.
        for (index in data.nodes.indices) {
            val point = data.nodes[index]
            if (point === selectedPoint) continue
            val id = point.node.id
            val opacity = when {
                id in matches || id in related -> 1f
                id == fadingSelectionId -> 1f - selectionProgress
                selectedPoint == null && (zoom >= 1.6f || data.nodes.size <= 6) -> 1f
                else -> 0f
            }
            if (opacity > 0f) drawLabel(canvas, point, index, labelScale, opacity)
        }
        if (zoom < 1.6f && selectedPoint == null) for (index in data.regions.indices) {
            val region = data.regions[index]
            val halfWidth = regionWidths[index] * labelScale / 2
            val center = camera.screenX(region.labelCenter, width)
            if (center < 0 || center > width) continue
            val x = center.coerceIn(halfWidth, maxOf(halfWidth, width - halfWidth))
            val y = camera.screenY(region.nodeTop, height) - 14 * density - regionLabelPaint.descent()
            regionLabelPaint.color = palette[region.cluster % palette.size]
            if (reserveLabel(
                    x - halfWidth,
                    y + regionLabelPaint.ascent(),
                    x + halfWidth,
                    y + regionLabelPaint.descent()
                )
            ) {
                canvas.drawRoundRect(scratch, 4 * density, 4 * density, backdrop)
                canvas.drawText(regionLabels[index], x, y, regionLabelPaint)
            }
        }
    }

    private fun drawLabel(
        canvas: Canvas,
        point: GraphPoint,
        index: Int,
        zoom: Float,
        opacity: Float
    ) {
        if (opacity <= 0f || point.node.implication) return
        val x = camera.screenX(point.x, width)
        if (x < 0 || x > width) return
        val y = camera.screenY(point.y, height) + 13 * density - labelPaint.ascent()
        val labelWidth = labelWidths[index] * zoom
        if (y < 0 || y > height) return
        val remaining = width - labelWidth
        val left =
            (x - labelWidth / 2).coerceIn(remaining.coerceAtMost(0f), remaining.coerceAtLeast(0f))
        if (!reserveLabel(
                left,
                y + labelPaint.ascent(),
                left + labelWidth,
                y + labelPaint.descent()
            )
        ) return
        canvas.drawRoundRect(scratch, 4 * density, 4 * density, backdrop)
        labelPaint.color = ink
        labelPaint.alpha = (255 * opacity).toInt()
        canvas.drawText(labels[index], left, y, labelPaint)
    }

    private fun reserveLabel(left: Float, top: Float, right: Float, bottom: Float): Boolean {
        if (top < 0 || bottom > height) return false
        scratch.set(left - 4 * density, top - 2 * density, right + 4 * density, bottom + 2 * density)
        return occupy(check = true)
    }

    // One screen-space mask for visible nodes and labels; no per-frame rectangles or pairwise scans.
    private fun occupy(check: Boolean): Boolean {
        if (!scratch.intersect(0f, 0f, width.toFloat(), height.toFloat())) return false
        val left = (scratch.left / cell).toInt()
        val right = (scratch.right / cell).toInt()
        val top = (scratch.top / cell).toInt()
        val bottom = (scratch.bottom / cell).toInt()
        if (check) for (row in top..bottom) {
            for (i in row * columns + left..row * columns + right) if (occupied[i]) return false
        }
        for (row in top..bottom) occupied.fill(true, row * columns + left, row * columns + right + 1)
        return true
    }

    override fun onSaveInstanceState(): Parcelable = SavedState(super.onSaveInstanceState()).also {
        it.hasCamera = initialized
        it.x = camera.x; it.y = camera.y; it.zoom = camera.scale / fitScale; it.selectedId =
        selectedId
    }

    override fun onRestoreInstanceState(state: Parcelable?) {
        if (state !is SavedState) {
            super.onRestoreInstanceState(state); return
        }
        super.onRestoreInstanceState(state.superState)
        restored = state
        initializeCamera()
        updateSelection()
    }

    class SavedState : BaseSavedState {
        var hasCamera = false
        var x = 0f;
        var y = 0f;
        var zoom = 1f
        var selectedId: String? = null

        constructor(parent: Parcelable?) : super(parent)
        constructor(source: Parcel) : super(source) {
            hasCamera = source.readInt() != 0
            x = source.readFloat(); y = source.readFloat(); zoom = source.readFloat(); selectedId =
                source.readString()
        }

        override fun writeToParcel(out: Parcel, flags: Int) {
            super.writeToParcel(out, flags)
            out.writeInt(if (hasCamera) 1 else 0)
            out.writeFloat(x); out.writeFloat(y); out.writeFloat(zoom); out.writeString(selectedId)
        }

        companion object {
            @JvmField
            val CREATOR = object : Parcelable.Creator<SavedState> {
                override fun createFromParcel(source: Parcel) = SavedState(source)
                override fun newArray(size: Int): Array<SavedState?> = arrayOfNulls(size)
            }
        }
    }
}
