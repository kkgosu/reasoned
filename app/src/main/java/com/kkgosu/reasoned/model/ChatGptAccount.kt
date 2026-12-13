package com.kkgosu.reasoned.model

internal data class ChatGptAccount(
    val id: String,
    val label: String,
    val connected: Boolean,
    val plan: Boolean,
    val expiresAt: Long,
    val canRefresh: Boolean
) {
    val expired: Boolean get() = connected && expiresAt <= System.currentTimeMillis()
}

internal data class ChatGptModel(val slug: String, val name: String)
internal data class ChatGptStatus(
    val accounts: List<ChatGptAccount> = emptyList(),
    val active: String = "",
    val busy: Boolean = false,
    val error: String = ""
)
