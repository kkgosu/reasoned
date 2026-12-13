package com.kkgosu.reasoned.ui.views

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import com.kkgosu.reasoned.R

/** Return unused form space to the lesson and allow long forms to scroll above the pinned action. */
class RuntimeSessionLayout(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val panel = findViewById<View>(R.id.question_panel)
        if (panel.visibility != View.VISIBLE) return
        val transcript = findViewById<View>(R.id.lesson_transcript)
        val scroll = panel.findViewById<ScrollView>(R.id.question_scroll)
        // A cached weighted measurement can leave the nested scroll at its previous final height.
        val overflow = scroll.getChildAt(0).measuredHeight - panel.measuredHeight
        val minimum = resources.getDimensionPixelSize(R.dimen.touch_target)
        val reserve = maxOf(minimum, (transcript.measuredHeight + panel.measuredHeight) / 4)
        val extra = minOf(overflow, (transcript.measuredHeight - reserve).coerceAtLeast(0))
        if (extra == 0) return
        // Only redistribute measured height: total size, margins and the composer's space stay intact.
        panel.measure(
            MeasureSpec.makeMeasureSpec(panel.measuredWidth, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(panel.measuredHeight + extra, MeasureSpec.EXACTLY)
        )
        transcript.measure(
            MeasureSpec.makeMeasureSpec(transcript.measuredWidth, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(transcript.measuredHeight - extra, MeasureSpec.EXACTLY)
        )
    }
}
