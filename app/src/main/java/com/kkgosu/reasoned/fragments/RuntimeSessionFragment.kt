package com.kkgosu.reasoned.fragments

import android.animation.ValueAnimator
import android.app.AlertDialog
import android.app.Dialog
import android.content.Intent
import com.kkgosu.reasoned.ui.LessonFilePicker
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.transition.ChangeBounds
import android.transition.Fade
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsAnimation
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView
import com.kkgosu.reasoned.BuildConfig
import com.kkgosu.reasoned.MainActivity
import com.kkgosu.reasoned.R
import com.kkgosu.reasoned.ReasonedApplication
import com.kkgosu.reasoned.api.ChatGptAuth
import com.kkgosu.reasoned.api.Connections
import com.kkgosu.reasoned.api.ProviderFailure
import com.kkgosu.reasoned.controllers.extractionStatus
import com.kkgosu.reasoned.model.LessonDisplayItem.Role
import com.kkgosu.reasoned.model.NativeQuestion
import com.kkgosu.reasoned.model.RuntimeSession
import com.kkgosu.reasoned.storage.extractionUsage
import com.kkgosu.reasoned.storage.uncovered
import com.kkgosu.reasoned.ui.ChoiceBottomSheet
import com.kkgosu.reasoned.ui.adapters.LessonAdapter
import com.kkgosu.reasoned.ui.adapters.rowLabel
import com.kkgosu.reasoned.ui.adapters.TextListAdapter
import com.kkgosu.reasoned.ui.text.lessonMarkdown
import com.kkgosu.reasoned.ui.text.runtimeError
import com.kkgosu.reasoned.ui.text.setToolMarkdown
import io.noties.markwon.Markwon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.grishka.appkit.Nav
import me.grishka.appkit.fragments.ToolbarFragment

class RuntimeSessionFragment : ToolbarFragment(R.layout.fragment_shell) {
    private class SessionViews(val root: View) {
        val shortWindow = root.resources.configuration.screenHeightDp < 480
        val lessonList: RecyclerView = root.findViewById(R.id.lesson_list)
        val lessonStatus: TextView = root.findViewById(R.id.lesson_status)
        val knowledgeStatus: TextView = root.findViewById(R.id.knowledge_status)
        val questionPanel: View = root.findViewById(R.id.question_panel)
        val dockShell: View = root.findViewById(R.id.dock_shell)
        val questionScroll: ScrollView = root.findViewById(R.id.question_scroll)
        val questionHeading: TextView = root.findViewById(R.id.question_heading)
        val questionText: TextView = root.findViewById(R.id.question_text)
        val questionOptions: LinearLayout = root.findViewById(R.id.question_options)
        val questionThinking: EditText = root.findViewById(R.id.question_thinking)
        val readingThinking: EditText = root.findViewById(R.id.question_reading_thinking)
        val dontKnow: CheckBox = root.findViewById(R.id.question_dont_know)
        val questionConfidence: SeekBar = root.findViewById(R.id.question_confidence)
        val confidenceEndpoints: View = root.findViewById(R.id.confidence_endpoints)
        val sessionTools: View = root.findViewById(R.id.session_tools)
        val confidenceLabel: TextView = root.findViewById(R.id.confidence_label)
        val lessonComposer: EditText = root.findViewById(R.id.lesson_composer)
        val composerAction: Button = root.findViewById(R.id.composer_action)
        val revealQuestion: Button = root.findViewById(R.id.reveal_question)
        val collapseQuestion: Button = root.findViewById(R.id.collapse_question)
        val sessionModel: Button = root.findViewById(R.id.session_model)
        val sessionThinking: Button = root.findViewById(R.id.session_thinking)
        val scrollButton: View = root.findViewById(R.id.scroll_to_bottom)
    }

    private var pageViews: SessionViews? = null
    private var filePicker: LessonFilePicker? = null
    private val attachmentBack = Runnable { filePicker?.closeMenu() }
    private var adapter = LessonAdapter()
    private var scope: CoroutineScope? = null
    private var dialog: Dialog? = null
    private var markdown: Markwon? = null
    private var rendering = false
    private var loadingModels = false
    private var imeAnimations = 0
    private var followingTail = false
    private val app get() = activity.application as ReasonedApplication
    private val sample get() = BuildConfig.DEBUG && arguments?.getBoolean("sample") == true
    private val runtime get() = if (BuildConfig.DEBUG && sample) app.sampleLesson().runtime else app.runtime
    private val sessionId get() = if (BuildConfig.DEBUG && sample) app.sampleLesson().sessionId else arguments!!.getString("session")!!

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(true)
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        if (sample) {
            menu.add(Menu.NONE, R.id.session_context, Menu.NONE, R.string.runtime_context)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
            menu.add(Menu.NONE, R.id.session_plan, Menu.NONE, R.string.learning_plan)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
            return
        }
        inflater.inflate(R.menu.runtime_session, menu)
        val state = runtime.state.value?.takeIf { it.id == sessionId }
        val capacity = state?.let { app.modelCatalog.model(it.connection, it.model)?.window } ?: 0
        val percent = if (state != null && state.contextTokens > 0 && capacity > 0)
            ((state.contextTokens.toDouble() / capacity) * 100).toInt().coerceIn(0, 100) else null
        menu.findItem(R.id.session_context).title = getString(R.string.runtime_context_menu,
            percent?.let { getString(R.string.runtime_context_percent, it) } ?: getString(R.string.runtime_context_unknown))
        menu.findItem(R.id.session_steer).apply {
            isVisible = state?.nativeRecord != null && state.status == "running" && !state.compacting
            isEnabled = state?.nativeTurn?.isNotEmpty() == true
        }
        menu.findItem(R.id.question_dismiss).apply {
            isVisible = state?.nativeRecord != null && state.question != null
            isEnabled = state?.status != "running"
        }
        menu.findItem(R.id.practice_dismiss).apply {
            isVisible = state?.activeProblem != null; isEnabled = state?.status != "running"
        }
        menu.findItem(R.id.session_mechanic).apply {
            isVisible = state?.phase != "practice"; isEnabled =
            state?.status !in setOf("running", "complete")
        }
        menu.findItem(R.id.session_plan).isVisible = state?.phase != "practice"
        menu.findItem(R.id.session_update_graph).isVisible = state?.phase != "practice"
        menu.findItem(R.id.session_research).apply {
            isVisible = state?.nativeRecord == null
            isChecked = state?.researchAllowed == true; isEnabled = state?.status != "running"
        }
        menu.findItem(R.id.session_update_graph)?.apply {
            setTitle(if (app.extraction.state.value.running) R.string.knowledge_stop else R.string.knowledge_update)
            isEnabled = runtime.state.value?.status != "running"
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.session_context -> { showContext(); true }
        R.id.session_mechanic -> {
            val state = runtime.state.value?.takeIf {
                it.id == sessionId && it.status !in setOf(
                    "running",
                    "complete"
                )
            }
            if (state != null) dialog =
                AlertDialog.Builder(content.context).setTitle(R.string.runtime_mechanic_note)
                    .setView(TextListAdapter(
                        listOf(content.context.getString(R.string.runtime_mechanic_choice), content.context.getString(R.string.runtime_mechanic_recall)),
                        R.layout.item_sheet_choice,
                        isChecked = { it == if (state.mechanic == "recall") 1 else 0 },
                        onClick = { index ->
                            runtime.chooseMechanic(if (index == 1) "recall" else "choice")
                            dialog?.dismiss()
                        }
                    ).createView(content.context)).setNegativeButton(android.R.string.cancel, null)
                    .setOnDismissListener { dialog = null }.show()
            true
        }

        R.id.session_steer -> {
            val content = LayoutInflater.from(this.content.context).inflate(R.layout.dialog_session_name, null)
            val input = content.findViewById<EditText>(R.id.session_name).apply {
                setHint(R.string.native_steer_hint)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                setSingleLine(false); minLines = 2; maxLines = 4
            }
            val prompt = AlertDialog.Builder(content.context).setTitle(R.string.native_steer)
                .setMessage(R.string.native_steer_note).setView(content)
                .setPositiveButton(R.string.runtime_send, null)
                .setNegativeButton(android.R.string.cancel, null)
                .setOnDismissListener { dialog = null }.create()
            dialog = prompt; prompt.show()
            prompt.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                scope?.launch {
                    val button = prompt.getButton(AlertDialog.BUTTON_POSITIVE)
                    button.isEnabled = false
                    try {
                        if (runtime.steer(sessionId, input.text.toString())) prompt.dismiss()
                        else input.error = input.context.getString(R.string.native_steer_unavailable)
                    } finally { button.isEnabled = true }
                }
            }
            true
        }

        R.id.question_dismiss -> {
            val callId = runtime.state.value?.takeIf { it.id == sessionId }?.question?.callId
            if (callId != null) dialog = AlertDialog.Builder(content.context).setTitle(R.string.runtime_question_dismiss)
                .setMessage(R.string.runtime_question_dismiss_warning)
                .setPositiveButton(android.R.string.ok) { _, _ -> runtime.dismissQuestion(callId) }
                .setNegativeButton(android.R.string.cancel, null)
                .setOnDismissListener { dialog = null }.show()
            true
        }

        R.id.practice_dismiss -> {
            dialog = AlertDialog.Builder(content.context).setTitle(R.string.practice_dismiss)
                .setMessage(R.string.practice_dismiss_warning)
                .setPositiveButton(android.R.string.ok) { _, _ -> runtime.dismissProblem() }
                .setNegativeButton(android.R.string.cancel, null)
                .setOnDismissListener { dialog = null }.show()
            true
        }

        R.id.session_sources -> {
            Nav.go(
                activity,
                ResearchSourcesFragment::class.java,
                Bundle().apply { putString("session", sessionId) }); true
        }

        R.id.session_research -> {
            if (runtime.state.value?.researchAllowed == true) runtime.allowResearch(false)
            else dialog = AlertDialog.Builder(content.context).setTitle(R.string.research_enable_warning)
                .setMessage(R.string.research_permission)
                .setPositiveButton(R.string.research_enable) { _, _ -> runtime.allowResearch(true) }
                .setNegativeButton(android.R.string.cancel, null)
                .setOnDismissListener { dialog = null }.show()
            true
        }

        R.id.session_plan -> {
            Nav.go(
                activity,
                SessionPlanFragment::class.java,
                Bundle().apply { putString("session", sessionId); putBoolean("sample", sample) }); true
        }

        R.id.session_update_graph -> {
            if (app.extraction.state.value.running) app.extraction.stop()
            else runtime.state.value?.takeIf { it.id == sessionId && it.status != "running" }
                ?.let { app.extraction.start(it) }
            true
        }

        else -> super.onOptionsItemSelected(item)
    }

    private fun clarify(anchor: Long, quote: String) {
        val state = runtime.state.value?.takeIf { it.id == sessionId } ?: return
        if (state.status == "running") {
            Toast.makeText(activity, R.string.side_busy, Toast.LENGTH_SHORT).show(); return
        }
        scope?.launch {
            try {
                val thread = runtime.sideChat(sessionId, anchor, quote)
                Nav.go(activity, SideChatFragment::class.java, Bundle().apply {
                    putString("session", sessionId); putString("thread", thread); putBoolean("sample", sample)
                })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Toast.makeText(activity, activity.runtimeError((error as? com.kkgosu.reasoned.api.ProviderFailure)?.reason
                    ?: "side_unavailable"), Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun wantsCustomNavigationIcon() = true
    override fun getNavigationIconDrawableResource() = R.drawable.ic_menu
    override fun onToolbarNavigationClick() = (activity as MainActivity).openDrawer()

    override fun onCreateContentView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        setTitle(if (sample) R.string.sample_session_title else R.string.runtime_session_title)
        val views = SessionViews(inflater.inflate(R.layout.fragment_runtime_session, container, false))
        pageViews = views
        markdown = lessonMarkdown(inflater.context)
        adapter = LessonAdapter(markdown, ::clarify)
        val list = views.lessonList
        val options = views.questionOptions
        val thinking = views.questionThinking
        val readingThinking = views.readingThinking
        val dontKnow = views.dontKnow
        val composer = views.lessonComposer
        // Keep the question scrollable even with multiline drafts on short landscape windows.
        if (views.shortWindow) {
            thinking.maxLines = 1
            readingThinking.maxLines = 1
            composer.maxLines = 1
        }
        val confidence = views.questionConfidence
        list.layoutManager = LinearLayoutManager(inflater.context)
        list.itemAnimator = null
        list.adapter = adapter
        val scrollButton = views.scrollButton
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy < 0) followingTail = false
                updateScrollButton(views)
            }
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) followingTail = false
                if (newState == RecyclerView.SCROLL_STATE_IDLE && followingTail) list.post {
                    if (followingTail) alignTranscriptEnd(list)
                }
            }
        })
        list.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            updateScrollButton(views)
            // LaTeX/table reflow or dock/IME resizing can change the last row after a jump finishes.
            if (followingTail) list.post {
                if (followingTail && list.scrollState == RecyclerView.SCROLL_STATE_IDLE) alignTranscriptEnd(list)
            }
        }
        scrollButton.setOnClickListener { scrollToBottom(list, smooth = true) }
        fun edit() {
            if (!rendering) runtime.state.value?.takeIf { it.id == sessionId }?.let { state ->
                saveDraft(views, state)
            }
        }
        thinking.onEdit(::edit)
        readingThinking.onEdit(::edit)
        composer.onEdit(::edit)
        dontKnow.setOnCheckedChangeListener { _, checked ->
            if (!rendering && checked) {
                rendering = true
                (0 until options.childCount).forEach {
                    (options.getChildAt(it) as CompoundButton).isChecked = false
                }
                rendering = false
            }
            edit()
        }
        confidence.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) edit()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
        })
        fun expand(value: Boolean) {
            runtime.state.value?.let {
                runtime.edit(
                    it.draft,
                    it.selection,
                    it.confidence,
                    value,
                    selectedValues = it.selectedValues
                )
            }
        }
        views.revealQuestion.setOnClickListener { expand(true) }
        views.collapseQuestion.setOnClickListener { dismissKeyboard(); expand(false) }
        views.sessionModel.setOnClickListener { chooseModel() }
        views.sessionThinking.setOnClickListener { chooseThinking() }
        if (!sample) filePicker = LessonFilePicker(this, views.root as ViewGroup, sessionId,
            { scope }, { runtime.state.value?.takeIf { it.id == sessionId }?.files.orEmpty() },
            { runtime.setFiles(sessionId, it) }, {
                removeBackCallback(attachmentBack)
                if (filePicker?.menuOpen == true) addBackCallback(attachmentBack)
                runtime.state.value?.takeIf { it.id == sessionId }?.let { render(views, it) }
            })
        else {
            views.root.findViewById<View>(R.id.lesson_files).visibility = View.GONE
            views.root.findViewById<View>(R.id.attachment_add).visibility = View.GONE
        }
        views.composerAction.setOnClickListener {
            if (filePicker?.busy == true) return@setOnClickListener
            dismissKeyboard()
            when (runtime.state.value?.status) {
                "running" -> runtime.stop()
                "route", "plan" -> if (runtime.state.value?.draft.isNullOrBlank()) runtime.approveRoute() else runtime.send()
                "error", "interrupted" -> if (runtime.state.value?.let { it.nativeRecord != null && it.draft.isNotBlank() } == true) runtime.send() else runtime.retry()
                "question" -> runtime.send()
                else -> {
                    val state = runtime.state.value
                    if (state?.phase == "practice" && state.activeProblem == null && state.draft.isBlank() && !state.practiceReady) runtime.nextProblem()
                    else if (state?.draft.isNullOrBlank()) runtime.retry(continueLesson = true) else runtime.send()
                }
            }
        }
        return views.root
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (filePicker?.onActivityResult(requestCode, resultCode, data) != true) super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onApplyWindowInsets(insets: WindowInsets) {
        val root = content
        val bottom = root?.paddingBottom ?: 0
        super.onApplyWindowInsets(insets)
        // AppKit receives the final IME inset before the animation's first frame. Keep the current
        // bottom until onProgress supplies the actual frame, instead of jumping to the final layout.
        if (imeAnimations > 0 && root != null)
            root.setPadding(root.paddingLeft, root.paddingTop, root.paddingRight, bottom)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (Build.VERSION.SDK_INT >= 30) {
            // Follow actual IME frames; AppKit owns the final system-bar/keyboard padding.
            view.setWindowInsetsAnimationCallback(object :
                WindowInsetsAnimation.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                override fun onPrepare(animation: WindowInsetsAnimation) {
                    if (animation.typeMask and WindowInsets.Type.ime() != 0) imeAnimations++
                }

                override fun onEnd(animation: WindowInsetsAnimation) {
                    if (animation.typeMask and WindowInsets.Type.ime() != 0) {
                        imeAnimations = (imeAnimations - 1).coerceAtLeast(0)
                        if (imeAnimations == 0) view.requestApplyInsets()
                    }
                }

                override fun onProgress(
                    insets: WindowInsets,
                    runningAnimations: MutableList<WindowInsetsAnimation>
                ): WindowInsets {
                    view.setPadding(
                        view.paddingLeft, view.paddingTop, view.paddingRight,
                        insets.getInsets(WindowInsets.Type.ime() or WindowInsets.Type.systemBars()).bottom
                    )
                    return insets
                }
            })
        }
    }

    override fun onShown() {
        super.onShown()
        toolbar.navigationContentDescription = toolbar.context.getString(R.string.navigation_open)
        val views = pageViews ?: return
        val start = arguments!!.getBoolean("start_session")
        arguments!!.remove("start_session") // One explicit start, never replayed by reopening/recreation.
        val opened = runtime.open(sessionId)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { visible ->
            visible.launch {
                opened.join()
                filePicker?.onShown()
                var menuStatus: String? = null
                runtime.state.collect {
                    if (it?.id == sessionId) {
                        render(views, it)
                        val menuKey = "${it.status}:${it.researchAllowed}:${it.activeProblem?.id}:${it.compacting}:${it.nativeTurn.isNotEmpty()}:${it.contextTokens}:${it.model}"
                        if (menuStatus != menuKey) {
                            menuStatus = menuKey; invalidateOptionsMenu()
                        }
                    }
                }
            }
            if (!sample) visible.launch {
                app.extraction.state.collect { status ->
                    views.knowledgeStatus.apply {
                        visibility =
                            if (status.running || (status.session == sessionId && status.phase != "idle")) View.VISIBLE else View.GONE
                        text = context.extractionStatus(status)
                    }
                    invalidateOptionsMenu()
                }
            }
            if (start) visible.launch {
                opened.join()
                if (runtime.failure.value.isEmpty() && runtime.state.value?.let { it.id == sessionId && it.status == "idle" } == true)
                    runtime.retry()
            }
            visible.launch {
                runtime.failure.collect {
                    if (it.isNotBlank()) views.lessonStatus.apply {
                        visibility = View.VISIBLE
                        text = context.runtimeError(it)
                    }
                }
            }
            if (!sample) visible.launch {
                try {
                    app.chatGpt.reload()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) { /* Generation reports unreadable credentials; local lessons remain readable. */
                }
            }
        }
    }

    override fun onHidden() {
        filePicker?.closeMenu()
        (dialog as? ChoiceBottomSheet)?.dismissWithoutAnimation() ?: dialog?.dismiss()
        dialog = null
        runtime.stop()
        scope?.cancel(); scope = null
        loadingModels = false
        super.onHidden()
    }

    override fun onDestroyView() {
        filePicker?.closeMenu()
        removeBackCallback(attachmentBack)
        scope?.cancel(); scope = null
        (dialog as? ChoiceBottomSheet)?.dismissWithoutAnimation() ?: dialog?.dismiss()
        dialog = null
        if (Build.VERSION.SDK_INT >= 30) content?.setWindowInsetsAnimationCallback(null)
        imeAnimations = 0
        followingTail = false
        pageViews?.let {
            it.scrollButton.animate().withEndAction(null).cancel()
            it.lessonList.adapter = null
        }
        pageViews = null
        filePicker = null
        adapter = LessonAdapter()
        markdown = null
        super.onDestroyView()
    }

    private fun saveDraft(views: SessionViews, state: RuntimeSession) {
        val options = views.questionOptions
        // Framework text restoration can fire before this question's dynamic options are rendered.
        if (state.question != null && options.tag != state.question.callId) return
        val selected = if (state.question == null) emptyList() else
            (0 until options.childCount).filter { (options.getChildAt(it) as CompoundButton).isChecked }
        runtime.edit(
            (if (state.question == null) views.lessonComposer else views.questionThinking).text.toString(),
            selected.singleOrNull() ?: -1,
            views.questionConfidence.progress.let {
                if (state.nativeRecord == null) it * 20 else NativeQuestion.CONFIDENCE_STOPS[it]
            },
            state.expanded,
            views.readingThinking.text.toString(),
            views.dontKnow.isChecked,
            selected.mapNotNull { state.question?.values?.getOrNull(it) })
    }

    private fun render(views: SessionViews, state: RuntimeSession) = with(views.root) {
        val lessonList = views.lessonList
        val lessonStatus = views.lessonStatus
        val questionPanel = views.questionPanel
        val revealQuestion = views.revealQuestion
        val questionText = views.questionText
        val questionOptions = views.questionOptions
        val questionThinking = views.questionThinking
        val readingThinking = views.readingThinking
        val dontKnow = views.dontKnow
        val questionConfidence = views.questionConfidence
        val confidenceLabel = views.confidenceLabel
        val lessonComposer = views.lessonComposer
        val composerAction = views.composerAction
        rendering = true
        try {
            val follow = !lessonList.canScrollVertically(1)
            val requested = arguments?.getLong("message", -1) ?: -1
            val items = state.displayItems
            val target = if (requested == -1L) -1 else items.indexOfFirst { it.id == requested }
            val learner = state.items.lastOrNull { it.role == Role.LEARNER }
            // A newly committed reply follows the tail even when the learner was reading history.
            val sent = learner != null && adapter.itemCount > 0 &&
                (0 until adapter.itemCount).none { adapter.getItemId(it) == learner.id }
            val changed = adapter.submit(items, state.status == "running")
            if (target >= 0) {
                followingTail = false
                arguments?.remove("message")
                lessonList.post { lessonList.scrollToPosition(target) }
            } else if (changed && (sent || follow)) lessonList.post {
                scrollToBottom(lessonList, smooth = sent)
            }
            val role =
                context.getString(
                    when (state.phase) {
                        "practice" -> R.string.session_practice; "probe" -> R.string.runtime_prober; else -> R.string.runtime_teacher
                    }
                )
            lessonStatus.text = when (state.status) {
                "running" -> if (state.compacting) context.getString(R.string.runtime_compacting) else role
                "question" -> context.getString(R.string.runtime_waiting, role)
                "route" -> context.getString(R.string.runtime_route)
                "plan" -> context.getString(R.string.plan_ready)
                "interrupted" -> context.getString(if (state.nativeRecord != null) R.string.native_runtime_interrupted else R.string.runtime_interrupted)
                "error" -> context.runtimeError(state.error)
                "complete" -> context.getString(R.string.runtime_complete)
                else -> if (state.phase == "practice") context.getString(if (state.activeProblem != null) R.string.practice_working else R.string.practice_paused) else context.getString(
                    R.string.runtime_ready
                )
            }
            val queued = org.json.JSONArray(state.nativeSteers).length()
            val redundant = state.status == "question" || (state.status == "idle" && state.phase != "practice")
            lessonStatus.visibility = if (redundant && queued == 0) View.GONE else View.VISIBLE
            if (queued > 0) lessonStatus.append("\n" + context.getString(R.string.native_steer_pending, queued))
            val question = state.question?.takeIf { state.status == "question" }
            val expanded = question != null && state.expanded
            if (isLaidOut && ValueAnimator.areAnimatorsEnabled() && views.dockShell.isActivated != expanded) {
                TransitionManager.beginDelayedTransition(this as ViewGroup, TransitionSet().apply {
                    duration = resources.getInteger(R.integer.motion_short_ms).toLong()
                    addTransition(ChangeBounds())
                    addTransition(Fade().addTarget(questionPanel))
                })
            }
            questionPanel.visibility = if (expanded) View.VISIBLE else View.GONE
            views.dockShell.isActivated = expanded
            updateScrollButton(views)
            revealQuestion.visibility =
                if (question != null && !expanded) View.VISIBLE else View.GONE
            // Keep the transcript visible during probing and IME resize, and keep the answer field in the dock.
            questionThinking.visibility =
                if (expanded || (question != null && !question.isCheck && !views.shortWindow)) View.VISIBLE else View.GONE
            readingThinking.visibility =
                if (question?.isCheck == true && (!expanded || !views.shortWindow)) View.VISIBLE else View.GONE
            readingThinking.restore(state.readingThinking)
            dontKnow.visibility =
                if (question != null && question.type != "ask") View.VISIBLE else View.GONE
            dontKnow.isChecked = state.dontKnow
            revealQuestion.setText(if (question?.isCheck == true) R.string.runtime_check_reveal else R.string.resume_question)
            lessonComposer.visibility =
                if (question == null && state.status in setOf(
                        "idle",
                        "route",
                        "plan"
                    ) || (question == null && state.nativeRecord != null && state.status in setOf("error", "interrupted"))
                ) View.VISIBLE else View.GONE
            if (question != null) {
                if (questionOptions.tag != question.callId) views.questionScroll.scrollTo(0, 0)
                views.questionHeading.setText(
                    when (question.type) {
                        "ask" -> R.string.runtime_question
                        "predict" -> R.string.runtime_prediction
                        "check" -> R.string.runtime_check_reveal
                        else -> R.string.your_answer
                    }
                )
                questionText.markdown(
                    listOf(
                        question.text,
                        question.details
                    ).filter { it.isNotBlank() }.joinToString("\n\n")
                )
                questionOptions.visibility =
                    if (question.choices.isEmpty()) View.GONE else View.VISIBLE
                if (questionOptions.tag != question.callId) {
                    questionOptions.removeAllViews()
                    questionOptions.tag = question.callId
                    question.choices.forEachIndexed { index, label ->
                        val option: CompoundButton = if (question.multiSelect)
                            CheckBox(context, null, 0, R.style.Widget_Harness_Choice)
                        else object : RadioButton(context, null, 0, R.style.Widget_Harness_Choice) {
                            override fun toggle() {
                                // A clarification can be deselected to enter a written Other response.
                                if (question.type == "ask") isChecked =
                                    !isChecked else super.toggle()
                            }
                        }
                        // Share AppKit's ID allocator: platform-generated IDs can collide with stack containers.
                        option.id = (activity as MainActivity).generateViewId()
                        option.markdown(
                            listOf(
                                label,
                                question.descriptions.getOrNull(index).orEmpty()
                            ).filter { it.isNotBlank() }.joinToString("\n\n")
                        )
                        option.setOnCheckedChangeListener { _, checked ->
                            if (!rendering) {
                                rendering = true
                                if (checked) {
                                    dontKnow.isChecked = false
                                    if (!question.multiSelect) (0 until questionOptions.childCount).forEach {
                                        (questionOptions.getChildAt(it) as CompoundButton).takeUnless { other -> other === option }?.isChecked =
                                            false
                                    }
                                }
                                rendering = false
                                runtime.state.value?.takeIf { it.id == sessionId && it.question?.callId == question.callId }
                                    ?.let { saveDraft(views, it) }
                            }
                        }
                        questionOptions.addView(option, LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply {
                            if (index > 0) topMargin = resources.getDimensionPixelSize(R.dimen.space_8)
                        })
                    }
                }
                (0 until questionOptions.childCount).forEach { index ->
                    (questionOptions.getChildAt(index) as CompoundButton).isChecked =
                        !state.dontKnow && question.values[index] in state.selectedValues
                }
                questionThinking.restore(state.draft)
                val showConfidence = question.hasConfidence && !state.dontKnow
                questionConfidence.visibility = if (showConfidence) View.VISIBLE else View.GONE
                confidenceLabel.visibility = if (showConfidence) View.VISIBLE else View.GONE
                views.confidenceEndpoints.visibility = questionConfidence.visibility
                questionConfidence.progress = if (state.nativeRecord == null) state.confidence / 20
                else NativeQuestion.CONFIDENCE_STOPS.indices.minBy {
                    kotlin.math.abs(NativeQuestion.CONFIDENCE_STOPS[it] - state.confidence)
                }
                confidenceLabel.text = context.getString(R.string.confidence_label, state.confidence)
                questionConfidence.stateDescriptionCompat(
                    context.getString(
                        R.string.runtime_context_percent,
                        state.confidence
                    )
                )
            } else lessonComposer.restore(state.draft)
            val sampleLimit = BuildConfig.DEBUG && sample && app.sampleLesson().atLimit(state)
            lessonComposer.isEnabled = !sampleLimit && (state.status in setOf("idle", "route", "plan") ||
                    (state.nativeRecord != null && state.status in setOf("error", "interrupted")))
            lessonComposer.setHint(
                when {
                    sampleLimit -> R.string.mock_limit
                    state.status == "route" -> R.string.runtime_route_change_hint
                    state.status == "plan" -> R.string.plan_change_hint
                    state.phase == "practice" && state.activeProblem != null -> R.string.practice_thinking_hint
                    else -> R.string.runtime_composer_hint
                }
            )
            val action = when (state.status) {
                "running" -> R.string.stop_stream
                "route" -> if (state.draft.isBlank()) R.string.runtime_approve else R.string.runtime_send
                "plan" -> if (state.draft.isBlank()) R.string.plan_approve else R.string.plan_send_changes
                "error", "interrupted" -> if (state.nativeRecord != null && state.draft.isNotBlank()) R.string.runtime_send else R.string.runtime_retry
                "question" -> R.string.submit_answer
                else -> if (state.draft.isNotBlank()) R.string.runtime_send else if (state.phase == "practice" && state.activeProblem == null && !state.practiceReady) R.string.practice_next else if (state.nativeRecord != null) R.string.transfer_continue else R.string.runtime_start
            }
            if (composerAction.tag != action) {
                val icon = when (action) {
                    R.string.stop_stream -> R.drawable.ic_stop
                    R.string.runtime_send -> R.drawable.ic_send
                    else -> 0
                }
                val submit = action == R.string.submit_answer
                views.sessionTools.visibility = if (sample && submit) View.GONE else View.VISIBLE
                composerAction.setBackgroundResource(when {
                    submit -> R.drawable.button_primary
                    icon != 0 -> R.drawable.button_icon_primary
                    else -> R.drawable.button_composer_primary
                })
                composerAction.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
                val size = resources.getDimensionPixelSize(R.dimen.touch_target)
                val drawable = composerAction.compoundDrawablesRelative[0]
                val horizontal = if (drawable == null) resources.getDimensionPixelSize(R.dimen.space_8)
                    else (size - drawable.intrinsicWidth) / 2
                val vertical = if (drawable == null) resources.getDimensionPixelSize(
                    if (submit) R.dimen.space_8 else R.dimen.space_12
                ) else (size - drawable.intrinsicHeight) / 2
                composerAction.setPaddingRelative(horizontal, vertical, horizontal, vertical)
                val params = composerAction.layoutParams as LinearLayout.LayoutParams
                params.width = when {
                    submit && sample -> ViewGroup.LayoutParams.MATCH_PARENT
                    icon != 0 -> size
                    else -> ViewGroup.LayoutParams.WRAP_CONTENT
                }
                params.height = if (icon == 0) ViewGroup.LayoutParams.WRAP_CONTENT else size
                params.marginStart = if (submit && sample) 0 else resources.getDimensionPixelSize(R.dimen.space_4)
                composerAction.layoutParams = params
                composerAction.text = if (icon == 0) context.getString(action) else ""
                composerAction.contentDescription = context.getString(action)
                composerAction.tag = action
            }
            val awaitingReveal = state.nativeRecord != null && question?.isCheck == true && !expanded
            composerAction.isEnabled = !awaitingReveal && filePicker?.busy != true && (!sampleLimit || state.status == "running") &&
                !(state.nativeRecord != null && state.status == "interrupted" && state.draft.isBlank() &&
                        !state.nativeRecord.state().continuation && state.nativeRecord.state().retryDrops.isEmpty()) &&
                state.status != "complete" && !(state.phase == "practice" && state.activeProblem != null && state.status == "idle" && state.draft.isBlank()) && (question == null || question.canAnswer(
                    state.draft,
                    state.selectedValues,
                    state.dontKnow
                ))
            val editable = state.status != "running" && state.status != "complete"
            filePicker?.render(editable)
            views.sessionModel.apply {
                visibility = if (sample) View.GONE else View.VISIBLE
                text =
                    if (loadingModels) context.getString(R.string.runtime_models_loading) else app.modelCatalog.model(state.connection, state.model)?.name
                        ?: state.model.ifBlank { context.getString(R.string.runtime_model) }
                contentDescription = context.getString(R.string.runtime_model) + ": " + text
                isEnabled = !sample && editable && !loadingModels
            }
            views.sessionThinking.apply {
                visibility = if (sample) View.GONE else View.VISIBLE
                text = effortLabel(state.effort)
                contentDescription = context.getString(R.string.runtime_thinking_selected, text)
                isEnabled = !sample && editable
            }
        } finally {
            rendering = false
        }
    }

    private fun chooseModel() {
        if (sample) return
        if (runtime.state.value?.connection == "imported") {
            Nav.go(activity, ProviderSettingsFragment::class.java, null)
            return
        }
        val state =
            runtime.state.value?.takeIf { it.id == sessionId && it.status != "running" && it.status != "complete" }
                ?: return
        // Refresh closes the picker before its asynchronous onDismiss clears the reference.
        if (loadingModels || dialog?.isShowing == true) return
        scope?.launch {
            loadingModels = true
            pageViews?.let { render(it, state) }
            try {
                val catalog = app.models(state.connection)
                val choices = (listOf(
                    state.model to (app.modelCatalog.model(state.connection, state.model)?.name ?: state.model)
                ) + catalog.models).distinctBy { it.first }
                if (runtime.state.value?.id != sessionId) return@launch
                dialog = ChoiceBottomSheet(
                    content.context, R.string.runtime_model, choices.map { content.context.rowLabel(it.second, it.first) },
                    choices.indexOfFirst { it.first == state.model },
                    onConfirm = { index ->
                        val id = choices[index].first
                        val effort =
                            state.effort.takeIf { it in app.modelCatalog.model(state.connection, id)?.efforts.orEmpty() }
                                .orEmpty()
                        runtime.configure(id, effort)
                    },
                    onRefresh = ::chooseModel,
                    message = if (catalog.cached) R.string.runtime_models_cached else 0
                ).apply {
                    setOnDismissListener { if (dialog === it) dialog = null }
                    show()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                dialog = AlertDialog.Builder(content.context).setTitle(R.string.runtime_model)
                    .setMessage(
                        content.context.getString(
                            R.string.runtime_models_error,
                            (error as? ProviderFailure)?.let { content.context.runtimeError(it.reason) }
                                ?: content.context.getString(R.string.runtime_models_note)
                        )
                    )
                    .setPositiveButton(android.R.string.ok, null)
                    .setOnDismissListener { dialog = null }.show()
            } finally {
                loadingModels = false
                runtime.state.value?.takeIf { it.id == sessionId }
                    ?.let { current -> pageViews?.let { render(it, current) } }
            }
        }
    }

    private fun chooseThinking() {
        if (sample) return
        val state =
            runtime.state.value?.takeIf { it.id == sessionId && it.status != "running" && it.status != "complete" }
                ?: return
        val model = app.modelCatalog.model(state.connection, state.model)
        val levels = listOf("") + model?.efforts.orEmpty()
        dialog = ChoiceBottomSheet(
            content.context, R.string.runtime_thinking,
            if (levels.size == 1) emptyList() else levels.map(::effortLabel),
            levels.indexOf(state.effort).coerceAtLeast(0),
            onConfirm = { index -> runtime.configure(state.model, levels[index]) },
            message = if (levels.size > 1) 0 else if (model == null)
                R.string.runtime_thinking_unknown else R.string.runtime_thinking_unavailable
        ).apply {
            setOnDismissListener { if (dialog === it) dialog = null }
            show()
        }
    }

    private fun showContext() {
        val context = content.context
        if (sample) {
            dialog = AlertDialog.Builder(context).setTitle(R.string.sample_session_title)
                .setMessage(R.string.sample_offline_notice).setPositiveButton(android.R.string.ok, null)
                .setOnDismissListener { dialog = null }.show()
            return
        }
        val state = runtime.state.value?.takeIf { it.id == sessionId } ?: return
        scope?.launch {
            val details = try {
                withContext(Dispatchers.IO) {
                    app.sessions.extractionUsage(sessionId) to app.sessions.uncovered(
                        state
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            val capacity = app.modelCatalog.model(state.connection, state.model)?.window
            val plan = Connections.isPlan(state.connection)
            val label =
                if (plan) app.chatGpt.state.value.accounts.find { it.id == state.connection }?.label
                    ?: context.getString(R.string.chatgpt_use_plan)
                else app.providerLabel(state.connection)
            val message = listOf(
                context.getString(R.string.runtime_tokens_reported, state.inputTokens, state.outputTokens),
                if (state.contextTokens > 0) context.getString(
                    R.string.runtime_context_reported,
                    state.contextTokens
                ) else context.getString(R.string.runtime_context_unreported),
                capacity?.let { context.getString(R.string.runtime_context_capacity, it) }
                    ?: context.getString(R.string.runtime_context_capacity_unknown),
                context.getString(R.string.runtime_context_local_limit),
                state.compaction?.let {
                    context.getString(
                        R.string.runtime_context_compacted,
                        java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it.at))
                    )
                }.orEmpty(),
                context.getString(R.string.runtime_context_connection, label),
                details?.let { (usage, _) ->
                    context.getString(
                        R.string.knowledge_tokens,
                        usage.first,
                        usage.second
                    )
                } ?: context.getString(R.string.runtime_storage_error),
                details?.second?.let { pending ->
                    context.getString(
                        R.string.knowledge_pending,
                        pending.size,
                        pending.sumOf { it.tokens })
                }.orEmpty()
            ).filter { it.isNotBlank() }.joinToString("\n")
            val builder =
                AlertDialog.Builder(context).setTitle(R.string.runtime_context).setMessage(message)
                    .setPositiveButton(android.R.string.ok, null)
            if (plan) builder.setNeutralButton(R.string.chatgpt_manage_usage) { _, _ ->
                ChatGptAuth.openUsage(
                    activity
                )
            }
            dialog = builder.setOnDismissListener { dialog = null }.show()
        }
    }

    private fun updateScrollButton(views: SessionViews) {
        val button = views.scrollButton
        // Fade temporarily overrides the panel's visibility during fast expand/collapse.
        val show = views.lessonList.canScrollVertically(1) && !views.dockShell.isActivated
        // Enabled tracks the target, so scroll/layout callbacks don't restart an in-flight fade.
        if (show == button.isEnabled) return
        button.isEnabled = show
        button.animate().withEndAction(null).cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            button.alpha = if (show) 1f else 0f
            button.visibility = if (show) View.VISIBLE else View.INVISIBLE
            return
        }
        if (show && button.visibility != View.VISIBLE) {
            button.alpha = 0f
            button.visibility = View.VISIBLE
        }
        button.animate().alpha(if (show) 1f else 0f).setDuration(200L)
            .withEndAction { if (!show) button.visibility = View.INVISIBLE }.start()
    }

    private fun scrollToBottom(list: RecyclerView, smooth: Boolean) {
        if (adapter.itemCount == 0) return
        if (smooth) followingTail = true
        if (smooth && ValueAnimator.areAnimatorsEnabled()) {
            (list.layoutManager as LinearLayoutManager).startSmoothScroll(object : LinearSmoothScroller(list.context) {
                // A long Markdown row can be taller than the viewport: align its end, not its start.
                override fun getVerticalSnapPreference() = SNAP_TO_END
            }.apply { targetPosition = adapter.itemCount - 1 })
        } else {
            val last = adapter.itemCount - 1
            list.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
                override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                    list.removeOnLayoutChangeListener(this)
                    alignTranscriptEnd(list)
                }
            })
            list.scrollToPosition(last)
        }
    }

    private fun alignTranscriptEnd(list: RecyclerView) {
        val manager = list.layoutManager as LinearLayoutManager
        val row = manager.findViewByPosition(adapter.itemCount - 1) ?: return
        if (list.canScrollVertically(1))
            list.scrollBy(0, manager.getDecoratedBottom(row) - list.height + list.paddingBottom)
    }

    private fun effortLabel(effort: String): String = content.context.getString(
        when (effort) {
            "none" -> R.string.runtime_thinking_none
            "minimal" -> R.string.runtime_thinking_minimal
            "low" -> R.string.runtime_thinking_low
            "medium" -> R.string.runtime_thinking_medium
            "high" -> R.string.runtime_thinking_high
            "xhigh" -> R.string.runtime_thinking_xhigh
            "max" -> R.string.runtime_thinking_max
            else -> R.string.runtime_thinking_auto
        }
    )

    private fun TextView.markdown(value: String) {
        if (tag != value) {
            tag = value; markdown!!.setToolMarkdown(this, value)
        }
    }

    private fun View.stateDescriptionCompat(value: String) {
        if (Build.VERSION.SDK_INT >= 30) stateDescription = value
        else contentDescription = context.getString(R.string.runtime_confidence_steps) + ": " + value
    }

    private fun dismissKeyboard() {
        pageViews?.root?.let { root ->
            root.context.getSystemService(InputMethodManager::class.java)
                .hideSoftInputFromWindow(root.windowToken, 0)
            root.requestFocus()
        }
    }

    private fun EditText.restore(value: String) {
        if (text.toString() != value) setText(value)
    }
}

internal fun EditText.onEdit(action: () -> Unit) {
    addTextChangedListener(object : TextWatcher {
        override fun afterTextChanged(s: Editable?) = action()
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
    })
}
