package com.goziwords.nativeapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

private val ENGLISH_WORD_RE = Regex("[A-Za-z]+(?:['’\\-][A-Za-z]+)*")
private val DIRECTIONS_PREFIX_RE = Regex("^Directions:\\s*", RegexOption.IGNORE_CASE)
private val MULTI_SPACE_RE = Regex("\\s+")

private fun countEnglishWords(text: String): Int {
    if (text.isBlank()) return 0
    return ENGLISH_WORD_RE.findAll(text).count()
}

private fun previewWritingTopic(prompt: String): String {
    val clean = prompt
        .replace(DIRECTIONS_PREFIX_RE, "")
        .replace(MULTI_SPACE_RE, " ")
        .trim()
    return clean.ifEmpty { "真题写作" }
}

private fun previewTranslationTopic(prompt: String): String {
    return prompt.replace(MULTI_SPACE_RE, " ").trim().ifEmpty { "真题汉译英" }
}

private fun createCameraTempUri(context: Context): Uri {
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    val file = File(dir, "wt_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

private suspend fun loadCompressedPhoto(context: Context, uri: Uri): Pair<Bitmap, String>? =
    withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            val maxDim = 1280
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            var bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                ?: return@withContext null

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

            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            val dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            bmp to dataUrl
        } catch (_: Throwable) {
            null
        }
    }

/* ==================== Tab 4: 写译真题列表 ==================== */
@Composable
fun WriteTransListScreen(
    papers: List<WriteTransPaper>,
    deck: String,
    progressMap: Map<String, WriteTransProgress>,
    hasGroqKey: Boolean,
    aiBaseUrl: String,
    groqModel: String,
    onOpenGroqConfig: () -> Unit,
    onOpenPaper: (WriteTransPaper, initialMode: String) -> Unit
) {
    val c = LocalGoziColors.current
    val haptics = LocalGoziHaptics.current
    val dockClearance = adaptiveDockClearance()
    val providerName = GroqGrader.providerShortName(aiBaseUrl)
    var filterMode by remember { mutableStateOf("all") } // "all" | "todo" | "graded"

    val grouped = remember(papers, deck, progressMap, filterMode) {
        val base = when (deck) {
            "4" -> papers.filter { it.level == 4 }
            "6" -> papers.filter { it.level == 6 }
            else -> papers
        }.filter { p ->
            val prog = progressMap[p.id]
            val hasGrade = prog?.writingGrade != null || prog?.translationGrade != null
            val hasWork = hasGrade || !prog?.writingDraft.isNullOrBlank() || !prog?.translationDraft.isNullOrBlank()
            when (filterMode) {
                "todo" -> !hasWork
                "graded" -> hasGrade
                else -> true
            }
        }.sortedWith(
            compareByDescending<WriteTransPaper> { it.year }
                .thenByDescending { it.session.toIntOrNull() ?: 0 }
                .thenBy { it.set }
                .thenBy { it.level }
        )
        base.groupBy { "${it.year}年${it.session.toIntOrNull() ?: it.session}月 · ${if (it.level == 4) "四级" else "六级"}" }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = dockClearance + 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "wt_scope_summary") {
            val scopeText = when (deck) {
                "4" -> "四级写译"
                "6" -> "六级写译"
                else -> "真题写译"
            }
            val totalFiltered = grouped.values.sumOf { it.size }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(scopeText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.textSecondary)
                        Text(
                            "共 $totalFiltered 套",
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = c.textTertiary
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (hasGroqKey) c.mintSoft else c.signalSoft)
                            .border(
                                1.dp,
                                if (hasGroqKey) c.mint.copy(alpha = 0.35f) else c.signal.copy(alpha = 0.35f),
                                RoundedCornerShape(999.dp)
                            )
                            .clickable {
                                haptics?.tap()
                                onOpenGroqConfig()
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (hasGroqKey) c.mint else c.signal)
                        )
                        Text(
                            text = if (hasGroqKey) "$providerName 已就绪" else "配置 AI 批改",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (hasGroqKey) c.mint else c.signal
                        )
                    }
                }

                // Compact Filter Strip
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("all" to "全部", "todo" to "未练", "graded" to "已批改").forEach { (k, label) ->
                        val active = filterMode == k
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (active) c.textPrimary else c.surface)
                                .border(1.dp, if (active) c.textPrimary else c.borderSubtle, RoundedCornerShape(999.dp))
                                .clickable {
                                    haptics?.tick()
                                    filterMode = k
                                }
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                label,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) c.bgBase else c.textSecondary
                            )
                        }
                    }
                    if (hasGroqKey) {
                        Spacer(Modifier.weight(1f))
                        Text(
                            groqModel.substringAfterLast('/'),
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = c.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (grouped.isEmpty()) {
            item(key = "wt_empty") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.borderSubtle),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("暂无匹配试卷", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                        Text("可切换筛选条件或点击顶部重置为「全部」", fontSize = 12.sp, color = c.textTertiary)
                    }
                }
            }
        } else {
            grouped.forEach { (header, list) ->
                item(key = "wt_hdr_$header") {
                    Text(
                        header,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textTertiary,
                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp, start = 2.dp)
                    )
                }
                items(list, key = { it.id }) { p ->
                    val prog = progressMap[p.id]
                    val isSix = p.level == 6
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("第 ${p.set} 套", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                                    Text(
                                        if (isSix) "CET-6" else "CET-4",
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSix) c.warning else c.signal,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(if (isSix) c.warningSoft else c.signalSoft)
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    "写译专项",
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = c.textTertiary
                                )
                            }

                            Spacer(Modifier.height(10.dp))

                            // Direct Writing Entry
                            WtTaskPreviewRow(
                                tag = "写作",
                                preview = previewWritingTopic(p.writingPrompt),
                                grade = prog?.writingGrade,
                                hasDraft = !prog?.writingDraft.isNullOrBlank(),
                                idleLabel = "去写 ›",
                                onClick = {
                                    haptics?.tap()
                                    onOpenPaper(p, "writing")
                                }
                            )

                            HorizontalDivider(
                                color = c.borderSubtle,
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )

                            // Direct Translation Entry
                            WtTaskPreviewRow(
                                tag = "翻译",
                                preview = previewTranslationTopic(p.translationPrompt),
                                grade = prog?.translationGrade,
                                hasDraft = !prog?.translationDraft.isNullOrBlank(),
                                idleLabel = "去译 ›",
                                onClick = {
                                    haptics?.tap()
                                    onOpenPaper(p, "translation")
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WtTaskPreviewRow(
    tag: String,
    preview: String,
    grade: AiGradeResult?,
    hasDraft: Boolean,
    idleLabel: String,
    onClick: () -> Unit
) {
    val c = LocalGoziColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            tag,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = c.textSecondary,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(c.bgRaised)
                .border(1.dp, c.borderSubtle, RoundedCornerShape(6.dp))
                .padding(horizontal = 7.dp, vertical = 3.dp)
        )
        Text(
            preview,
            fontSize = 12.5.sp,
            color = c.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        when {
            grade != null -> Text(
                "AI ${grade.score}/15",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = c.mint,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(c.mintSoft)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
            hasDraft -> Text(
                "草稿",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.warning,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(c.warningSoft)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
            else -> Text(
                idleLabel,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = c.textTertiary
            )
        }
    }
}

/* ==================== 写译练习 + AI 批改全屏页 ==================== */
@Composable
fun WriteTransPracticeScreen(
    paper: WriteTransPaper,
    initialMode: String,
    progress: WriteTransProgress,
    wordIndex: Map<String, WordItem>,
    repo: GoziRepository,
    hasGroqKey: Boolean,
    aiBaseUrl: String,
    groqApiKey: String,
    groqModel: String,
    onUpdateProgress: (WriteTransProgress) -> Unit,
    onOpenGroqConfig: () -> Unit,
    onBack: () -> Unit,
    onWordTap: (String) -> Unit,
    onSpeak: (String) -> Unit,
    onShowToast: (String) -> Unit
) {
    val c = LocalGoziColors.current
    val haptics = LocalGoziHaptics.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val providerName = GroqGrader.providerShortName(aiBaseUrl)

    var mode by remember(paper.id, initialMode) { mutableStateOf(initialMode) }
    var promptExpanded by remember(paper.id, mode) { mutableStateOf(true) }
    var showSample by remember(paper.id, mode) { mutableStateOf(false) }

    var attachedThumb by remember(paper.id, mode) { mutableStateOf<Bitmap?>(null) }
    var attachedDataUrl by remember(paper.id, mode) { mutableStateOf<String?>(null) }
    var processingPhoto by remember(paper.id, mode) { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    fun handlePickedUri(uri: Uri) {
        processingPhoto = true
        scope.launch {
            val loaded = loadCompressedPhoto(context, uri)
            processingPhoto = false
            if (loaded != null) {
                haptics?.success()
                attachedThumb = loaded.first
                attachedDataUrl = loaded.second
            } else {
                haptics?.softWarn()
                onShowToast("照片读取失败，请重试")
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (ok && uri != null) {
            handlePickedUri(uri)
        }
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            handlePickedUri(uri)
        }
    }

    var draftText by remember(paper.id, mode) {
        mutableStateOf(if (mode == "writing") progress.writingDraft else progress.translationDraft)
    }
    LaunchedEffect(progress, mode) {
        val synced = if (mode == "writing") progress.writingDraft else progress.translationDraft
        if (synced != draftText && draftText.isEmpty()) {
            draftText = synced
        }
    }

    // 30-Minute Real Exam Countdown Timer
    var timerRunning by remember(paper.id, mode) { mutableStateOf(false) }
    var remainingSec by remember(paper.id, mode) { mutableIntStateOf(30 * 60) }
    LaunchedEffect(timerRunning) {
        while (timerRunning && remainingSec > 0) {
            delay(1000L)
            remainingSec--
        }
        if (remainingSec == 0 && timerRunning) {
            timerRunning = false
            haptics?.softWarn()
            onShowToast("30 分钟真题计时已结束")
        }
    }

    var grading by remember(paper.id, mode) { mutableStateOf(false) }
    var gradeError by remember(paper.id, mode) { mutableStateOf<String?>(null) }
    var editorFocused by remember { mutableStateOf(false) }

    val isWriting = mode == "writing"
    val promptText = if (isWriting) paper.writingPrompt else paper.translationPrompt
    val sampleText = if (isWriting) paper.writingSample else paper.translationSample
    val currentGrade = if (isWriting) progress.writingGrade else progress.translationGrade

    val wordCount = remember(draftText) { countEnglishWords(draftText) }
    val minTarget = if (isWriting) (if (paper.level == 4) 120 else 150) else 50
    val maxTarget = if (isWriting) (if (paper.level == 4) 180 else 200) else 260
    val inTargetRange = wordCount in minTarget..maxTarget

    fun saveDraft(text: String) {
        draftText = text
        val updated = if (isWriting) {
            progress.copy(writingDraft = text)
        } else {
            progress.copy(translationDraft = text)
        }
        onUpdateProgress(updated)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GoziBackdropLayer(modifier = Modifier.fillMaxSize())
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
        ) {
        // Seamless Full-Screen Top Bar
        Surface(color = c.surface, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.windowInsetsPadding(
                    WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(c.surfaceHover)
                            .clickable {
                                haptics?.tap()
                                onBack()
                            }
                            .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        GoziIconChevronLeft(Modifier.size(14.dp), c.textSecondary)
                        Text("列表", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.textSecondary)
                    }

                    Text(
                        text = "${paper.year}.${paper.session} ${if (paper.level == 4) "四级" else "六级"} 第${paper.set}套",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val mm = remainingSec / 60
                        val ss = remainingSec % 60
                        val timeLow = remainingSec < 300
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    when {
                                        timeLow -> c.warningSoft
                                        timerRunning -> c.signalSoft
                                        else -> c.surfaceHover
                                    }
                                )
                                .clickable {
                                    haptics?.tick()
                                    timerRunning = !timerRunning
                                }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            timeLow -> c.warning
                                            timerRunning -> c.signal
                                            else -> c.textTertiary
                                        }
                                    )
                            )
                            Text(
                                String.format(Locale.US, "%02d:%02d", mm, ss),
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    timeLow -> c.warning
                                    timerRunning -> c.signal
                                    else -> c.textSecondary
                                }
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (hasGroqKey) c.bgRaised else c.signalSoft)
                                .border(
                                    1.dp,
                                    if (hasGroqKey) c.borderSubtle else c.signal.copy(alpha = 0.4f),
                                    RoundedCornerShape(999.dp)
                                )
                                .clickable {
                                    haptics?.tap()
                                    onOpenGroqConfig()
                                }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            GoziIconSparkle(
                                modifier = Modifier.size(12.dp),
                                tint = if (hasGroqKey) c.mint else c.signal
                            )
                            Text(
                                "AI",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (hasGroqKey) c.textPrimary else c.signal
                            )
                        }
                    }
                }

                // Sliding Writing / Translation Switcher
                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    GoziSlidingSegmentedControl(
                        options = listOf("writing" to "写作 Writing", "translation" to "翻译 Translation"),
                        selectedKey = mode,
                        onSelect = { mode = it },
                        compact = true,
                        pillRadius = 11.dp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        HorizontalDivider(color = c.borderSubtle, thickness = 0.5.dp)

        // Scrollable Practice Body (IME-safe)
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = adaptiveDockBottomPad() + 24.dp
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Exam Prompt Card (collapsible)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = c.surface,
                border = BorderStroke(1.dp, c.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isWriting) {
                                "写作真题 · 建议 ${if (paper.level == 4) "120–180" else "150–200"} 词"
                            } else {
                                "汉译英真题 · 建议用时 30 分钟"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textSecondary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (remainingSec < 30 * 60) {
                                WtChip("重置计时") {
                                    haptics?.tick()
                                    timerRunning = false
                                    remainingSec = 30 * 60
                                }
                            }
                            WtChip(if (promptExpanded) "收起" else "展开") {
                                haptics?.tick()
                                promptExpanded = !promptExpanded
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = promptExpanded,
                        enter = expandVertically(tween(180)) + fadeIn(tween(160)),
                        exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
                    ) {
                        Column(modifier = Modifier.padding(top = 10.dp)) {
                            if (isWriting) {
                                TappableEnglishText(
                                    text = promptText,
                                    fontSize = 14,
                                    lineHeight = 23,
                                    color = c.textPrimary,
                                    wordIndex = wordIndex,
                                    repo = repo,
                                    onWordTap = onWordTap
                                )
                                Text(
                                    "轻点题目中的英文生词可即时查词",
                                    fontSize = 11.sp,
                                    color = c.textTertiary,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            } else {
                                Text(
                                    text = promptText,
                                    fontSize = 15.sp,
                                    lineHeight = 24.sp,
                                    color = c.textPrimary
                                )
                            }
                        }
                    }
                }
            }

            // 2. Smart Draft Editor Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = c.surface,
                border = BorderStroke(1.dp, if (editorFocused) c.signal else c.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isWriting) "你的作文" else "你的英文译文",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textSecondary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.bgRaised)
                                    .border(1.dp, c.borderSubtle, RoundedCornerShape(8.dp))
                                    .clickable(enabled = !processingPhoto && !grading) {
                                        haptics?.tick()
                                        try {
                                            val uri = createCameraTempUri(context)
                                            pendingCameraUri = uri
                                            cameraLauncher.launch(uri)
                                        } catch (_: Throwable) {
                                            haptics?.softWarn()
                                            onShowToast("无法启动系统相机")
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                GoziIconCamera(Modifier.size(13.5.dp), c.textPrimary)
                                Text("拍照", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.bgRaised)
                                    .border(1.dp, c.borderSubtle, RoundedCornerShape(8.dp))
                                    .clickable(enabled = !processingPhoto && !grading) {
                                        haptics?.tick()
                                        try {
                                            galleryLauncher.launch("image/*")
                                        } catch (_: Throwable) {
                                            haptics?.softWarn()
                                            onShowToast("无法打开相册")
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                GoziIconImage(Modifier.size(13.5.dp), c.textPrimary)
                                Text("相册", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                            }
                        }
                    }

                    if (processingPhoto) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.bgRaised)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(
                                color = c.signal,
                                strokeWidth = 1.8.dp,
                                modifier = Modifier.size(14.dp)
                            )
                            Text("处理图片中…", fontSize = 12.sp, color = c.textSecondary)
                        }
                    }

                    if (attachedThumb != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.signalSoft)
                                .border(1.dp, c.signal.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                bitmap = attachedThumb!!.asImageBitmap(),
                                contentDescription = "手写照片",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "已附手写稿照片",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.textPrimary
                                )
                                Text(
                                    "批改时自动识图",
                                    fontSize = 11.sp,
                                    color = c.textSecondary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(c.surface)
                                    .clickable {
                                        haptics?.tick()
                                        attachedThumb = null
                                        attachedDataUrl = null
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                GoziIconClose(Modifier.size(11.dp), c.textSecondary)
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 164.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.bgRaised)
                            .border(1.dp, c.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        if (draftText.isEmpty()) {
                            Text(
                                text = if (isWriting) {
                                    "在此直接撰写英文作文（建议先列 3 段提纲再动笔，输入时点击计时器可模拟 30 分钟考场）…"
                                } else {
                                    "在此输入英文段落翻译（建议先拆出主干结构，注意专有名词与时态一致性）…"
                                },
                                fontSize = 14.sp,
                                lineHeight = 22.sp,
                                color = c.textTertiary
                            )
                        }
                        BasicTextField(
                            value = draftText,
                            onValueChange = { saveDraft(it) },
                            textStyle = TextStyle(
                                color = c.textPrimary,
                                fontSize = 14.5.sp,
                                lineHeight = 22.5.sp
                            ),
                            cursorBrush = SolidColor(c.signal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 140.dp)
                                .onFocusChanged { editorFocused = it.isFocused }
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "$wordCount 词",
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    wordCount == 0 -> c.textTertiary
                                    inTargetRange -> c.mint
                                    wordCount > maxTarget -> c.warning
                                    else -> c.textSecondary
                                }
                            )
                            Text(
                                text = "${draftText.length} 字符",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = c.textTertiary
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (draftText.isNotBlank()) {
                                WtChip("清空") {
                                    haptics?.tick()
                                    saveDraft("")
                                }
                            }
                            WtChip(
                                text = if (showSample) "收起范文" else "参考范文",
                                active = showSample,
                                activeBg = c.signalSoft,
                                activeFg = c.signal
                            ) {
                                haptics?.tick()
                                showSample = !showSample
                            }
                        }
                    }
                }
            }

            // 3. Primary AI Grading CTA
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (grading) c.surfaceHover else c.signal,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = !grading) {
                        haptics?.tap()
                        if (!hasGroqKey) {
                            onOpenGroqConfig()
                            return@clickable
                        }
                        val snapImageUrl = attachedDataUrl
                        if (wordCount < 10 && snapImageUrl == null) {
                            haptics?.softWarn()
                            onShowToast("请至少输入 10 个词，或上传图片")
                            return@clickable
                        }
                        grading = true
                        gradeError = null
                        val snapMode = mode
                        val snapDraft = draftText
                        scope.launch {
                            val res = GroqGrader.grade(
                                baseUrl = aiBaseUrl,
                                apiKey = groqApiKey,
                                model = groqModel,
                                level = paper.level,
                                mode = snapMode,
                                promptText = promptText,
                                referenceSample = sampleText,
                                userDraft = snapDraft,
                                imageBase64DataUrl = snapImageUrl
                            )
                            grading = false
                            res.onSuccess { result ->
                                haptics?.success()
                                val finalDraft = if (snapDraft.isBlank() && result.transcribed.isNotBlank()) {
                                    draftText = result.transcribed
                                    result.transcribed
                                } else {
                                    snapDraft
                                }
                                val updated = if (snapMode == "writing") {
                                    progress.copy(writingDraft = finalDraft, writingGrade = result)
                                } else {
                                    progress.copy(translationDraft = finalDraft, translationGrade = result)
                                }
                                onUpdateProgress(updated)
                            }.onFailure { err ->
                                haptics?.softWarn()
                                gradeError = err.message ?: "批改失败，请稍后重试"
                            }
                        }
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp, horizontal = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (grading) {
                        CircularProgressIndicator(
                            color = c.signal,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (attachedDataUrl != null) {
                                "正在识图批改…"
                            } else {
                                "正在批改…"
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textPrimary
                        )
                    } else {
                        GoziIconSparkle(Modifier.size(16.dp), c.onSignal)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                !hasGroqKey -> "配置 AI 批改"
                                currentGrade != null -> "重新批改"
                                else -> "AI 批改"
                            },
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.onSignal
                        )
                    }
                }
            }

            // Friendly Error Banner
            if (gradeError != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = c.dangerSoft,
                    border = BorderStroke(1.dp, c.danger.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            gradeError ?: "",
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            color = c.danger,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        WtChip("配置", active = true, activeBg = c.surface, activeFg = c.textPrimary) {
                            onOpenGroqConfig()
                        }
                    }
                }
            }

            // 4. Structured AI Grading Report Card
            if (currentGrade != null) {
                AiGradeReportCard(
                    grade = currentGrade,
                    wordIndex = wordIndex,
                    repo = repo,
                    onWordTap = onWordTap,
                    onSpeak = onSpeak
                )
            }

            // 5. Collapsible Official Reference Sample Card
            AnimatedVisibility(
                visible = showSample,
                enter = expandVertically(tween(180)) + fadeIn(tween(160)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.borderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (isWriting) "官方高分范文" else "官方参考译文",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.textPrimary
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(c.bgRaised)
                                    .border(1.dp, c.borderSubtle, RoundedCornerShape(999.dp))
                                    .clickable {
                                        haptics?.tick()
                                        onSpeak(sampleText)
                                    }
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                GoziIconSpeaker(Modifier.size(13.dp), c.textPrimary)
                                Text("朗读范文", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        TappableEnglishText(
                            text = sampleText,
                            fontSize = 14,
                            lineHeight = 24,
                            color = c.textPrimary,
                            wordIndex = wordIndex,
                            repo = repo,
                            onWordTap = onWordTap
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun AiGradeReportCard(
    grade: AiGradeResult,
    wordIndex: Map<String, WordItem>,
    repo: GoziRepository,
    onWordTap: (String) -> Unit,
    onSpeak: (String) -> Unit
) {
    val c = LocalGoziColors.current
    val haptics = LocalGoziHaptics.current
    val converted = String.format(Locale.US, "%.1f", grade.score * 7.1f)
    val scoreColor = when {
        grade.score >= 12 -> c.mint
        grade.score >= 8 -> c.warning
        else -> c.danger
    }
    val scoreBg = when {
        grade.score >= 12 -> c.mintSoft
        grade.score >= 8 -> c.warningSoft
        else -> c.dangerSoft
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.borderStrong),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Score Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "${grade.score}",
                        fontSize = 30.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = scoreColor
                    )
                    Text(
                        "/ 15",
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        color = c.textTertiary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    Text(
                        "折合 $converted/106.5",
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = c.textSecondary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        grade.band,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = scoreColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(scoreBg)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                    if (grade.model.isNotEmpty()) {
                        Text(
                            grade.model.substringAfterLast('/'),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = c.textTertiary,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }
            }

            if (grade.summary.isNotEmpty()) {
                Text(
                    grade.summary,
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp,
                    color = c.textPrimary
                )
            }

            if (grade.strengths.isNotEmpty()) {
                GradeBulletSection(title = "得分亮点", items = grade.strengths, dotColor = c.mint)
            }
            if (grade.issues.isNotEmpty()) {
                GradeBulletSection(title = "语法与表达修正", items = grade.issues, dotColor = c.danger)
            }
            if (grade.upgrades.isNotEmpty()) {
                GradeBulletSection(title = "高分替换升级", items = grade.upgrades, dotColor = c.signal)
            }

            if (grade.transcribed.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.bgRaised)
                        .border(1.dp, c.borderSubtle, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("AI 识图转写", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = c.textSecondary)
                    TappableEnglishText(
                        text = grade.transcribed,
                        fontSize = 13,
                        lineHeight = 20,
                        color = c.textPrimary,
                        wordIndex = wordIndex,
                        repo = repo,
                        onWordTap = onWordTap
                    )
                }
            }

            if (grade.polished.isNotEmpty()) {
                HorizontalDivider(color = c.borderSubtle, thickness = 0.5.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "AI 润色高分修改稿",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(c.bgRaised)
                            .border(1.dp, c.borderSubtle, RoundedCornerShape(999.dp))
                            .clickable {
                                haptics?.tick()
                                onSpeak(grade.polished)
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        GoziIconSpeaker(Modifier.size(13.dp), c.textPrimary)
                        Text("朗读", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                    }
                }
                TappableEnglishText(
                    text = grade.polished,
                    fontSize = 14,
                    lineHeight = 23,
                    color = c.textPrimary,
                    wordIndex = wordIndex,
                    repo = repo,
                    onWordTap = onWordTap
                )
            }
        }
    }
}

@Composable
private fun GradeBulletSection(
    title: String,
    items: List<String>,
    dotColor: Color
) {
    val c = LocalGoziColors.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textSecondary)
        items.forEach { item ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 7.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    item,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = c.textPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun WtChip(
    text: String,
    active: Boolean = false,
    activeBg: Color = LocalGoziColors.current.textPrimary,
    activeFg: Color = LocalGoziColors.current.bgBase,
    onClick: () -> Unit
) {
    val c = LocalGoziColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) activeBg else c.bgRaised)
            .border(1.dp, if (active) activeBg else c.borderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) activeFg else c.textSecondary
        )
    }
}

/* ==================== 通用 OpenAI 兼容 AI 配置弹窗 ==================== */
@Composable
fun GroqConfigOverlay(
    visible: Boolean,
    initialBaseUrl: String,
    initialKey: String,
    initialModel: String,
    onSave: (baseUrl: String, apiKey: String, model: String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalGoziColors.current
    val haptics = LocalGoziHaptics.current
    val scope = rememberCoroutineScope()

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150))
    ) {
        var baseUrlInput by remember(visible, initialBaseUrl) { mutableStateOf(initialBaseUrl) }
        var keyInput by remember(visible, initialKey) { mutableStateOf(initialKey) }
        var modelInput by remember(visible, initialModel) { mutableStateOf(initialModel) }
        var showKey by remember { mutableStateOf(false) }
        var fetchingModels by remember { mutableStateOf(false) }
        var liveModels by remember { mutableStateOf<List<String>>(emptyList()) }
        var statusMsg by remember { mutableStateOf<String?>(null) }
        var statusIsError by remember { mutableStateOf(false) }

        val activePreset = GroqGrader.matchPreset(baseUrlInput)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = c.surfaceElevated,
                border = if (c.isGlass) null else BorderStroke(1.dp, c.borderStrong),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .goziGlassRim(RoundedCornerShape(20.dp), elevated = true)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GoziIconSparkle(Modifier.size(17.dp), c.signal)
                            Text("AI 批改配置", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(c.surfaceHover)
                                .clickable {
                                    haptics?.tick()
                                    onDismiss()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            GoziIconClose(Modifier.size(14.dp), c.textSecondary)
                        }
                    }

                    // 1. Provider Presets
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("服务商", fontSize = 12.5.sp, color = c.textSecondary)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GroqGrader.PROVIDER_PRESETS.forEach { preset ->
                                val selected = activePreset?.id == preset.id
                                WtChip(
                                    text = preset.label,
                                    active = selected,
                                    activeBg = c.signalSoft,
                                    activeFg = c.signal
                                ) {
                                    haptics?.tick()
                                    baseUrlInput = preset.baseUrl
                                    modelInput = preset.defaultModel
                                    liveModels = emptyList()
                                    statusMsg = null
                                }
                            }
                            val isCustom = activePreset == null
                            WtChip(
                                text = "自定义",
                                active = isCustom,
                                activeBg = c.signalSoft,
                                activeFg = c.signal
                            ) {
                                haptics?.tick()
                                baseUrlInput = ""
                                liveModels = emptyList()
                                statusMsg = null
                            }
                        }
                    }

                    // 2. Base URL Input
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("接口地址", fontSize = 12.5.sp, color = c.textSecondary)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.bgRaised)
                                .border(1.dp, c.borderSubtle, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            if (baseUrlInput.isEmpty()) {
                                Text("https://.../v1", fontSize = 12.5.sp, color = c.textTertiary, fontFamily = FontFamily.Monospace)
                            }
                            BasicTextField(
                                value = baseUrlInput,
                                onValueChange = { baseUrlInput = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = c.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontFamily = FontFamily.Monospace
                                ),
                                cursorBrush = SolidColor(c.signal),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // 3. API Key Input
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("API Key", fontSize = 12.5.sp, color = c.textSecondary)
                            Text(
                                if (showKey) "隐藏" else "显示",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.signal,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        haptics?.tick()
                                        showKey = !showKey
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.bgRaised)
                                .border(1.dp, c.borderSubtle, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            if (keyInput.isEmpty()) {
                                Text(
                                    activePreset?.keyHint ?: "输入 API Key",
                                    fontSize = 12.5.sp,
                                    color = c.textTertiary
                                )
                            }
                            BasicTextField(
                                value = keyInput,
                                onValueChange = { keyInput = it },
                                singleLine = true,
                                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                                textStyle = TextStyle(
                                    color = c.textPrimary,
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace
                                ),
                                cursorBrush = SolidColor(c.signal),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    HorizontalDivider(color = c.borderSubtle, thickness = 0.5.dp)

                    // 4. Model Selector
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("模型", fontSize = 12.5.sp, color = c.textSecondary)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.bgRaised)
                                    .border(1.dp, c.borderSubtle, RoundedCornerShape(8.dp))
                                    .clickable(enabled = !fetchingModels) {
                                        haptics?.tick()
                                        fetchingModels = true
                                        statusMsg = null
                                        scope.launch {
                                            val res = GroqGrader.fetchAvailableModels(baseUrlInput, keyInput)
                                            fetchingModels = false
                                            res.onSuccess { list ->
                                                liveModels = list
                                                statusIsError = false
                                                statusMsg = "已获取 ${list.size} 个模型"
                                                if (!list.contains(modelInput.trim()) && list.isNotEmpty()) {
                                                    modelInput = list.first()
                                                }
                                            }.onFailure { err ->
                                                statusIsError = true
                                                statusMsg = err.message ?: "获取失败"
                                            }
                                        }
                                    }
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (fetchingModels) {
                                    CircularProgressIndicator(
                                        color = c.signal,
                                        strokeWidth = 1.5.dp,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                                Text(
                                    if (fetchingModels) "获取中…" else "获取模型",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.textPrimary
                                )
                            }
                        }

                        // Active Provider Preset Models
                        val presetModels = activePreset?.models ?: GroqGrader.PROVIDER_PRESETS.first().models
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            presetModels.forEach { (id, label) ->
                                val active = modelInput.trim() == id
                                WtChip(
                                    text = label,
                                    active = active,
                                    activeBg = c.signalSoft,
                                    activeFg = c.signal
                                ) {
                                    haptics?.tick()
                                    modelInput = id
                                }
                            }
                        }

                        // Live Fetched Models if available
                        if (liveModels.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                liveModels.forEach { id ->
                                    val active = modelInput.trim() == id
                                    WtChip(
                                        text = id,
                                        active = active,
                                        activeBg = c.mintSoft,
                                        activeFg = c.mint
                                    ) {
                                        haptics?.tick()
                                        modelInput = id
                                    }
                                }
                            }
                        }

                        // Custom Model ID Input
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.bgRaised)
                                .border(1.dp, c.borderSubtle, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            BasicTextField(
                                value = modelInput,
                                onValueChange = { modelInput = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = c.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontFamily = FontFamily.Monospace
                                ),
                                cursorBrush = SolidColor(c.signal),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (statusMsg != null) {
                            Text(
                                statusMsg ?: "",
                                fontSize = 11.5.sp,
                                color = if (statusIsError) c.danger else c.mint
                            )
                        }
                    }

                    // Save Button
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.signal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptics?.success()
                                val normBase = GroqGrader.normalizeBaseUrl(baseUrlInput)
                                val fallbackModel = GroqGrader.matchPreset(normBase)?.defaultModel ?: "openai/gpt-oss-120b"
                                onSave(normBase, keyInput.trim(), modelInput.trim().ifEmpty { fallbackModel })
                            }
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("保存配置", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.onSignal)
                        }
                    }
                }
            }
        }
    }
}
