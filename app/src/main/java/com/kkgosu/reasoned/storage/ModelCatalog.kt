package com.kkgosu.reasoned.storage

import android.content.Context
import com.kkgosu.reasoned.api.Connections
import com.kkgosu.reasoned.api.ProviderModel
import com.kkgosu.reasoned.api.Providers
import com.kkgosu.reasoned.utils.objects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Exact-ID metadata projected from pi-ai (MIT); never an account-availability list. */
internal class ModelCatalog(context: Context) {
    data class Model(val name: String, val window: Long, val efforts: List<String>, val maxOutput: Long = 0)

    /** ChatGPT plan metadata only; API-key provider metadata lives in the shared registry. */
    private val planModels = JSONObject(
        context.assets.open("openai-models.json").bufferedReader()
            .use { it.readText() }).getJSONObject("models")
    private val cache = context.getSharedPreferences("model-catalog", Context.MODE_PRIVATE)

    /** A local read never triggers discovery, even when the connection has no saved list. */
    suspend fun available(
        connection: String,
        refresh: Boolean = false,
        fetch: suspend () -> List<Pair<String, String>>
    ): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        if (!refresh) {
            val raw = cache.getString(connection, null) ?: return@withContext emptyList()
            return@withContext try {
                JSONArray(raw).objects().map { it.getString("id") to it.getString("name") }
            } catch (_: org.json.JSONException) {
                forget(connection)
                emptyList()
            }
        }
        val models = fetch().distinctBy { it.first }
        val rows = JSONArray(models.map { (id, name) -> JSONObject().put("id", id).put("name", name) })
        check(cache.edit().putString(connection, rows.toString()).commit())
        models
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
