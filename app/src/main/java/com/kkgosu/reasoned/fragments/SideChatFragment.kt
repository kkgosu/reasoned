package com.kkgosu.reasoned.fragments

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.kkgosu.reasoned.BuildConfig
import com.kkgosu.reasoned.R
import com.kkgosu.reasoned.ReasonedApplication
import com.kkgosu.reasoned.model.LessonDisplayItem.Role
import com.kkgosu.reasoned.model.LessonDisplayItem.TextDisplayItem
import com.kkgosu.reasoned.ui.adapters.LessonAdapter
import com.kkgosu.reasoned.ui.text.lessonMarkdown
import com.kkgosu.reasoned.ui.text.runtimeError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import me.grishka.appkit.fragments.ToolbarFragment

/** A passage-bound conversation, not a second lesson or a second navigation stack. */
class SideChatFragment : ToolbarFragment(R.layout.fragment_shell) {
    private val app get() = activity.application as ReasonedApplication
    private val sample get() = BuildConfig.DEBUG && arguments?.getBoolean("sample") == true
    private val runtime get() = if (BuildConfig.DEBUG && sample) app.sampleLesson().runtime else app.runtime
    private val sessionId get() = arguments!!.getString("session")!!
    private val threadId get() = arguments!!.getString("thread")!!
    private var visible: CoroutineScope? = null
    private var list: RecyclerView? = null
    private var composer: EditText? = null
    private var action: Button? = null
    private var status: TextView? = null
    private var adapter = LessonAdapter()
    private var rendering = false
    private var followReply = false

    override fun onCreateContentView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        setTitle(R.string.side_title)
        val view = inflater.inflate(R.layout.fragment_side_chat, container, false)
        val editor = view.findViewById<EditText>(R.id.side_composer)
        composer = editor
        status = view.findViewById(R.id.side_status)
        action = view.findViewById<Button>(R.id.side_send).apply {
            setOnClickListener {
                val thread = runtime.state.value?.takeIf { it.id == sessionId }?.sideChats?.firstOrNull { it.id == threadId }
                    ?: return@setOnClickListener
                if (thread.running) runtime.stop()
                else {
                    val question = editor.text.toString().ifBlank {
                        thread.messages.lastOrNull { it.role == "user" }?.text.orEmpty()
                    }
                    if (!(BuildConfig.DEBUG && sample) || !app.sampleLesson().atLimit(runtime.state.value!!)) {
                        followReply = true
                        runtime.askSide(threadId, question)
                    } else status?.apply { setText(R.string.side_limit); visibility = View.VISIBLE }
                }
            }
        }
        editor.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (!rendering) runtime.editSide(threadId, s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        adapter = LessonAdapter(lessonMarkdown(inflater.context), sideChat = true)
        list = view.findViewById<RecyclerView>(R.id.side_transcript).apply {
            layoutManager = LinearLayoutManager(inflater.context)
            adapter = this@SideChatFragment.adapter
        }
        return view
    }

    override fun onShown() {
        super.onShown()
        visible?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        visible = scope
        scope.launch {
            runtime.open(sessionId).join()
            runtime.state.collect { session ->
                val thread = session?.takeIf { it.id == sessionId }?.sideChats?.firstOrNull { it.id == threadId }
                if (thread == null) {
                    status?.apply { setText(R.string.side_unavailable); visibility = View.VISIBLE }
                    return@collect
                }
                val editor = composer ?: return@collect
                val rows = buildList {
                    add(TextDisplayItem(0, if (sample) getString(R.string.side_offline) else
                        getString(R.string.side_notice, session.model, app.providerLabel(session.connection))))
                    add(TextDisplayItem(1, thread.quote))
                    thread.messages.forEachIndexed { index, message ->
                        val role = if (message.role == "user") Role.SIDE_USER else Role.SIDE_HELPER
                        val quote = if (message.quote.isNotEmpty() && message.quote != thread.quote)
                            "> ${message.quote.replace("\n", "\n> ")}\n\n" else ""
                        val incomplete = if (message.status in setOf("error", "interrupted"))
                            "\n\n${getString(R.string.side_incomplete)}" else ""
                        add(TextDisplayItem(index + 2L, "$quote${message.text}$incomplete", role))
                    }
                }
                val appended = rows.size > adapter.itemCount
                val follow = (followReply && appended) || list?.let { !it.canScrollVertically(1) } == true
                if (adapter.submit(rows, thread.running) && follow && thread.messages.isNotEmpty()) {
                    list?.scrollToPosition(adapter.itemCount - 1)
                    if (appended) followReply = false
                }
                rendering = true
                if (editor.text.toString() != thread.draft) editor.setText(thread.draft)
                editor.isEnabled = !thread.running
                val retry = thread.draft.isBlank() && thread.messages.lastOrNull()?.status in setOf("error", "interrupted")
                action?.apply {
                    isEnabled = thread.running || thread.draft.isNotBlank() || retry
                    val label = getString(if (thread.running) R.string.stop_stream else if (retry) R.string.side_retry else R.string.runtime_send)
                    if (contentDescription != label) {
                        contentDescription = label
                        tooltipText = label
                        setCompoundDrawablesRelativeWithIntrinsicBounds(
                            if (thread.running) R.drawable.ic_stop else if (retry) R.drawable.ic_retry else R.drawable.ic_send,
                            0, 0, 0
                        )
                    }
                }
                val reply = thread.messages.lastOrNull { it.role == "assistant" }
                status?.apply {
                    text = when {
                        thread.error == "interrupted" -> getString(R.string.side_incomplete)
                        thread.error.isNotEmpty() -> context.runtimeError(thread.error)
                        reply != null && !thread.running && (reply.inputTokens == null || reply.outputTokens == null) ->
                            getString(R.string.side_usage_unknown)
                        reply != null && !thread.running -> getString(R.string.side_usage, reply.inputTokens, reply.outputTokens)
                        else -> ""
                    }
                    visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
                }
                rendering = false
            }
        }
        scope.launch {
            runtime.failure.collect { reason ->
                if (reason.isNotEmpty()) status?.apply { text = context.runtimeError(reason); visibility = View.VISIBLE }
            }
        }
    }

    override fun onHidden() {
        runtime.stop()
        visible?.cancel(); visible = null
        super.onHidden()
    }

    override fun onDestroyView() {
        visible?.cancel(); visible = null
        list?.adapter = null
        list = null; composer = null; action = null; status = null
        super.onDestroyView()
    }
}
