package com.goziwords.nativeapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.runtime.Immutable
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

@Immutable
data class WordItem(
    val w: String = "",
    val p: String = "",
    val m: String = "",
    val lv: Int = 4,
    val ex: String = "",
    val cn: String = "",
    val a: String = ""
)

@Immutable
data class ReadingPaper(
    val id: String = "",
    val level: Int = 4,
    val year: Int = 2024,
    val session: String = "06",
    val set: Int = 1,
    val source: String = "",
    val sections: List<ReadingSection> = emptyList()
)

@Immutable
data class ReadingSection(
    val type: String = "",
    val title: String? = null,
    val directions: String? = null,
    val passage: String? = null,
    val wordBank: List<WordBankItem>? = null,
    val answers: Map<String, String>? = null,
    val passageTitle: String? = null,
    val paragraphs: List<MatchParagraph>? = null,
    val questions: List<MatchQuestion>? = null,
    val passages: List<McqPassage>? = null
)

@Immutable
data class WordBankItem(
    val key: String = "",
    val word: String = ""
)

@Immutable
data class MatchParagraph(
    val key: String = "",
    val text: String = ""
)

@Immutable
data class MatchQuestion(
    val n: Int = 0,
    val text: String = "",
    val answer: String = ""
)

@Immutable
data class McqPassage(
    val passage: String = "",
    val questions: List<McqQuestion> = emptyList()
)

@Immutable
data class McqQuestion(
    val n: Int = 0,
    val text: String = "",
    val options: List<McqOption> = emptyList(),
    val answer: String = ""
)

@Immutable
data class McqOption(
    val key: String = "",
    val text: String = ""
)

@Immutable
data class WordSm2State(
    val ef: Double = 2.5,
    val iv: Int = 0,
    val rp: Int = 0,
    val due: Long = 0L,
    val lg: Int = 0
)

@Immutable
data class PaperProgress(
    val cloze: Map<Int, String> = emptyMap(),
    val clozeChecked: Boolean = false,
    val match: Map<Int, String> = emptyMap(),
    val mcq: Map<Int, String> = emptyMap(),
    val elim: Set<String> = emptySet()
)

@Immutable
data class WriteTransPaper(
    val id: String = "",
    val level: Int = 4,
    val year: Int = 2024,
    val session: String = "06",
    val set: Int = 1,
    val writingPrompt: String = "",
    val writingSample: String = "",
    val translationPrompt: String = "",
    val translationSample: String = ""
)

@Immutable
data class AiGradeResult(
    val score: Int = 0,
    val band: String = "",
    val summary: String = "",
    val strengths: List<String> = emptyList(),
    val issues: List<String> = emptyList(),
    val upgrades: List<String> = emptyList(),
    val polished: String = "",
    val transcribed: String = "",
    val model: String = "",
    val timestamp: Long = 0L
)

@Immutable
data class WriteTransProgress(
    val writingDraft: String = "",
    val translationDraft: String = "",
    val writingGrade: AiGradeResult? = null,
    val translationGrade: AiGradeResult? = null
)

object Sm2Engine {
    private const val DAY_MS = 86_400_000L

    fun preview(state: WordSm2State?, grade: Int): Pair<String, WordSm2State> {
        val s = state ?: WordSm2State()
        val now = System.currentTimeMillis()
        return when (grade) {
            0 -> "本组重练" to WordSm2State(ef = s.ef, iv = 0, rp = 0, due = now, lg = 0)
            1 -> {
                val iv = if (s.rp == 0) 1 else max(1, (s.iv * 1.2).roundToInt())
                val ef = max(1.3, s.ef - 0.15)
                "${iv}天后" to WordSm2State(ef = ef, iv = iv, rp = s.rp + 1, due = now + iv * DAY_MS, lg = 1)
            }
            2 -> {
                val iv = when (s.rp) {
                    0 -> 1
                    1 -> 3
                    else -> (s.iv * s.ef).roundToInt()
                }
                "${iv}天后" to WordSm2State(ef = s.ef, iv = iv, rp = s.rp + 1, due = now + iv * DAY_MS, lg = 2)
            }
            else -> {
                val iv = if (s.rp == 0) 4 else (s.iv * s.ef * 1.3).roundToInt()
                "${iv}天后" to WordSm2State(ef = s.ef + 0.15, iv = iv, rp = s.rp + 1, due = now + iv * DAY_MS, lg = 3)
            }
        }
    }
}

class GoziRepository(context: Context) {
    private val appCtx = context.applicationContext
    private val gson = Gson()
    private val prefs = appCtx.getSharedPreferences("gozi_native_prefs_v1", Context.MODE_PRIVATE)
    private val customBgFile = File(appCtx.filesDir, "gozi_custom_backdrop.jpg")

    fun loadWords(): List<WordItem> {
        val json = appCtx.assets.open("words.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val type = object : TypeToken<List<WordItem>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    fun loadReadings(): List<ReadingPaper> {
        val json = appCtx.assets.open("reading.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val type = object : TypeToken<List<ReadingPaper>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    fun loadWriteTransPapers(): List<WriteTransPaper> {
        val json = appCtx.assets.open("writing_translation.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val type = object : TypeToken<List<WriteTransPaper>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    fun buildWordIndex(words: List<WordItem>): Map<String, WordItem> {
        val map = HashMap<String, WordItem>(words.size * 2)
        for (w in words) {
            val lc = w.w.lowercase()
            if (!map.containsKey(lc)) map[lc] = w
        }
        return map
    }

    fun lookupWord(index: Map<String, WordItem>, raw: String): WordItem? {
        val lc = raw.lowercase().trim { !it.isLetter() && it != '\'' && it != '-' }
        if (lc.isEmpty()) return null
        val cands = ArrayList<String>(8)
        cands.add(lc)
        if (lc.endsWith("s")) cands.add(lc.dropLast(1))
        if (lc.endsWith("es")) cands.add(lc.dropLast(2))
        if (lc.endsWith("ed")) {
            cands.add(lc.dropLast(2))
            cands.add(lc.dropLast(1))
        }
        if (lc.endsWith("d")) cands.add(lc.dropLast(1))
        if (lc.endsWith("ing")) {
            cands.add(lc.dropLast(3))
            cands.add(lc.dropLast(3) + "e")
        }
        if (lc.endsWith("ly")) cands.add(lc.dropLast(2))
        if (lc.endsWith("ies")) cands.add(lc.dropLast(3) + "y")
        if (lc.length > 3 && lc[lc.length - 3] == lc[lc.length - 4] && lc.endsWith("ed")) {
            cands.add(lc.dropLast(3))
        }
        if (lc.length > 4 && lc[lc.length - 4] == lc[lc.length - 5] && lc.endsWith("ing")) {
            cands.add(lc.dropLast(4))
        }
        for (c in cands) {
            index[c]?.let { return it }
        }
        return null
    }

    fun loadSm2States(): Map<String, WordSm2State> {
        val raw = prefs.getString("sm2_states", null) ?: return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, WordSm2State>>() {}.type
            gson.fromJson(raw, type) ?: emptyMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveSm2States(states: Map<String, WordSm2State>) {
        prefs.edit().putString("sm2_states", gson.toJson(states)).apply()
    }

    fun loadReadProgress(): Map<String, PaperProgress> {
        val raw = prefs.getString("read_progress", null) ?: return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, PaperProgress>>() {}.type
            gson.fromJson(raw, type) ?: emptyMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveReadProgress(progress: Map<String, PaperProgress>) {
        prefs.edit().putString("read_progress", gson.toJson(progress)).apply()
    }

    fun loadWriteTransProgress(): Map<String, WriteTransProgress> {
        val raw = prefs.getString("write_trans_progress", null) ?: return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, WriteTransProgress>>() {}.type
            gson.fromJson(raw, type) ?: emptyMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveWriteTransProgress(progress: Map<String, WriteTransProgress>) {
        prefs.edit().putString("write_trans_progress", gson.toJson(progress)).apply()
    }

    fun getGroqApiKey(): String = prefs.getString("groq_api_key", "") ?: ""
    fun setGroqApiKey(key: String) = prefs.edit().putString("groq_api_key", key.trim()).apply()

    fun getGroqModel(): String {
        val m = prefs.getString("groq_model", "openai/gpt-oss-120b") ?: "openai/gpt-oss-120b"
        return m.trim().ifEmpty { "openai/gpt-oss-120b" }
    }

    fun setGroqModel(model: String) {
        val clean = model.trim().ifEmpty { "openai/gpt-oss-120b" }
        prefs.edit().putString("groq_model", clean).apply()
    }

    fun getAiBaseUrl(): String {
        val u = prefs.getString("ai_base_url", "https://api.groq.com/openai/v1") ?: "https://api.groq.com/openai/v1"
        return u.trim().ifEmpty { "https://api.groq.com/openai/v1" }
    }

    fun setAiBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/').removeSuffix("/chat/completions").trimEnd('/')
            .ifEmpty { "https://api.groq.com/openai/v1" }
        prefs.edit().putString("ai_base_url", clean).apply()
    }

    fun getThemeMode(): String = prefs.getString("theme_mode", "system") ?: "system"
    fun setThemeMode(mode: String) = prefs.edit().putString("theme_mode", mode).apply()

    fun getAccentId(): String {
        val saved = prefs.getString("accent_id", null)
        if (saved != null) return saved
        return when (prefs.getString("theme_id", null)) {
            "midnight_aurora", "sky_glacier" -> "cobalt"
            "cyber_amethyst" -> "violet"
            "forest_emerald", "matcha_cream" -> "emerald"
            "sakura_blush" -> "rose"
            else -> "crimson"
        }
    }

    fun setAccentId(id: String) = prefs.edit().putString("accent_id", findGoziAccent(id).id).apply()

    fun getDeck(): String = prefs.getString("deck", "all") ?: "all"
    fun setDeck(deck: String) = prefs.edit().putString("deck", deck).apply()

    fun getGroupIdx(deck: String): Int = prefs.getInt("group_idx_$deck", 0)
    fun setGroupIdx(deck: String, idx: Int) = prefs.edit().putInt("group_idx_$deck", idx).apply()

    fun getAutoSpeak(): Boolean = prefs.getBoolean("auto_speak", true)
    fun setAutoSpeak(on: Boolean) = prefs.edit().putBoolean("auto_speak", on).apply()

    fun getHapticEnabled(): Boolean = prefs.getBoolean("haptic_enabled", true)
    fun setHapticEnabled(on: Boolean) = prefs.edit().putBoolean("haptic_enabled", on).apply()

    fun getSoundEnabled(): Boolean = prefs.getBoolean("sound_enabled", true)
    fun setSoundEnabled(on: Boolean) = prefs.edit().putBoolean("sound_enabled", on).apply()

    fun getGlassEnabled(): Boolean = prefs.getBoolean("glass_enabled", true)
    fun setGlassEnabled(on: Boolean) = prefs.edit().putBoolean("glass_enabled", on).apply()

    fun getBgPreset(): String = prefs.getString("bg_preset", "aurora") ?: "aurora"
    fun setBgPreset(preset: String) = prefs.edit().putString("bg_preset", preset).apply()

    fun getBgBlur(): Float = prefs.getFloat("bg_blur", 16f).coerceIn(0f, 28f)
    fun setBgBlur(dp: Float) = prefs.edit().putFloat("bg_blur", dp.coerceIn(0f, 28f)).apply()

    fun getBgDim(): Float = prefs.getFloat("bg_dim", 0.34f).coerceIn(0.08f, 0.78f)
    fun setBgDim(alpha: Float) = prefs.edit().putFloat("bg_dim", alpha.coerceIn(0.08f, 0.78f)).apply()

    fun hasCustomBg(): Boolean = customBgFile.exists() && customBgFile.length() > 0L

    fun loadCustomBg(): Bitmap? {
        if (!hasCustomBg()) return null
        return try {
            BitmapFactory.decodeFile(customBgFile.absolutePath)
        } catch (_: Throwable) {
            null
        }
    }

    fun saveCustomBgFromUri(uri: Uri): Bitmap? {
        return try {
            val resolver = appCtx.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val maxDim = 1440
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            var bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                ?: return null

            val orientation = try {
                resolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            } catch (_: Throwable) {
                ExifInterface.ORIENTATION_NORMAL
            }

            val rotateDeg = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (rotateDeg != 0f) {
                val matrix = Matrix().apply { postRotate(rotateDeg) }
                val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
                if (rotated !== bmp) bmp.recycle()
                bmp = rotated
            }

            if (bmp.width > maxDim || bmp.height > maxDim) {
                val scale = maxDim.toFloat() / maxOf(bmp.width, bmp.height)
                val targetW = (bmp.width * scale).toInt().coerceAtLeast(1)
                val targetH = (bmp.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(bmp, targetW, targetH, true)
                if (scaled !== bmp) bmp.recycle()
                bmp = scaled
            }

            FileOutputStream(customBgFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    fun clearCustomBg() {
        try {
            if (customBgFile.exists()) customBgFile.delete()
        } catch (_: Throwable) {
        }
    }
}
