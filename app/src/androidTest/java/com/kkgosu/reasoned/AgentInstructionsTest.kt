package com.kkgosu.reasoned

import androidx.test.platform.app.InstrumentationRegistry
import com.kkgosu.reasoned.controllers.AgentInstructions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class AgentInstructionsTest {
    private val assets get() = InstrumentationRegistry.getInstrumentation().targetContext.assets
    private fun hash(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun vendoredInstructionsAndSkillsMatchPinnedSourceBytes() {
        val lines =
            assets.open("learnharness/SOURCE.sha256").bufferedReader().use { it.readLines() }
        assertEquals(40, lines.size)
        for (line in lines) {
            val (expected, path) = line.split("  ", limit = 2)
            val bytes = assets.open("learnharness/$path").use { it.readBytes() }
            assertEquals(path, expected, hash(bytes))
        }
    }

    @Test
    fun compactionPromptIsProjectedExactlyFromPinnedSource() {
        val source = assets.open("learnharness/src/core/compaction.ts").bufferedReader()
            .use { it.readText() }
        val expected = source.substringAfter("export function buildCompactionPrompt(")
            .substringAfter("return `").substringBefore("`;")
            .replace("\${planSection}", "{{PLAN}}")
            .replace("\${input.spanText}", "{{TRANSCRIPT}}") + "\n"
        assertEquals(
            expected,
            assets.open("agents/compaction.md").bufferedReader().use { it.readText() })
    }

    @Test
    fun sideHelperUsesTheExactUpstreamFiveFragmentsAndSeparateAndroidBoundary() {
        val appendix = "\n\n---\n\n" + assets.open("agents/side-chat-compatibility.md").bufferedReader().use { it.readText().trim() }
        val prompt = AgentInstructions.sideChat(assets)
        assertTrue(prompt.endsWith(appendix))
        assertEquals("bba3bd2c951a49cbd54f405bb433885a8776248db61f2a1cc77bfa27a8a19fdb",
            hash(prompt.removeSuffix(appendix).toByteArray(Charsets.UTF_8)))
        assertTrue(prompt.contains("There are no tools"))
        assertTrue(prompt.contains("Do not solve it"))
    }

    @Test
    fun compositionMatchesEveryUpstreamRoleWithSeparateAndroidAppendix() {
        for ((phase, expected) in listOf(
            "probe" to "882c088e47c32bba222bbff8c04499583a472572677f73b473fd4419f192a879",
            "teacher" to "a6ed436aa1d627ee7271bf089cc627d7a84d6f731c4e678610c8cad0826ffb8e",
            "practice" to "290923bd7c9730303b52f11a375bd98ab1aea95f33bcdaa8b1d4b16ca2e83dce",
        )) {
            for (native in listOf(false, true)) {
                val path = if (!native) "agents/android-compatibility.md"
                    else if (phase == "practice") "agents/native-practice-compatibility.md"
                    else "agents/native-teaching-compatibility.md"
                val compatibility = assets.open(path).bufferedReader().use { it.readText().trim() }
                val appendix = "\n\n---\n\n$compatibility"
                val instructions = AgentInstructions.compose(assets, phase, native)
                assertTrue(instructions.endsWith(appendix))
                assertEquals(phase, expected, hash(instructions.removeSuffix(appendix).toByteArray(Charsets.UTF_8)))
            }
        }
    }
}
