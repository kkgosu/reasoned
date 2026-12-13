package com.kkgosu.reasoned.ui

import android.app.Dialog
import android.content.Context
import android.content.DialogInterface
import com.kkgosu.reasoned.R
import com.kkgosu.reasoned.ReasonedApplication
import com.kkgosu.reasoned.api.ProviderFailure
import com.kkgosu.reasoned.ui.adapters.rowLabel
import com.kkgosu.reasoned.ui.text.runtimeError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Settings and lessons share discovery, but only a lesson pins its existing model to the list. */
internal fun Context.showModelPicker(
    scope: CoroutineScope,
    connection: String,
    selected: String,
    onConfirm: (String) -> Unit,
    onDismiss: (DialogInterface) -> Unit,
    onManual: ((ChoiceBottomSheet) -> Dialog)? = null
): ChoiceBottomSheet {
    val app = applicationContext as ReasonedApplication
    lateinit var sheet: ChoiceBottomSheet
    var models = emptyList<Pair<String, String>>()
    var request: Job? = null
    var manual: Dialog? = null

    fun load(refresh: Boolean) {
        if (request?.isActive == true) return
        sheet.showMessage(getText(R.string.runtime_models_loading), loading = true)
        request = scope.launch {
            val result = try {
                app.models(connection, refresh)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val reason = (error as? ProviderFailure)?.reason
                val message = when (reason) {
                    null -> getString(R.string.chatgpt_models_failed)
                    "key_missing" -> getString(R.string.runtime_key_absent)
                    "unauthorized" -> getString(R.string.runtime_models_key_error)
                    "custom_endpoint_missing" -> getString(R.string.provider_custom_invalid)
                    else -> runtimeError(reason)
                }
                sheet.showMessage(message, error = true)
                return@launch
            }
            // Keep the pending choice by ID even if the provider reordered its response.
            val pending = models.getOrNull(sheet.selection)?.first ?: selected
            models = if (onManual == null && selected.isNotBlank()) {
                val current = selected to (app.modelCatalog.model(connection, selected)?.name ?: selected)
                (listOf(current) + result).distinctBy { it.first }
            } else result
            sheet.updateChoices(
                models.map { rowLabel(it.second, it.first) },
                models.indexOfFirst { it.first == pending }
            )
            sheet.showMessage(when {
                refresh && result.isEmpty() -> getText(R.string.runtime_models_empty)
                refresh -> getText(R.string.runtime_models_updated)
                models.isEmpty() -> getText(R.string.provider_model_empty)
                else -> ""
            })
        }
    }

    sheet = ChoiceBottomSheet(
        this, R.string.runtime_model, emptyList(), -1,
        onConfirm = { onConfirm(models[it].first) },
        onRefresh = { load(true) },
        onManual = onManual?.let { open -> { manual = open(sheet) } }
    )
    sheet.setOnDismissListener {
        request?.cancel()
        manual?.dismiss()
        onDismiss(it)
    }
    sheet.show()
    load(false)
    return sheet
}
