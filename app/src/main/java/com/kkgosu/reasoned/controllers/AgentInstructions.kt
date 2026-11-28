package com.kkgosu.reasoned.controllers

import android.content.res.AssetManager

internal object AgentInstructions {
    const val VERSION = "learnharness-bd74d9d4fba1-v12"

    fun sideChat(assets: AssetManager): String {
        val root = "learnharness/src/agent/prompts"
        val paths = listOf("$root/side-chat/00-base.md", "$root/shared/10-voice.md", "$root/shared/15-accuracy.md",
            "$root/shared/40-formatting.md", "$root/side-chat/90-style.md", "agents/side-chat-compatibility.md")
        return paths.joinToString("\n\n---\n\n") { path -> assets.open(path).bufferedReader().use { it.readText().trim() } }
    }

    fun compose(assets: AssetManager, phase: String, native: Boolean = false): String {
        val agent = when (phase) {
            "probe" -> "prober"
            "teacher", "practice" -> phase
            else -> error("Unknown agent phase")
        }
        val root = "learnharness/src/agent"
        fun fragments(directory: String) = assets.list("$root/prompts/$directory").orEmpty()
            .filter { it.matches(Regex("[0-9]+-[\\w.-]+\\.md")) }.sorted()
            .map { "prompts/$directory/$it" }

        val shared = fragments("shared").filter {
            agent != "practice" || it.substringAfterLast('/') in setOf(
                "10-voice.md", "15-accuracy.md", "16-mental-model.md", "35-side-conversations.md", "40-formatting.md",
            )
        }
        val paths =
            (if (agent == "practice") emptyList() else listOf("system-prompt.md")) + fragments(agent) + shared
        val source = paths.map {
            assets.open("$root/$it").bufferedReader().use { reader -> reader.readText().trim() }
        }
            .filter { it.isNotEmpty() }.joinToString("\n\n---\n\n")
        val compatibility = assets.open(if (!native) "agents/android-compatibility.md"
            else if (phase == "practice") "agents/native-practice-compatibility.md" else "agents/native-teaching-compatibility.md").bufferedReader()
            .use { it.readText().trim() }
        return "$source\n\n---\n\n$compatibility"
    }
}
