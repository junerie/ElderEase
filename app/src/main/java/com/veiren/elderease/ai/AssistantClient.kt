package com.veiren.elderease.ai

import android.util.Log
import com.veiren.elderease.BuildConfig
import com.veiren.elderease.data.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** One line of the conversation, as the assistant sees it. */
data class ChatTurn(val text: String, val fromUser: Boolean)

/**
 * Talks to the ElderEase backend (see `backend/`), which calls Claude.
 * The Anthropic API key stays on the server; the app only knows the backend URL
 * and a shared app token. If the backend is not configured or fails, the
 * offline [AIResponseGenerator] answers instead, so the user always gets a reply.
 */
class AssistantClient(
    private val backendUrl: String = BuildConfig.ASSISTANT_BACKEND_URL,
    private val appToken: String = BuildConfig.ASSISTANT_APP_TOKEN,
) {
    companion object {
        private const val TAG = "AssistantClient"
        private const val MAX_HISTORY_TURNS = 20
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 60_000
    }

    val isOnlineConfigured: Boolean get() = backendUrl.isNotBlank()

    data class Reply(val text: String, val fromAi: Boolean)

    suspend fun reply(
        history: List<ChatTurn>,
        alias: String?,
        language: AppLanguage,
    ): Reply {
        val lastUserText = history.lastOrNull { it.fromUser }?.text.orEmpty()
        if (isOnlineConfigured) {
            try {
                val text = withContext(Dispatchers.IO) { callBackend(history, alias, language) }
                if (text.isNotBlank()) return Reply(text, fromAi = true)
            } catch (e: Exception) {
                Log.w(TAG, "Backend unavailable, using offline replies", e)
            }
        }
        return Reply(AIResponseGenerator(language).generateConversationResponse(lastUserText, alias), fromAi = false)
    }

    private fun callBackend(history: List<ChatTurn>, alias: String?, language: AppLanguage): String {
        // The API needs the conversation to start with the user and alternate roles.
        val turns = history.takeLast(MAX_HISTORY_TURNS).dropWhile { !it.fromUser }
        val messages = JSONArray()
        turns.forEach { turn ->
            messages.put(JSONObject().put("role", if (turn.fromUser) "user" else "assistant").put("content", turn.text))
        }
        val body = JSONObject()
            .put("messages", messages)
            .put("language", language.code)
            .put("alias", alias ?: JSONObject.NULL)

        val url = URL(backendUrl.trimEnd('/') + "/chat")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (appToken.isNotBlank()) setRequestProperty("X-App-Token", appToken)
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("Backend returned HTTP $code: $response")
            return JSONObject(response).optString("reply", "")
        } finally {
            connection.disconnect()
        }
    }
}
