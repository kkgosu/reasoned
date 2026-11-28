package com.kkgosu.reasoned

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kkgosu.reasoned.api.ModelProvider
import com.kkgosu.reasoned.api.ProviderFailure
import com.kkgosu.reasoned.api.userMessage
import com.kkgosu.reasoned.controllers.AgentInstructions
import com.kkgosu.reasoned.controllers.SessionRuntime
import com.kkgosu.reasoned.model.LessonDisplayItem.Role
import com.kkgosu.reasoned.model.LessonDisplayItem.TextDisplayItem
import com.kkgosu.reasoned.model.NativeChat
import com.kkgosu.reasoned.model.RuntimeSession
import com.kkgosu.reasoned.model.SideChat
import com.kkgosu.reasoned.model.SideMessage
import com.kkgosu.reasoned.model.fingerprint
import com.kkgosu.reasoned.storage.SessionStore
import com.kkgosu.reasoned.utils.objects
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SideChatRuntimeTest {
    private val app get() = ApplicationProvider.getApplicationContext<ReasonedApplication>()
    private suspend fun join(job: Job) = withTimeout(10_000) { job.join() }
    private fun initial() = RuntimeSession(goal = "Rates", model = "fixture", connection = "key:openai",
        items = listOf(TextDisplayItem(1, "A rate describes change.")), draft = "Unsubmitted lesson note",
        protocol = JSONArray().put(userMessage("PRIVATE_PROTOCOL")).toString())
    private fun response(text: String) = JSONObject().put("status", "completed")
        .put("usage", JSONObject().put("input_tokens", 11).put("output_tokens", 3))
        .put("output", JSONArray().put(JSONObject().put("type", "message").put("role", "assistant")
            .put("content", JSONArray().put(JSONObject().put("type", "output_text").put("text", text)))))

    @Test
    fun clarificationIsDurableIsolatedAndSharedOnlyAtTheNextExplicitLessonTurn() = runBlocking {
        SessionStore(app, null).use { store ->
            val original = initial()
            store.save(original)
            var calls = 0
            var afterTurns = 0
            val runtime = SessionRuntime(app, store, object : ModelProvider {
                override suspend fun respond(request: JSONObject, delta: suspend (String) -> Unit): JSONObject =
                    error("Missing routing identity")
                override suspend fun respond(request: JSONObject, delta: suspend (String) -> Unit, sessionId: String?): JSONObject {
                    assertEquals(original.id, sessionId)
                    assertEquals("fixture", request.getString("model"))
                    if (++calls == 1) {
                        assertEquals(0, request.getJSONArray("tools").length())
                        assertEquals(AgentInstructions.sideChat(app.assets), request.getString("instructions"))
                        assertFalse(request.getJSONArray("input").toString().contains("PRIVATE_PROTOCOL"))
                        assertFalse(request.getJSONArray("input").toString().contains(original.draft))
                        delta("Provisional wording")
                        return response("A change measured relative to another change.")
                    }
                    assertTrue(request.getJSONArray("input").toString().contains("What is a rate?"))
                    assertTrue(request.getJSONArray("input").toString().contains("A change measured relative"))
                    return response("Main lesson response")
                }
            }, afterTurn = { afterTurns++ })
            try {
                join(runtime.open(original.id))
                val id = withContext(Dispatchers.Main) { runtime.sideChat(original.id, 1, "rate") }
                assertEquals(0, calls)
                join(runtime.askSide(id, "What is a rate?"))
                val saved = store.load(original.id)!!
                assertEquals(original.items, saved.items)
                assertEquals(original.status, saved.status)
                assertEquals(original.phase, saved.phase)
                assertEquals(original.draft, saved.draft)
                assertEquals(original.protocol, saved.protocol)
                assertEquals(0, afterTurns)
                assertEquals(11L, saved.inputTokens)
                assertEquals("A change measured relative to another change.", saved.sideChats.single().messages.last().text)
                assertTrue(saved.sideChats.single().messages.none { it.shared })
                join(runtime.open(original.id))
                assertEquals(1, calls)
                assertEquals(id, withContext(Dispatchers.Main) { runtime.sideChat(original.id, 1, "change") })
                join(runtime.send())
                assertEquals(2, calls)
                assertTrue(store.load(original.id)!!.sideChats.single().messages.all { it.shared })
            } finally { join(runtime.stop()) }
        }
    }

    @Test
    fun stoppedAndRecoveredRepliesStayIncompleteWithoutChangingTheLessonOrAutoRetrying() = runBlocking {
        SessionStore(app, null).use { store ->
            val original = initial()
            store.save(original)
            val entered = CompletableDeferred<Unit>()
            var calls = 0
            val runtime = SessionRuntime(app, store, ModelProvider { _, delta ->
                calls++; delta("Partial explanation"); entered.complete(Unit); awaitCancellation()
            })
            try {
                join(runtime.open(original.id))
                val id = withContext(Dispatchers.Main) { runtime.sideChat(original.id, 1, "rate") }
                runtime.askSide(id, "Explain this")
                withTimeout(10_000) { entered.await() }
                join(runtime.stop())
                val stopped = store.load(original.id)!!
                val reply = stopped.sideChats.single().messages.last()
                assertEquals("interrupted", reply.status)
                assertEquals("Partial explanation", reply.text)
                assertNull(reply.inputTokens)
                assertEquals(original.status, stopped.status)
                assertEquals(original.protocol, stopped.protocol)
                // Simulate an unexpected process death with a pending durable attempt.
                store.save(stopped.copy(sideChats = stopped.sideChats.map { t -> t.copy(messages = t.messages.map {
                    if (it.id == reply.id) it.copy(status = "running") else it
                }) }))
                store.recover()
                join(runtime.open(original.id))
                assertEquals("interrupted", runtime.state.value!!.sideChats.single().messages.last().status)
                assertEquals(1, calls)
            } finally { join(runtime.stop()) }
        }
    }

    @Test
    fun paidFailureKeepsUsageAndRetryAppendsRatherThanRewritingTheFailedReply() = runBlocking {
        SessionStore(app, null).use { store ->
            val original = initial()
            store.save(original)
            var calls = 0
            val runtime = SessionRuntime(app, store, ModelProvider { _, _ ->
                if (++calls == 1) throw ProviderFailure("network", response(""))
                response("Explicitly retried answer")
            })
            try {
                join(runtime.open(original.id))
                val id = withContext(Dispatchers.Main) { runtime.sideChat(original.id, 1, "rate") }
                join(runtime.askSide(id, "Explain"))
                val failed = runtime.state.value!!
                val failedReply = failed.sideChats.single().messages.last()
                assertEquals("error", failedReply.status)
                assertEquals(11L, failedReply.inputTokens)
                assertEquals(original.status, failed.status)
                assertEquals("", runtime.failure.value)
                join(runtime.askSide(id, "Explain"))
                val next = runtime.state.value!!
                assertEquals(failedReply, next.sideChats.single().messages[1])
                assertEquals(4, next.sideChats.single().messages.size)
                assertEquals(22L, next.inputTokens)
            } finally { join(runtime.stop()) }
        }
    }

    @Test
    fun nativeTurnSharesClarificationIntoArchiveAndKeepsHelperIsolated() = runBlocking {
        SessionStore(app, null).use { store ->
            val chat = NativeChat.parse(JSONObject().put("id", "native-side").put("version", NativeChat.VERSION)
                .put("kind", "teach").put("messages", JSONArray()
                    .put(JSONObject().put("id", "u1").put("role", "user").put("content", "Teach rates").put("timestamp", 1))
                    .put(JSONObject().put("id", "a1").put("role", "assistant").put("stopReason", "stop").put("timestamp", 2)
                        .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "A rate describes change."))))).toString())
            val original = store.saveNative(RuntimeSession(id = "native-side", goal = "Rates", model = "fixture",
                connection = "key:openai", nativeRecord = chat))
            var calls = 0
            var afterTurns = 0
            val runtime = SessionRuntime(app, store, ModelProvider { request, _ ->
                if (++calls == 1) return@ModelProvider response("A comparison of two changes.")
                val payload = request.getJSONArray("input").toString()
                assertTrue(payload.contains("What is a rate?"))
                assertTrue(payload.contains("A comparison of two changes."))
                response("Continuing the lesson.")
            }, afterTurn = { afterTurns++ })
            try {
                join(runtime.open(original.id))
                val anchor = runtime.state.value!!.items.first { it.role == Role.PROSE }.id
                val id = withContext(Dispatchers.Main) { runtime.sideChat(original.id, anchor, "rate") }
                join(runtime.askSide(id, "What is a rate?"))
                assertEquals(0, afterTurns)
                assertEquals(2, store.load(original.id)!!.nativeRecord!!.snapshot().getJSONArray("messages").length())
                withContext(Dispatchers.Main) { runtime.edit("Got it, continue", -1, 60, true) }
                join(runtime.send())
                val saved = store.load(original.id)!!
                assertEquals(2, calls)
                assertEquals(1, afterTurns)
                assertTrue(saved.sideChats.single().messages.all { it.shared })
                assertTrue(saved.nativeRecord!!.snapshot().getJSONArray("messages").objects().any { SideChat.isEntry(it) })
                assertFalse(saved.items.any { it.text.contains("Recorded learner–helper") })
            } finally { join(runtime.stop()) }
        }
    }

    @Test
    fun limitsAndImportedSessionsAreRejectedSafely() = runBlocking {
        SessionStore(app, null).use { store ->
            val items = (1L..17L).map { TextDisplayItem(it, "Explanation $it") }
            val fullThreads = (1L..16L).map { i -> SideChat(anchor = i, sourceHash = fingerprint("Explanation $i"), quote = "q") }
            val imported = initial().copy(id = "imp", connection = "imported")
            val capped = initial().copy(id = "cap", items = items, sideChats = fullThreads)
            val fullMessages = initial().copy(id = "msg", sideChats = listOf(SideChat(id = "t1", anchor = 1,
                sourceHash = fingerprint("A rate describes change."), quote = "rate",
                messages = (1..32).map { SideMessage(role = if (it % 2 == 1) "user" else "assistant", text = "m$it") })))
            val streaming = initial().copy(id = "out")
            listOf(imported, capped, fullMessages, streaming).forEach(store::save)
            var calls = 0
            val runtime = SessionRuntime(app, store, ModelProvider { _, delta ->
                calls++; delta("x".repeat(6001)); response("x".repeat(6001))
            })
            try {
                join(runtime.open(imported.id))
                val impError = runCatching { withContext(Dispatchers.Main) { runtime.sideChat(imported.id, 1, "rate") } }.exceptionOrNull()
                assertEquals("side_unavailable", (impError as? ProviderFailure)?.reason)

                join(runtime.open(capped.id))
                val capError = runCatching { withContext(Dispatchers.Main) { runtime.sideChat(capped.id, 17, "Explanation 17") } }.exceptionOrNull()
                assertEquals("side_limit", (capError as? ProviderFailure)?.reason)

                join(runtime.open(fullMessages.id))
                join(runtime.askSide("t1", "One more"))
                assertEquals("side_limit", runtime.state.value!!.sideChats.single().error)
                assertEquals(0, calls)

                join(runtime.open(streaming.id))
                val id = withContext(Dispatchers.Main) { runtime.sideChat(streaming.id, 1, "rate") }
                join(runtime.askSide(id, "Long reply"))
                val reply = runtime.state.value!!.sideChats.single().messages.last()
                assertEquals("error", reply.status)
                assertEquals("output_limit", runtime.state.value!!.sideChats.single().error)
            } finally { join(runtime.stop()) }
        }
    }
}
