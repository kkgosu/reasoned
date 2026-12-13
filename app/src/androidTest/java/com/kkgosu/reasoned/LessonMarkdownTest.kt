package com.kkgosu.reasoned

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kkgosu.reasoned.ui.text.lessonMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LessonMarkdownTest {
    @Test
    fun importantCalloutParsingKeepsContentAndLeavesQuotesAndCodeAlone() {
        val app = ApplicationProvider.getApplicationContext<ReasonedApplication>()
        val renderer = lessonMarkdown(app)
        val label = app.getString(R.string.markdown_important)
        for (opening in listOf("> [!IMPORTANT]\n> ", "> [!IMPORTANT] ")) {
            val tree = renderer.parse(opening + "A **key** point.\n>\n> Another paragraph.\n\nOutside.")
            repeat(2) { // Rendering the same parsed tree must not duplicate the label.
                val rendered = renderer.render(tree)
                assertEquals("$label\n\nA key point.\n\nAnother paragraph.\n\nOutside.", rendered.toString())
            }
        }
        assertEquals(label, renderer.toMarkdown("> [!IMPORTANT]").toString())
        val list = renderer.toMarkdown("> [!IMPORTANT]\n>\n> - First\n> - Second")
        assertTrue(list.toString().startsWith("$label\n\nFirst"))
        assertFalse(list.contains("[!IMPORTANT]"))
        for (source in listOf(
            "[!IMPORTANT] Plain prose",
            "> Ordinary quote with [!IMPORTANT] inside.",
            "> [!IMPORTANT]suffix",
            "> [!NOTE]\n> Unhandled type stays literal.",
            "> `[!IMPORTANT]`",
            "```markdown\n> [!IMPORTANT]\n> Literal code.\n```",
            "> ```markdown\n> [!IMPORTANT]\n> ```",
        )) {
            val rendered = renderer.toMarkdown(source)
            assertTrue(rendered.contains(if (source.contains("[!NOTE]")) "[!NOTE]" else "[!IMPORTANT]"))
        }
    }
}
