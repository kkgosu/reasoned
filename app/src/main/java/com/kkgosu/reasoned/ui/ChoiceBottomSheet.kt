package com.kkgosu.reasoned.ui

import android.app.Activity
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Menu
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toolbar
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import com.kkgosu.reasoned.R
import com.kkgosu.reasoned.ui.adapters.TextListAdapter
import me.grishka.appkit.utils.SingleViewRecyclerAdapter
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
        findViewById<Toolbar>(R.id.choice_toolbar).apply {
            setTitle(title)
            for ((label, action) in listOf(
                R.string.chatgpt_refresh_models to onRefresh,
                R.string.provider_model_manual to onManual
            )) {
                if (action != null) menu.add(Menu.NONE, label, Menu.NONE, label)
                    .setOnMenuItemClickListener {
                        dismissWithoutAnimation()
                        action()
                        true
                    }
            }
        }
        val list = findViewById<UsableRecyclerView>(R.id.choice_list)
        list.layoutManager = LinearLayoutManager(context)
        val confirm = findViewById<Button>(android.R.id.button1)
        var selection = selected
        var visible = choices.indices.toList()
        val adapter = TextListAdapter(choices, R.layout.item_sheet_choice,
            isChecked = { visible[it] == selection }, onClick = { position ->
                val previous = visible.indexOf(selection)
                selection = visible[position]
                if (previous >= 0) {
                    list.adapter?.notifyItemChanged(previous + (if (message != 0) 1 else 0))
                }
                confirm.isEnabled = true
            })
        list.adapter = if (message == 0) adapter else ConcatAdapter(
            SingleViewRecyclerAdapter(TextView(context).apply {
                setText(message)
                val horizontal = resources.getDimensionPixelSize(R.dimen.space_24)
                val vertical = resources.getDimensionPixelSize(R.dimen.space_8)
                setPadding(horizontal, vertical, horizontal, vertical)
            }), adapter
        )
        if (choices.size >= 8) {
            window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            list.setEmptyView(findViewById(R.id.choice_empty))
            findViewById<EditText>(R.id.choice_search).apply {
                visibility = View.VISIBLE
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(s: Editable) {
                        val query = s.toString().trim()
                        visible = choices.indices.filter { choices[it].contains(query, ignoreCase = true) }
                        adapter.submit(visible.map(choices::get))
                        confirm.isEnabled = selection in visible
                        if (visible.isNotEmpty()) list.scrollToPosition(0)
                    }
                })
            }
        }
        if (selected in choices.indices) list.scrollToPosition(selected + (if (message != 0) 1 else 0))
        confirm.isEnabled = choices.isEmpty() || selected in choices.indices
        confirm.setOnClickListener {
            if (choices.isEmpty()) dismiss()
            else if (selection in choices.indices) {
                dismiss()
                onConfirm(selection)
            }
        }
        findViewById<Button>(android.R.id.button2).setOnClickListener { dismiss() }
    }
}
