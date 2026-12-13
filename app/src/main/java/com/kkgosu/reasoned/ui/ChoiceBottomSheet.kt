package com.kkgosu.reasoned.ui

import android.app.Activity
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.MenuItem
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toolbar
import androidx.recyclerview.widget.LinearLayoutManager
import com.kkgosu.reasoned.R
import com.kkgosu.reasoned.ui.adapters.TextListAdapter
import me.grishka.appkit.views.BottomSheet
import me.grishka.appkit.views.UsableRecyclerView

class ChoiceBottomSheet(
    context: Context,
    title: Int,
    choices: List<CharSequence>,
    selected: Int,
    onConfirm: (Int) -> Unit,
    onRefresh: (() -> Unit)? = null,
    onManual: (() -> Unit)? = null,
    message: Int = 0
) : BottomSheet(context) {
    private val list: UsableRecyclerView
    private val search: EditText
    private val confirm: Button
    private val adapter: TextListAdapter<CharSequence>
    private val refresh: MenuItem?
    private var labels = choices
    private var visible = choices.indices.toList()
    internal var selection = selected
        private set

    override fun dismissWithoutAnimation() {
        // Finish even an in-flight animated dismissal before the owner's window is destroyed.
        dismissed = false
        super.dismissWithoutAnimation()
    }

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(R.layout.sheet_choice)
        if (context is Activity &&
            context.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
        ) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setNavigationBarBackground(ColorDrawable(context.getColor(R.color.surface)), false)
        val toolbar = findViewById<Toolbar>(R.id.choice_toolbar)
        toolbar.setTitle(title)
        refresh = onRefresh?.let { action ->
            toolbar.menu.add(R.string.chatgpt_refresh_models).apply {
                setIcon(R.drawable.ic_retry)
                setContentDescription(context.getString(R.string.chatgpt_refresh_models))
                setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                setOnMenuItemClickListener { action(); true }
            }
        }
        if (onManual != null) toolbar.menu.add(R.string.provider_model_manual)
            .setOnMenuItemClickListener { onManual(); true }

        list = findViewById(R.id.choice_list)
        list.layoutManager = LinearLayoutManager(context)
        confirm = findViewById(android.R.id.button1)
        adapter = TextListAdapter(choices, R.layout.item_sheet_choice,
            isChecked = { visible[it] == selection }, onClick = { position ->
                val previous = visible.indexOf(selection)
                selection = visible[position]
                if (previous >= 0) list.adapter?.notifyItemChanged(previous)
                confirm.isEnabled = true
            })
        list.adapter = adapter
        search = findViewById(R.id.choice_search)
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable) {
                filterChoices()
                if (visible.isNotEmpty()) list.scrollToPosition(0)
            }
        })
        if (message != 0) showMessage(context.getText(message))
        if (choices.size >= 8) search.visibility = View.VISIBLE
        if (selected in choices.indices) list.scrollToPosition(selected)
        confirm.isEnabled = (choices.isEmpty() && refresh == null) || selected in choices.indices
        confirm.setOnClickListener {
            if (labels.isEmpty()) dismiss()
            else if (selection in visible) {
                dismiss()
                onConfirm(selection)
            }
        }
        findViewById<Button>(android.R.id.button2).setOnClickListener { dismiss() }
    }

    internal fun showMessage(text: CharSequence, error: Boolean = false, loading: Boolean = false) {
        refresh?.isEnabled = !loading
        findViewById<TextView>(R.id.choice_message).apply {
            this.text = text
            setTextColor(context.getColor(if (error) R.color.answer_incorrect else R.color.muted_foreground))
            visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
        }
    }

    internal fun updateChoices(choices: List<CharSequence>, selected: Int) {
        val firstLoad = labels.isEmpty()
        labels = choices
        selection = selected
        if (labels.size >= 8) search.visibility = View.VISIBLE
        filterChoices()
        if (firstLoad && selected in visible) list.scrollToPosition(visible.indexOf(selected))
    }

    private fun filterChoices() {
        val query = search.text.toString().trim()
        visible = labels.indices.filter { labels[it].contains(query, ignoreCase = true) }
        adapter.submit(visible.map(labels::get))
        confirm.isEnabled = selection in visible
        val noMatches = visible.isEmpty() && query.isNotEmpty()
        list.visibility = if (noMatches) View.GONE else View.VISIBLE
        findViewById<View>(R.id.choice_empty).visibility = if (noMatches) View.VISIBLE else View.GONE
    }
}
