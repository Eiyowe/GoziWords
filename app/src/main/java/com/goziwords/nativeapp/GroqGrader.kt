package com.goziwords.nativeapp

import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class AiProviderPreset(
    val id: String,
    val label: String,
    val shortName: String,
    val baseUrl: String,
    val defaultModel: String,
    val models: List<Pair<String, String>>,
    val keyHint: String
)

object GroqGrader {
    private val gson = Gson()
    private val THINK_BLOCK_RE = Regex("(?is)<think>.*?</think>")

    val PROVIDER_PRESETS = listOf(
        AiProviderPreset(
            id = "nvidia",
            label = "NVIDIA",
            shortName = "NVIDIA",
            baseUrl = "https://integrate.api.nvidia.com/v1",
            defaultModel = "z-ai/glm-5.3-flash",
            models = listOf(
                "z-ai/glm-5.3-flash" to "GLM-5.3-Flash",
                "moonshotai/kimi-k3.1-pro" to "Kimi K3.1 Pro · 识图",
                "nvidia/nemotron-3.5-super-vl-120b-a12b" to "Nemotron VL · 识图",
                "minimaxai/minimax-m3.1-flash" to "MiniMax M3.1"
            ),
            keyHint = "nvapi-..."
        ),
        AiProviderPreset(
            id = "zhipu",
            label = "智谱",
            shortName = "智谱",
            baseUrl = "https://open.bigmodel.cn/api/paas/v4",
            defaultModel = "glm-4.7-flash",
            models = listOf(
                "glm-4.7-flash" to "GLM-4.7-Flash",
                "glm-4v-flash" to "GLM-4V-Flash · 识图",
                "glm-4-flash" to "GLM-4-Flash",
                "glm-4-plus" to "GLM-4-Plus"
            ),
            keyHint = "API Key"
        ),
        AiProviderPreset(
            id = "siliconflow",
            label = "硅基流动",
            shortName = "硅基流动",
            baseUrl = "https://api.siliconflow.cn/v1",
            defaultModel = "Qwen/Qwen2.5-7B-Instruct",
            models = listOf(
                "Qwen/Qwen2.5-7B-Instruct" to "Qwen2.5 7B",
                "Qwen/Qwen2.5-VL-72B-Instruct" to "Qwen2.5-VL · 识图",
                "deepseek-ai/DeepSeek-V3" to "DeepSeek V3",
                "Qwen/Qwen3-8B" to "Qwen3 8B"
            ),
            keyHint = "sk-..."
        ),
        AiProviderPreset(
            id = "deepseek",
            label = "DeepSeek",
            shortName = "DeepSeek",
            baseUrl = "https://api.deepseek.com/v1",
            defaultModel = "deepseek-chat",
            models = listOf(
                "deepseek-chat" to "DeepSeek-V3",
                "deepseek-reasoner" to "DeepSeek-R1"
            ),
            keyHint = "sk-..."
        ),
        AiProviderPreset(
            id = "groq",
            label = "Groq",
            shortName = "Groq",
            baseUrl = "https://api.groq.com/openai/v1",
            defaultModel = "openai/gpt-oss-120b",
            models = listOf(
                "openai/gpt-oss-120b" to "GPT-OSS 120B",
                "qwen/qwen3.8-27b" to "Qwen 3.8 27B",
                "openai/gpt-oss-20b" to "GPT-OSS 20B"
            ),
            keyHint = "gsk_..."
        ),
        AiProviderPreset(
            id = "openrouter",
            label = "OpenRouter",
            shortName = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            defaultModel = "openrouter/free",
            models = listOf(
                "openrouter/free" to "Free Auto",
                "meta-llama/llama-3.3-70b-instruct:free" to "Llama 3.3 70B",
                "google/gemma-3-27b-it:free" to "Gemma 3 27B"
            ),
            keyHint = "sk-or-..."
        )
    )

    fun normalizeBaseUrl(raw: String): String {
        val clean = raw.trim()
            .trimEnd('/')
            .removeSuffix("/chat/completions")
            .removeSuffix("/models")
            .trimEnd('/')
        return clean.ifEmpty { "https://api.groq.com/openai/v1" }
    }

    fun matchPreset(baseUrl: String): AiProviderPreset? {
        val norm = normalizeBaseUrl(baseUrl).lowercase()
        return PROVIDER_PRESETS.firstOrNull { preset ->
            val pHost = extractHost(preset.baseUrl).lowercase()
            pHost.isNotEmpty() && norm.contains(pHost)
        }
    }

    fun providerShortName(baseUrl: String): String {
        return matchPreset(baseUrl)?.shortName ?: "AI"
    }

    private fun extractHost(baseUrl: String): String {
        return try {
            URL(normalizeBaseUrl(baseUrl)).host.ifEmpty { baseUrl }
        } catch (_: Throwable) {
            baseUrl
        }
    }

    suspend fun fetchAvailableModels(baseUrl: String, apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("请先填写 API Key"))
        }
        val cleanBase = normalizeBaseUrl(baseUrl)
        val host = extractHost(cleanBase)
        var conn: HttpURLConnection? = null
        try {
            val url = URL("$cleanBase/models")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Authorization", "Bearer $cleanKey")
                setRequestProperty("Accept", "application/json")
                if (host.contains("openrouter.ai", ignoreCase = true)) {
                    setRequestProperty("HTTP-Referer", "https://goziwords.app")
                    setRequestProperty("X-Title", "GoziWords")
                }
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code == 404 || code == 405) {
                return@withContext Result.failure(Exception("该服务商不支持拉取模型列表，可直接点选上方预设模型或手动输入模型名"))
            }
            if (code !in 200..299) {
                return@withContext Result.failure(Exception(mapHttpError(code, "", host, body, hasImage = false)))
            }
            val root = JsonParser.parseString(body).asJsonObject
            val arr = root.getAsJsonArray("data")
            val excluded = listOf("whisper", "tts", "playai", "guard", "orpheus", "distil", "embedding", "rerank", "cogview")
            val ids = ArrayList<String>()
            if (arr != null) {
                for (el in arr) {
                    val id = el.asJsonObject?.get("id")?.asString ?: continue
                    val lc = id.lowercase()
                    if (excluded.none { lc.contains(it) }) {
                        ids.add(id)
                    }
                }
            }
            ids.sort()
            if (ids.isEmpty()) {
                Result.failure(Exception("未拉取到可用的对话模型"))
            } else {
                Result.success(ids)
            }
        } catch (t: Throwable) {
            Result.failure(Exception(mapNetworkError(t, host)))
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun grade(
        baseUrl: String,
        apiKey: String,
        model: String,
        level: Int,
        mode: String,
        promptText: String,
        referenceSample: String,
        userDraft: String,
        imageBase64DataUrl: String? = null
    ): Result<AiGradeResult> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("请先配置 AI API Key"))
        }
        val cleanBase = normalizeBaseUrl(baseUrl)
        val host = extractHost(cleanBase)
        val defaultFallbackModel = matchPreset(cleanBase)?.defaultModel ?: "openai/gpt-oss-120b"
        val activeModel = model.trim().ifEmpty { defaultFallbackModel }
        val examLabel = if (level == 4) "大学英语四级 (CET-4)" else "大学英语六级 (CET-6)"
        val isWriting = mode == "writing"
        val hasImage = !imageBase64DataUrl.isNullOrBlank()

        val transcribedRule = if (hasImage) {
            ",\n  \"transcribed\": \"完整准确转写图片中学生的英文手写作答原文（保留真实拼写错误以便对照纠错）\""
        } else {
            ""
        }

        val systemPrompt = if (isWriting) {
            """
            你是一位经验丰富的中国大学英语四六级 ($examLabel) 阅卷组资深老师。
            请严格依据官方 15 分制评分标准（14分档/11分档/8分档/5分档/2分档），从切题与内容完整度、结构连贯性、语法准确性与词汇丰富度四个维度批改学生作文。
            务必只输出合法 JSON 对象，禁止输出任何 Markdown 代码块或额外解释文字。JSON 字段必须严格如下：
            {
              "score": 整数(0到15),
              "band": "档位标签，如：一档高分(14-15分) / 二档良好(11-13分) / 三档及格(8-10分) / 四档待提升(5-7分)",
              "summary": "2到3句精准中文总评，点明失分点与提分优先级",
              "strengths": ["中文指出1-3条写得好的地方，可引用学生原句"],
              "issues": ["中文指出语法/拼写/搭配/逻辑错误，格式：原句/问题 -> 修改建议"],
              "upgrades": ["给出2-4组高分替换或句式升级，格式：原表达 -> 推荐四六级高分表达（附简短中文说明）"],
              "polished": "基于学生原稿立意润色后的完整英文高分修改稿"$transcribedRule
            }
            """.trimIndent()
        } else {
            """
            你是一位经验丰富的中国大学英语四六级 ($examLabel) 汉译英阅卷组资深老师。
            请严格依据官方 15 分制段落翻译评分标准，重点核查：关键词汇准确度、句式语态与时态正确性、长难句逻辑衔接以及中式英语 (Chinglish) 问题。
            务必只输出合法 JSON 对象，禁止输出任何 Markdown 代码块或额外解释文字。JSON 字段必须严格如下：
            {
              "score": 整数(0到15),
              "band": "档位标签，如：一档高分(14-15分) / 二档良好(11-13分) / 三档及格(8-10分) / 四档待提升(5-7分)",
              "summary": "2到3句精准中文总评，点明漏译/误译与提分关键",
              "strengths": ["中文肯定1-3处准确地道或句式处理得当的译法"],
              "issues": ["中文指出漏译/误译/时态/主谓一致/中式英语问题，格式：问题表达 -> 修正译法"],
              "upgrades": ["给出2-4个核心考点词或句式亮点表达，格式：原译/考点词 -> 地道英文表达"],
              "polished": "在保留准确译意基础上更地道的高分参考润色译文（英文）"$transcribedRule
            }
            """.trimIndent()
        }

        val draftSection = when {
            hasImage && userDraft.isNotBlank() -> "$userDraft\n（并结合随附的手写稿图片进行识图与批改）"
            hasImage -> "请先精准识别随附图片中的学生英文手写作答，填入 JSON 的 transcribed 字段，再依据该作答与真题标准严格批改。"
            else -> userDraft
        }

        val userPrompt = if (isWriting) {
            """
            【考试级别】$examLabel · 写作
            【真题题目】
            $promptText

            【官方参考范文（仅作阅卷尺度与高分表达参照，禁止直接原封抄给学生当润色稿）】
            $referenceSample

            【学生作答】
            $draftSection
            """.trimIndent()
        } else {
            """
            【考试级别】$examLabel · 汉译英段落翻译
            【中文原文】
            $promptText

            【官方参考译文（仅作阅卷尺度参照）】
            $referenceSample

            【学生译文】
            $draftSection
            """.trimIndent()
        }

        val userMessageContent: Any = if (hasImage) {
            listOf(
                mapOf("type" to "text", "text" to userPrompt),
                mapOf("type" to "image_url", "image_url" to mapOf("url" to imageBase64DataUrl!!))
            )
        } else {
            userPrompt
        }

        try {
            var res = sendChatRequest(
                endpoint = "$cleanBase/chat/completions",
                host = host,
                apiKey = cleanKey,
                model = activeModel,
                systemPrompt = systemPrompt,
                userMessageContent = userMessageContent,
                includeJsonResponseFormat = true
            )

            // Fallback without response_format for providers/models that reject json_object
            if (res.first == 400 && isResponseFormatUnsupported(res.second)) {
                res = sendChatRequest(
                    endpoint = "$cleanBase/chat/completions",
                    host = host,
                    apiKey = cleanKey,
                    model = activeModel,
                    systemPrompt = systemPrompt,
                    userMessageContent = userMessageContent,
                    includeJsonResponseFormat = false
                )
            }

            val code = res.first
            val body = res.second
            if (code !in 200..299) {
                return@withContext Result.failure(Exception(mapHttpError(code, activeModel, host, body, hasImage)))
            }

            val root = JsonParser.parseString(body).asJsonObject
            val content = root.getAsJsonArray("choices")
                ?.firstOrNull()
                ?.asJsonObject
                ?.getAsJsonObject("message")
                ?.get("content")
                ?.asString
                ?: return@withContext Result.failure(Exception("AI 返回内容为空，请重试"))

            val jsonText = extractJsonObject(content)
            val parsed = JsonParser.parseString(jsonText).asJsonObject
            val score = (parsed.get("score")?.asInt ?: 0).coerceIn(0, 15)
            val band = parsed.get("band")?.asString?.trim().orEmpty().ifEmpty { defaultBand(score) }
            val summary = parsed.get("summary")?.asString?.trim().orEmpty()
            val strengths = readStringList(parsed.get("strengths"))
            val issues = readStringList(parsed.get("issues"))
            val upgrades = readStringList(parsed.get("upgrades"))
            val polished = parsed.get("polished")?.asString?.trim().orEmpty()
            val transcribed = parsed.get("transcribed")?.asString?.trim().orEmpty()

            Result.success(
                AiGradeResult(
                    score = score,
                    band = band,
                    summary = summary,
                    strengths = strengths,
                    issues = issues,
                    upgrades = upgrades,
                    polished = polished,
                    transcribed = transcribed,
                    model = activeModel,
                    timestamp = System.currentTimeMillis()
                )
            )
        } catch (t: Throwable) {
            Result.failure(Exception(mapNetworkError(t, host)))
        }
    }

    private fun sendChatRequest(
        endpoint: String,
        host: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userMessageContent: Any,
        includeJsonResponseFormat: Boolean
    ): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(endpoint)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                readTimeout = 60_000
                doOutput = true
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                if (host.contains("openrouter.ai", ignoreCase = true)) {
                    setRequestProperty("HTTP-Referer", "https://goziwords.app")
                    setRequestProperty("X-Title", "GoziWords")
                }
            }

            val payload = LinkedHashMap<String, Any>()
            payload["model"] = model
            payload["temperature"] = 0.25
            payload["max_tokens"] = 2048
            if (includeJsonResponseFormat) {
                payload["response_format"] = mapOf("type" to "json_object")
            }
            payload["messages"] = listOf(
                mapOf("role" to "system", "content" to systemPrompt),
                mapOf("role" to "user", "content" to userMessageContent)
            )
            val payloadJson = gson.toJson(payload)
            conn.outputStream.use { it.write(payloadJson.toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return code to body
        } finally {
            conn?.disconnect()
        }
    }

    private fun isResponseFormatUnsupported(errorBody: String): Boolean {
        val lc = errorBody.lowercase()
        return lc.contains("response_format") || lc.contains("json_object") || lc.contains("unsupported")
    }

    private fun isVisionUnsupported(errorBody: String): Boolean {
        val lc = errorBody.lowercase()
        return lc.contains("image") || lc.contains("vision") || lc.contains("multimodal") ||
            lc.contains("array") || lc.contains("content")
    }

    private fun extractJsonObject(raw: String): String {
        var s = THINK_BLOCK_RE.replace(raw, "").trim()
        if (s.startsWith("```")) {
            s = s.removePrefix("```json").removePrefix("```").trim()
            if (s.endsWith("```")) s = s.dropLast(3).trim()
        }
        val firstBrace = s.indexOf('{')
        val lastBrace = s.lastIndexOf('}')
        return if (firstBrace >= 0 && lastBrace > firstBrace) {
            s.substring(firstBrace, lastBrace + 1)
        } else {
            s
        }
    }

    private fun readStringList(el: com.google.gson.JsonElement?): List<String> {
        if (el == null || !el.isJsonArray) return emptyList()
        val out = ArrayList<String>()
        for (item in el.asJsonArray) {
            if (item != null && !item.isJsonNull) {
                val str = item.asString.trim()
                if (str.isNotEmpty()) out.add(str)
            }
        }
        return out
    }

    private fun defaultBand(score: Int): String = when {
        score >= 13 -> "一档高分 (${score}/15)"
        score >= 10 -> "二档良好 (${score}/15)"
        score >= 7 -> "三档及格 (${score}/15)"
        else -> "待提升 (${score}/15)"
    }

    private fun mapHttpError(code: Int, model: String, host: String, body: String, hasImage: Boolean): String {
        val detail = try {
            JsonParser.parseString(body).asJsonObject
                ?.getAsJsonObject("error")
                ?.get("message")
                ?.asString
                ?.take(120)
        } catch (_: Throwable) {
            null
        }
        if (hasImage && (code == 400 || code == 422) && isVisionUnsupported(body)) {
            return "当前模型 ($model) 不支持图片识别，请在 AI 配置中切换支持视觉的模型（如智谱 glm-4v-flash、NVIDIA kimi-k3.1-pro / nemotron-3.5-super-vl 或 Qwen-VL）"
        }
        return when (code) {
            401 -> "API Key 无效或已过期，请检查后重试"
            403 -> "接口 ($host) 拒绝访问 (403)，若使用海外接口请检查网络/地区限制，或改用国内直连服务商"
            429 -> "请求过于频繁或额度超限，请稍后再试"
            400, 404, 422 -> if (model.isNotEmpty()) {
                "当前模型 ($model) 不可用${if (detail != null) "：$detail" else ""}，请在 AI 配置中切换或拉取模型"
            } else {
                "请求参数有误：${detail ?: "HTTP $code"}"
            }
            else -> "AI 接口异常 (HTTP $code)${if (detail != null) "：$detail" else ""}"
        }
    }

    private fun mapNetworkError(t: Throwable, host: String): String {
        val msg = t.message?.lowercase().orEmpty()
        return when {
            msg.contains("unknownhost") || msg.contains("failed to connect") || msg.contains("network") ->
                "无法连接 $host，请检查网络或切换国内直连服务商（如智谱/硅基流动/DeepSeek）"
            msg.contains("timeout") ->
                "接口 ($host) 响应超时，请稍后重试或切换轻量 Flash 模型"
            else -> t.message ?: "批改请求失败，请稍后重试"
        }
    }
}
