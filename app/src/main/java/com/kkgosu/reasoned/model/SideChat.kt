package com.kkgosu.reasoned.model

import com.kkgosu.reasoned.api.NativeResponses
import com.kkgosu.reasoned.api.userMessage
import com.kkgosu.reasoned.model.LessonDisplayItem.Role
import com.kkgosu.reasoned.utils.objects
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class SideMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String,
    val text: String,
    val quote: String = "",
    val status: String = "complete",
    val error: String = "",
    val shared: Boolean = false,
    val inputTokens: Long? = null,
    val outputTokens: Long? = null,
    val at: Long = System.currentTimeMillis(),
) {
    fun json() = JSONObject().put("id", id).put("role", role).put("text", text).put("quote", quote)
        .put("status", status).put("error", error).put("shared", shared).put("at", at)
        .put("inputTokens", inputTokens).put("outputTokens", outputTokens)

    companion object {
        fun parse(raw: JSONObject) = SideMessage(raw.getString("id"), raw.getString("role"), raw.getString("text"),
            raw.optString("quote"), raw.getString("status"), raw.optString("error"), raw.optBoolean("shared"),
            raw.optLong("inputTokens").takeIf { raw.has("inputTokens") },
            raw.optLong("outputTokens").takeIf { raw.has("outputTokens") }, raw.getLong("at"))
    }
}

internal data class SideChat(
    val id: String = UUID.randomUUID().toString(),
    val anchor: Long,
    val sourceHash: String,
    val quote: String,
    val messages: List<SideMessage> = emptyList(),
    val draft: String = "",
    val error: String = "",
) {
    val running get() = messages.lastOrNull()?.status == "running"
    fun interrupted() = if (!running) this else copy(error = "interrupted", messages = messages.map {
        if (it.status == "running") it.copy(status = "interrupted", error = "interrupted") else it
    })

    fun json() = JSONObject().put("id", id).put("anchor", anchor).put("sourceHash", sourceHash)
        .put("quote", quote)
        .put("messages", JSONArray(messages.map { it.json() })).put("draft", draft).put("error", error)

    companion object {
        fun isEntry(message: JSONObject) = message.optString("role") == "custom" && message.optString("customType") == "side-question"

        fun parse(raw: JSONObject) = SideChat(raw.getString("id"), raw.getLong("anchor"), raw.getString("sourceHash"),
            raw.getString("quote"),
            raw.getJSONArray("messages").objects().map(SideMessage::parse), raw.optString("draft"), raw.optString("error"))

        /** Only learner-facing text, never raw protocol, hidden commitments or internal thinking. */
        fun lesson(session: RuntimeSession, thread: SideChat): String {
            val anchor = session.items.singleOrNull { it.id == thread.anchor && it.role in setOf(Role.PROSE, Role.PRACTICE) }
            require(anchor != null && fingerprint(anchor.text) == thread.sourceHash) { "Clarification source changed" }
            fun quoted(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            val visible = session.displayItems.takeLast(24).mapNotNull { item ->
                when (item) {
                    is LessonDisplayItem.TextDisplayItem -> when (item.role) {
                        Role.TITLE, Role.PROSE, Role.LEARNER, Role.QUESTION, Role.PRACTICE -> "${item.role}: ${item.text.takeLast(8000)}"
                        else -> null
                    }
                    is LessonDisplayItem.AnsweredDisplayItem -> "ANSWERED question: ${item.question}\n" +
                        item.choices.joinToString("\n") + "\nLearner answer: ${item.answer}\nLearner reasoning: ${item.thinking}" +
                        "\nRevealed reference: " + (if (item.choices.isEmpty()) item.correctAnswer else
                            item.values.indices.filter { item.values[it] in item.correctValues }.joinToString("\n") { item.choices[it] }) +
                        "\nRevealed explanation: ${item.explanation}"
                    else -> null
                }
            }.joinToString("\n\n").takeLast(20_000)
            // Even unrevealed checks have no hidden half in this projection. Drafts are deliberately excluded.
            val open = session.question?.let { "\n\nOPEN question (unanswered):\n${it.transcript()}" }.orEmpty() +
                session.activeProblem?.let { "\n\nOPEN practice problem (unsolved):\n${it.statement}" }.orEmpty()
            return "<lesson>\nAnchor explanation (excerpt):\n${quoted(anchor.text.take(8000))}\n\nRecent visible lesson (excerpt):\n${quoted(visible)}${quoted(open.take(12_000))}\n</lesson>\n\n" +
                "<quoted_passage>\n${quoted(thread.quote)}\n</quoted_passage>"
        }

        /** A terminal reply is immutable: new questions/retries append messages, never replace shared text. */
        fun share(session: RuntimeSession): RuntimeSession {
            var native = session.nativeRecord
            val protocol = if (native == null) JSONArray(session.protocol) else null
            var changed = false
            val threads = session.sideChats.map { thread ->
                val updates = thread.messages.filter { !it.shared && it.status != "running" }
                if (updates.isEmpty()) return@map thread
                changed = true
                val text = "Recorded learner–helper conversation update\nConversation: ${thread.id}\n\n" +
                    updates.joinToString("\n\n") { message ->
                        (if (message.quote.isNotEmpty()) "Quoted tutor passage:\n${message.quote}\n\n" else "") +
                            (if (message.role == "user") "Learner:\n" else "Helper [${message.status}]:\n") + message.text +
                            (if (message.status != "complete") "\n[Incomplete reply; not a completed explanation.]" else "")
                    } + "\n\nEnd of recorded learner–helper conversation update."
                if (native == null) protocol!!.put(userMessage(text))
                else native = NativeResponses.append(native, JSONObject().put("id", UUID.randomUUID().toString())
                    .put("role", "custom").put("customType", "side-question").put("content", text)
                    .put("display", false).put("timestamp", System.currentTimeMillis())
                    .put("details", JSONObject().put("threadId", thread.id).put("updates", JSONArray(updates.map { message ->
                        JSONObject().put("id", message.id).put("role", message.role).put("text", message.text)
                            .put("at", nativeTime(message.at)).put("quotes", JSONArray(listOf(message.quote).filter { it.isNotEmpty() }))
                            .apply { if (message.status != "complete") put("error", message.error.ifEmpty { message.status }) }
                    }))), System.currentTimeMillis())
                val ids = updates.map { it.id }.toSet()
                thread.copy(messages = thread.messages.map { if (it.id in ids) it.copy(shared = true) else it })
            }
            return if (!changed) session else session.copy(nativeRecord = native,
                protocol = protocol?.toString() ?: session.protocol, sideChats = threads)
        }
    }
}
