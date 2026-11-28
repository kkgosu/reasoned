package com.kkgosu.reasoned.ui.adapters

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.kkgosu.reasoned.R
import com.kkgosu.reasoned.model.LessonDisplayItem
import com.kkgosu.reasoned.model.LessonDisplayItem.AnsweredDisplayItem
import com.kkgosu.reasoned.model.LessonDisplayItem.AssessmentDisplayItem
import com.kkgosu.reasoned.model.LessonDisplayItem.FormulaDisplayItem
import com.kkgosu.reasoned.model.LessonDisplayItem.QuestionDisplayItem
import com.kkgosu.reasoned.model.LessonDisplayItem.Role
import com.kkgosu.reasoned.model.LessonDisplayItem.TextDisplayItem
import com.kkgosu.reasoned.ui.text.MarkdownContentView
import com.kkgosu.reasoned.ui.text.markdownBody
import com.kkgosu.reasoned.ui.text.setLessonMarkdown
import com.kkgosu.reasoned.ui.text.setToolMarkdown
import me.grishka.appkit.views.UsableRecyclerView

class LessonAdapter(
    private val markdown: io.noties.markwon.Markwon? = null,
    private val onClarify: ((Long, String) -> Unit)? = null,
) :
    UsableRecyclerView.Adapter<RecyclerView.ViewHolder>(null) {
    private var items: List<LessonDisplayItem> = emptyList()
    private var generating = false
    private val disclosures = mutableMapOf<Pair<Long, String>, Boolean>()

    init {
        setHasStableIds(true)
    }

    fun submit(next: List<LessonDisplayItem>, running: Boolean = false): Boolean {
        if (items == next && generating == running) return false
        val previous = items
        val wasGenerating = generating
        require(next.size >= previous.size && previous.indices.all { previous[it].id == next[it].id })
        items = next
        generating = running
        if (wasGenerating && !running) notifyItemRemoved(previous.size)
        previous.indices.forEach { index ->
            if (previous[index] != next[index]) notifyItemChanged(index, TEXT_CHANGED)
        }
        if (next.size > previous.size) notifyItemRangeInserted(
            previous.size,
            next.size - previous.size
        )
        if (!wasGenerating && running) notifyItemInserted(next.size)
        return true
    }

    override fun getItemCount() = items.size + if (generating) 1 else 0
    override fun getItemId(position: Int) =
        if (position == items.size) Long.MIN_VALUE else items[position].id

    override fun getItemViewType(position: Int) =
        if (position == items.size) R.layout.item_lesson_generating else when (items[position]) {
            is AssessmentDisplayItem -> R.layout.item_lesson_assessment
            is TextDisplayItem -> R.layout.item_lesson_text
            is FormulaDisplayItem -> R.layout.item_lesson_formula
            is QuestionDisplayItem -> R.layout.item_lesson_question
            is AnsweredDisplayItem -> R.layout.item_lesson_answered
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(viewType, parent, false)
        return when (viewType) {
            R.layout.item_lesson_assessment -> AssessmentHolder(view)
            R.layout.item_lesson_formula -> FormulaHolder(view)
            R.layout.item_lesson_question -> QuestionHolder(view)
            R.layout.item_lesson_answered -> AnsweredHolder(view)
            R.layout.item_lesson_generating -> object : RecyclerView.ViewHolder(view) {}
            else -> TextHolder(view)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is AssessmentHolder -> holder.bind(items[position] as AssessmentDisplayItem)
            is TextHolder -> holder.bind(items[position] as TextDisplayItem)
            is FormulaHolder -> holder.bind(items[position] as FormulaDisplayItem)
            is QuestionHolder -> holder.bind(items[position] as QuestionDisplayItem)
            is AnsweredHolder -> holder.bind(items[position] as AnsweredDisplayItem)
        }
    }

    override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder,
        position: Int,
        payloads: MutableList<Any>
    ) {
        if (holder is TextHolder && TEXT_CHANGED in payloads) {
            holder.bind(items[position] as TextDisplayItem)
        } else onBindViewHolder(holder, position)
    }

    private inner class TextHolder(view: View) : RecyclerView.ViewHolder(view) {
        val text: TextView = view.findViewById(R.id.item_text)
        private val label: TextView = view.findViewById(R.id.item_label)
        private val divider: View = view.findViewById(R.id.item_divider)
        private val band: View = view.findViewById(R.id.item_band)
        fun bind(item: TextDisplayItem) {
            text.setTextAppearance(if (item.role == Role.TITLE) R.style.TextAppearance_Harness_Title else R.style.TextAppearance_Harness_Prose)
            if (Build.VERSION.SDK_INT >= 28) text.isAccessibilityHeading = item.role == Role.TITLE
            val learner = item.role == Role.LEARNER
            val thinking = item.role == Role.THINKING
            val runtime = markdown != null
            val previous = items.getOrNull(bindingAdapterPosition - 1)
            divider.visibility = if (runtime && !learner &&
                (previous is AnsweredDisplayItem || previous is TextDisplayItem && previous.role == Role.LEARNER)
            ) View.VISIBLE else View.GONE
            band.setBackgroundResource(if (runtime && learner) R.drawable.learner_band else android.R.color.transparent)
            text.setTextColor(itemView.context.getColor(if (learner || thinking) R.color.muted_foreground else R.color.foreground))
            if (learner) text.setTypeface(text.typeface, Typeface.ITALIC)
            label.visibility =
                if (learner || thinking || item.role in setOf(
                        Role.QUESTION,
                        Role.FIGURE, Role.RESEARCH, Role.ASSESSMENT
                    )
                ) View.VISIBLE else View.GONE
            text.markdownBody.visibility = View.VISIBLE
            label.isEnabled = true
            if (learner || thinking) disclosure(
                label,
                text,
                item.id,
                "text",
                itemView.context.getString(if (thinking) R.string.transcript_agent_thinking else R.string.transcript_your_thinking),
                initiallyOpen = learner
            )
            else {
                label.setText(
                    when (item.role) {
                        Role.FIGURE -> R.string.diagram_reviewed; Role.RESEARCH -> R.string.research_report_label
                        Role.ASSESSMENT -> R.string.runtime_probe_assessment
                        else -> R.string.runtime_question
                    }
                )
                label.setOnClickListener(null)
                label.isEnabled = false
            }
            if (markdown != null && item.role != Role.TITLE) {
                if (item.role in setOf(Role.QUESTION, Role.PRACTICE)) markdown.setToolMarkdown(
                    text,
                    item.text
                )
                else markdown.setLessonMarkdown(text, item.text)
            } else {
                (text.parent as? MarkdownContentView)?.reset()
                text.text = item.text
            }
            val clarify = itemView.findViewById<View>(R.id.side_clarify)
            val available = onClarify != null && item.role in setOf(Role.PROSE, Role.PRACTICE) && item.text.isNotBlank()
            clarify.visibility = if (available) View.VISIBLE else View.GONE
            clarify.setOnClickListener(if (available) View.OnClickListener { onClarify?.invoke(item.id, item.text.take(4000)) } else null)
            fun selection(view: View) {
                if (view is TextView) view.customSelectionActionModeCallback = if (!available) null else object : ActionMode.Callback {
                    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                        menu.add(Menu.NONE, R.id.side_clarify, Menu.NONE, R.string.side_clarify)
                        return true
                    }
                    override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = false
                    override fun onActionItemClicked(mode: ActionMode, action: MenuItem): Boolean {
                        if (action.itemId != R.id.side_clarify) return false
                        val start = minOf(view.selectionStart, view.selectionEnd)
                        val end = maxOf(view.selectionStart, view.selectionEnd)
                        if (start >= 0 && end > start && end <= view.text.length) {
                            val quote = view.text.subSequence(start, end).toString().take(4000)
                            mode.finish()
                            onClarify?.invoke(item.id, quote)
                        }
                        return true
                    }
                    override fun onDestroyActionMode(mode: ActionMode) {}
                }
                if (view is ViewGroup) for (i in 0 until view.childCount) selection(view.getChildAt(i))
            }
            selection(text.markdownBody)
        }
    }

    private inner class AssessmentHolder(view: View) : RecyclerView.ViewHolder(view) {
        fun bind(item: AssessmentDisplayItem) = with(itemView) {
            val strands = findViewById<LinearLayout>(R.id.assessment_strands)
            strands.removeAllViews()
            item.assessment.strands.forEach { strand ->
                val padding = resources.getDimensionPixelSize(R.dimen.space_12)
                val block = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(padding, padding, padding, padding)
                    background = GradientDrawable().apply {
                        cornerRadius = resources.getDimension(R.dimen.radius_12)
                        setColor(context.getColor(R.color.background))
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = resources.getDimensionPixelSize(R.dimen.space_8) }
                }
                block.addView(TextView(context).apply {
                    setTextAppearance(R.style.TextAppearance_Harness_Prose)
                    setTypeface(typeface, Typeface.BOLD)
                    text = strand.strand
                    setTextIsSelectable(true)
                    if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
                })
                val body = TextView(context).apply {
                    setTextAppearance(R.style.TextAppearance_Harness_Prose)
                    setTextColor(context.getColor(R.color.muted_foreground))
                    setLineSpacing(0f, 1.5f)
                    setTextIsSelectable(true)
                }
                block.addView(MarkdownContentView(context).apply { addView(body) })
                if (markdown == null) body.text = strand.assessment
                else markdown.setLessonMarkdown(body, strand.assessment)
                strands.addView(block)
            }
            val summary = findViewById<TextView>(R.id.assessment_summary)
            if (markdown == null) summary.text = item.assessment.summary
            else markdown.setLessonMarkdown(summary, item.assessment.summary)
            summary.markdownBody.visibility = if (item.assessment.summary.isBlank()) View.GONE else View.VISIBLE
        }
    }

    private fun disclosure(
        toggle: TextView,
        body: View,
        id: Long,
        key: String,
        title: String,
        initiallyOpen: Boolean = false
    ) {
        val content = (body as? TextView)?.markdownBody ?: body
        fun render() {
            val open = disclosures[id to key] ?: initiallyOpen
            content.visibility = if (open) View.VISIBLE else View.GONE
            toggle.text = toggle.context.getString(
                if (open) R.string.transcript_close else R.string.transcript_open,
                title
            )
            if (Build.VERSION.SDK_INT >= 30) toggle.stateDescription =
                toggle.context.getString(if (open) R.string.transcript_expanded else R.string.transcript_collapsed)
        }
        render()
        toggle.setOnClickListener {
            disclosures[id to key] = content.visibility != View.VISIBLE; render()
        }
    }

    private inner class AnsweredHolder(view: View) : RecyclerView.ViewHolder(view) {
        fun bind(item: AnsweredDisplayItem) = with(itemView) {
            val label = findViewById<TextView>(R.id.answered_label)
            val graded =
                !item.dontKnow && item.correctValues.isNotEmpty() && item.selectedValues.isNotEmpty()
            val correct = item.selectedValues.toSet() == item.correctValues.toSet()
            val title = context.getString(
                when {
                    item.phase == "probe" -> R.string.transcript_probe
                    item.questionType == "predict" -> R.string.transcript_predict
                    item.questionType == "ask" -> R.string.runtime_question
                    else -> R.string.transcript_check
                }
            )
            label.text = when {
                item.dontKnow -> "$title · ${context.getString(R.string.runtime_dont_know)}"
                graded -> "$title · ${context.getString(if (correct) R.string.transcript_correct else R.string.transcript_incorrect)}"
                else -> title
            }
            label.setTextColor(
                context.getColor(
                    if (graded) {
                        if (correct) R.color.answer_correct else R.color.answer_incorrect
                    } else R.color.muted_foreground
                )
            )
            fun text(view: TextView, source: String, authored: Boolean = true) {
                if (markdown == null) view.text =
                    source else if (authored) markdown.setToolMarkdown(view, source)
                else markdown.setLessonMarkdown(view, source)
            }
            text(
                findViewById(R.id.answered_question),
                listOf(item.question, item.details).filter { it.isNotBlank() }.joinToString("\n\n")
            )
            val choices = findViewById<LinearLayout>(R.id.answered_choices)
            choices.removeAllViews()
            item.choices.forEachIndexed { index, choice ->
                val selected = !item.dontKnow && item.values[index] in item.selectedValues
                val key = item.values[index] in item.correctValues
                val color = context.getColor(
                    when {
                        key -> R.color.answer_correct; selected && graded -> R.color.answer_incorrect; selected -> R.color.foreground; else -> R.color.border
                    }
                )
                choices.addView(TextView(context).apply {
                    setTextAppearance(R.style.TextAppearance_Harness_Prose)
                    setTextColor(context.getColor(if (selected || key) R.color.foreground else R.color.muted_foreground))
                    setTextIsSelectable(true)
                    val padding = resources.getDimensionPixelSize(R.dimen.space_12)
                    setPadding(padding, padding, padding, padding)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = resources.getDimensionPixelSize(R.dimen.space_8)
                    }
                    background = GradientDrawable().apply {
                        cornerRadius = resources.getDimension(R.dimen.space_12)
                        setStroke(resources.displayMetrics.density.toInt().coerceAtLeast(1), color)
                        setColor(
                            if (selected) (color and 0x00FFFFFF) or 0x18000000 else context.getColor(
                                R.color.surface
                            )
                        )
                    }
                    text(
                        this,
                        (if (key) "✓  " else if (selected && graded) "✗  " else if (selected) "•  " else "") +
                                listOf(
                                    choice,
                                    item.descriptions.getOrNull(index).orEmpty()
                                ).filter { it.isNotBlank() }.joinToString("\n\n")
                    )
                    contentDescription = when {
                        key -> context.getString(
                            R.string.transcript_key,
                            choice
                        ); selected -> context.getString(
                            R.string.transcript_selected,
                            choice
                        ); else -> choice
                    }
                })
            }
            findViewById<TextView>(R.id.answered_text).apply {
                markdownBody.visibility =
                    if (!item.dontKnow && item.selectedValues.isNotEmpty()) View.GONE else View.VISIBLE
                text(
                    this,
                    if (item.dontKnow) context.getString(R.string.runtime_dont_know) else item.answer,
                    authored = false
                )
            }
            val confidence = item.confidence?.takeUnless { item.dontKnow }
            findViewById<ProgressBar>(R.id.answered_confidence).apply {
                visibility = if (confidence == null) View.GONE else View.VISIBLE
                progress = confidence ?: 0
                progressTintList = ColorStateList.valueOf(context.confidenceColor(confidence ?: 0))
            }
            findViewById<TextView>(R.id.answered_confidence_label).apply {
                visibility = if (confidence == null) View.GONE else View.VISIBLE
                text = confidence?.let { context.getString(R.string.transcript_confidence, it) }
                    .orEmpty()
            }
            val thinking = findViewById<TextView>(R.id.answered_thinking)
            text(thinking, item.thinking, authored = false)
            findViewById<TextView>(R.id.answered_thinking_toggle).apply {
                visibility = if (item.thinking.isBlank()) View.GONE else View.VISIBLE
                disclosure(
                    this,
                    thinking,
                    item.id,
                    "thinking",
                    context.getString(R.string.transcript_your_thinking)
                )
                if (item.thinking.isBlank()) thinking.markdownBody.visibility = View.GONE
            }
            val reading = findViewById<TextView>(R.id.answered_reading)
            text(reading, item.readingThinking, authored = false)
            findViewById<TextView>(R.id.answered_reading_toggle).apply {
                visibility = if (item.readingThinking.isBlank()) View.GONE else View.VISIBLE
                disclosure(
                    this,
                    reading,
                    item.id,
                    "reading",
                    context.getString(R.string.transcript_reading_thinking)
                )
                if (item.readingThinking.isBlank()) reading.markdownBody.visibility = View.GONE
            }
            val why = findViewById<TextView>(R.id.answered_why)
            text(
                why,
                listOf(
                    if (item.choices.isEmpty()) item.correctAnswer else item.values.indices.filter { item.values[it] in item.correctValues }
                        .joinToString("\n") { item.choices[it] },
                    item.explanation
                ).filter { it.isNotBlank() }.distinct()
                    .joinToString("\n\n")
            )
            findViewById<TextView>(R.id.answered_why_toggle).apply {
                visibility = if (item.correctAnswer.isBlank()) View.GONE else View.VISIBLE
                disclosure(
                    this,
                    why,
                    item.id,
                    "why",
                    context.getString(if (item.choices.isEmpty()) R.string.transcript_reference else R.string.transcript_why),
                    initiallyOpen = item.choices.isEmpty() && item.questionType != "predict"
                )
                if (item.correctAnswer.isBlank()) why.markdownBody.visibility = View.GONE
            }
        }
    }

    private class FormulaHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val text: TextView = view.findViewById(R.id.item_formula)
        fun bind(item: FormulaDisplayItem) {
            text.text = item.text
            text.contentDescription = item.spoken
            // A recycled equation must not inherit another equation's horizontal scroll.
            itemView.scrollTo(0, 0)
        }
    }

    private class QuestionHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val label: TextView = view.findViewById(R.id.item_answer_label)
        private val answer: TextView = view.findViewById(R.id.item_answer)
        private val thinking: TextView = view.findViewById(R.id.item_thinking)
        fun bind(item: QuestionDisplayItem) {
            label.text = item.confidence?.let {
                itemView.context.getString(
                    R.string.your_answer_confidence,
                    it
                )
            }
                ?: itemView.context.getString(R.string.your_answer)
            answer.text = item.answer
            thinking.text = item.thinking
            thinking.visibility = if (item.thinking.isBlank()) View.GONE else View.VISIBLE
        }
    }

    private companion object {
        const val TEXT_CHANGED = "text"
    }
}

internal fun Context.confidenceColor(value: Int): Int = getColor(
    intArrayOf(
        R.color.confidence_0, R.color.confidence_1, R.color.confidence_2,
        R.color.confidence_3, R.color.confidence_4, R.color.confidence_5,
    )[(value.coerceIn(0, 100) + 10) / 20]
)
