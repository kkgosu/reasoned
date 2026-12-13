package com.kkgosu.reasoned.fragments

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.kkgosu.reasoned.BuildConfig
import com.kkgosu.reasoned.R
import com.kkgosu.reasoned.ReasonedApplication
import com.kkgosu.reasoned.model.StudyPlan
import com.kkgosu.reasoned.model.validateDag
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.grishka.appkit.Nav
import me.grishka.appkit.fragments.ToolbarFragment

/** Progress styling is presentation-only; the saved transcript's plan diagram stays monochrome. */
internal fun StudyPlan.progressDiagramMarkdown(context: Context, protocol: String): String =
    progressDiagramMarkdown(context, positions(protocol))

private fun StudyPlan.progressDiagramMarkdown(context: Context, position: Pair<String?, Set<String>>): String = buildString {
    val (current, visited) = position
    fun covered(id: String) = id == current || id in visited
    fun color(resource: Int) = "#%06x".format(context.getColor(resource) and 0xffffff)
    val ink = color(R.color.foreground)
    val border = color(R.color.outline)
    append(diagramMarkdown().removeSuffix("```"))
    append("classDef visited fill:${color(R.color.background)},fill-opacity:0.5,stroke:$ink,color:$ink\n")
    append("classDef current fill:${color(R.color.plan_current)},fill-opacity:0.12,stroke:$ink,color:$ink,font-weight:bold\n")
    append("classDef upcoming fill:${color(R.color.surface)},stroke:$border,color:${color(R.color.muted_foreground)}\n")
    nodes.forEachIndexed { index, node ->
        val status = when {
            node.id == current -> "current"
            node.id in visited -> "visited"
            else -> "upcoming"
        }
        append("class n$index $status\n")
    }
    edges.forEachIndexed { index, (from, to) ->
        append("linkStyle $index stroke:${if (covered(from) && covered(to)) ink else border}\n")
    }
    append("```")
}

class SessionPlanFragment : ToolbarFragment(R.layout.fragment_shell) {
    private var scope: CoroutineScope? = null
    private val sample get() = BuildConfig.DEBUG && arguments?.getBoolean("sample") == true

    override fun onCreateContentView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        setTitle(if (sample) R.string.sample_plan_title else R.string.learning_plan)
        val views = inflater.inflate(R.layout.fragment_session_plan, container, false)
        val app = inflater.context.applicationContext as ReasonedApplication
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { visible ->
            visible.launch {
                val status = views.findViewById<TextView>(R.id.plan_status)
                try {
                    val lesson = if (BuildConfig.DEBUG && sample) app.sampleLesson() else null
                    val sessionId = lesson?.sessionId ?: arguments!!.getString("session")!!
                    val store = lesson?.store ?: app.sessions
                    val (saved, title) = withContext(Dispatchers.IO) { store.load(sessionId) to store.sessionTitle(sessionId) }
                    views.findViewById<TextView>(R.id.plan_title).text = title
                    val updates = (lesson?.runtime ?: app.runtime).state.map { active ->
                        val session = active?.takeIf { it.id == sessionId } ?: saved
                        session?.plan to (session?.nativeRecord?.state()?.let { it.current to it.visited }
                            ?: session?.plan?.positions(session.protocol) ?: (null to emptySet()))
                    }
                    updates.distinctUntilChanged()
                        .collect { (plan, position) ->
                            render(views, plan, position)
                        }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    status.setText(R.string.runtime_storage_error)
                }
            }
        }
        return views
    }

    private fun render(views: View, plan: StudyPlan?, position: Pair<String?, Set<String>>) {
        val list = views.findViewById<LinearLayout>(R.id.plan_nodes)
        val status = views.findViewById<TextView>(R.id.plan_status)
        val progress = views.findViewById<ProgressBar>(R.id.plan_progress)
        val graph = views.findViewById<View>(R.id.plan_graph)
        list.removeAllViews()
        progress.visibility = if (plan == null) View.GONE else View.VISIBLE
        graph.visibility = progress.visibility
        if (plan == null) {
            status.setText(R.string.plan_missing)
            return
        }
        val (current, visited) = position
        val nodes = plan.nodes.associateBy { it.id }
        val order = validateDag(nodes.keys, plan.edges)
        val requires = plan.edges.groupBy({ it.second }, { it.first })
        val linear = order.zipWithNext().all { (a, b) -> requires[b] == listOf(a) }
        val count = order.count { it == current || it in visited }
        status.text = getString(R.string.plan_progress, count, order.size)
        progress.max = order.size
        progress.progress = count
        val inflater = LayoutInflater.from(views.context)
        order.forEachIndexed { index, id ->
            val node = nodes.getValue(id)
            val row = inflater.inflate(R.layout.item_plan_step, list, false)
            val stepStatus = when {
                id == current -> R.string.plan_current
                id in visited -> R.string.plan_visited
                else -> R.string.plan_upcoming
            }
            row.findViewById<TextView>(R.id.step_marker).apply {
                text = (index + 1).toString()
                if (id == current) {
                    backgroundTintList = ColorStateList.valueOf(context.getColor(R.color.foreground))
                    setTextColor(context.getColor(R.color.background))
                } else if (id in visited) {
                    backgroundTintList = ColorStateList.valueOf(context.getColor(R.color.selected_surface))
                    setTextColor(context.getColor(R.color.foreground))
                }
            }
            if (!linear || index == order.lastIndex) row.findViewById<View>(R.id.step_connector).visibility = View.GONE
            row.findViewById<TextView>(R.id.step_details).text = SpannableStringBuilder().apply {
                val flags = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                append(if (linear) node.title else getString(R.string.plan_dependencies, index + 1, node.title))
                val titleLength = length
                if (id == current) setSpan(StyleSpan(Typeface.BOLD), 0, length, flags)
                append("\n").append(getString(stepStatus))
                if (node.summary.isNotBlank()) append("\n").append(node.summary)
                val parents = requires[id].orEmpty()
                if (!linear && parents.isNotEmpty()) {
                    val names = parents.joinToString("; ") {
                        getString(R.string.plan_dependencies, order.indexOf(it) + 1, nodes.getValue(it).title)
                    }
                    append("\n").append(getString(R.string.plan_requires, names))
                }
                setSpan(ForegroundColorSpan(views.context.getColor(R.color.muted_foreground)),
                    titleLength + 1, length, flags)
            }
            list.addView(row)
        }
        graph.setOnClickListener {
            val source = plan.progressDiagramMarkdown(views.context, position)
                .removePrefix("```mermaid\n").removeSuffix("```")
            Nav.go(activity, DiagramFragment::class.java, Bundle().apply {
                putString("kind", "mermaid")
                putString("source", source)
                putString("label", getString(R.string.learning_plan))
            })
        }
    }

    override fun onDestroyView() {
        scope?.cancel(); scope = null; super.onDestroyView()
    }
}
