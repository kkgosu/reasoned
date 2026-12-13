package com.kkgosu.reasoned.storage

import android.content.Context
import com.kkgosu.reasoned.api.Connections
import com.kkgosu.reasoned.api.ProviderFailure
import com.kkgosu.reasoned.api.ProviderModel
import com.kkgosu.reasoned.api.Providers
import com.kkgosu.reasoned.utils.objects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/** Exact-ID metadata projected from pi-ai (MIT); never an account-availability list. */
internal class ModelCatalog(context: Context) {
    data class Model(val name: String, val window: Long, val efforts: List<String>, val maxOutput: Long = 0)
    data class Choices(val models: List<Pair<String, String>>, val cached: Boolean = false)

    /** ChatGPT plan metadata only; API-key provider metadata lives in the shared registry. */
    private val planModels = JSONObject(
        context.assets.open("openai-models.json").bufferedReader()
            .use { it.readText() }).getJSONObject("models")
    private val cache = context.getSharedPreferences("model-catalog", Context.MODE_PRIVATE)

    /** Fetch on each open. Use the same account's saved names/IDs only on a transport failure. */
    suspend fun available(
        connection: String,
        fetch: suspend () -> List<Pair<String, String>>
    ): Choices {
        val models = try {
            fetch().distinctBy { it.first }
        } catch (error: IOException) {
            if (error is ProviderFailure) throw error
            val saved = withContext(Dispatchers.IO) {
                try {
                    cache.getString(connection, null)?.let { raw ->
                        JSONArray(raw).objects().map { it.getString("id") to it.getString("name") }
                    }
                } catch (_: org.json.JSONException) {
                    cache.edit().remove(connection).apply(); null
                }
            }
            return Choices(saved ?: throw error, cached = true)
        }
        withContext(Dispatchers.IO) {
            val rows =
                JSONArray(models.map { (id, name) -> JSONObject().put("id", id).put("name", name) })
            check(cache.edit().putString(connection, rows.toString()).commit())
        }
        return Choices(models)
    }

    fun forget(connection: String) {
        cache.edit().remove(connection).apply()
    }

    /** Metadata for a model on this connection, or null when the provider reports none. */
    fun model(connection: String, id: String): Model? {
        if (Connections.isPlan(connection)) return planModels.optJSONObject(id)?.let {
            val efforts = it.getJSONArray("efforts")
            Model(
                it.getString("name"),
                it.getLong("window"),
                (0 until efforts.length()).map(efforts::getString)
            )
        }
        return Providers.of(connection)?.model(id)?.let(::model)
    }

    private fun model(provider: ProviderModel) =
        Model(provider.name, provider.window, provider.efforts, provider.maxOutput)
}
