package com.goziwords.nativeapp

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * 原生 120Hz 点词查释义组件：
 * 利用 TextLayoutResult.getOffsetForPosition(offset) 直接按点击坐标反查英文单词，
 * 不需要创建上千个子 View / Span，天然零卡顿！
 */
private fun AnnotatedString.Builder.appendWithHighlight(
    segment: String,
    highlightWord: String?,
    wordIndex: Map<String, WordItem>,
    repo: GoziRepository?,
    highlightBg: Color,
    highlightFg: Color
) {
    val baseOffset = this.length
    append(segment)
    if (highlightWord.isNullOrBlank() || repo == null || wordIndex.isEmpty()) return
    scanAsciiTokens(segment) { start, end, token ->
        if (tokenMatchesBaseWord(token, highlightWord, wordIndex, repo)) {
            addStyle(
                style = SpanStyle(
                    background = highlightBg,
                    color = highlightFg,
                    fontWeight = FontWeight.Bold
                ),
                start = baseOffset + start,
                end = baseOffset + end
            )
        }
    }
}

@Composable
fun TappableEnglishText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: Int = 16,
    lineHeight: Int = 29,
    color: Color = LocalGoziColors.current.textPrimary,
    fontWeight: FontWeight = FontWeight.Normal,
    highlightWord: String? = null,
    wordIndex: Map<String, WordItem> = emptyMap(),
    repo: GoziRepository? = null,
    onWordTap: (String) -> Unit
) {
    val c = LocalGoziColors.current
    val haptics = LocalGoziHaptics.current
    val styledText = remember(text, highlightWord, wordIndex, c.signal, c.signalSoft) {
        buildAnnotatedString {
            appendWithHighlight(
                segment = text,
                highlightWord = highlightWord,
                wordIndex = wordIndex,
                repo = repo,
                highlightBg = c.signalSoft,
                highlightFg = c.signal
            )
        }
    }
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = styledText,
        color = color,
        fontSize = fontSize.sp,
        lineHeight = lineHeight.sp,
        fontWeight = fontWeight,
        onTextLayout = { layoutResult = it },
        modifier = modifier.pointerInput(text) {
            detectTapGestures { pos ->
                val res = layoutResult ?: return@detectTapGestures
                val idx = res.getOffsetForPosition(pos).coerceIn(0, (text.length - 1).coerceAtLeast(0))
                val word = extractWordAt(text, idx)
                if (word.isNotEmpty()) {
                    haptics?.tick()
                    onWordTap(word)
                }
            }
        }
    )
}

private fun extractWordAt(text: String, index: Int): String {
    if (text.isEmpty() || index !in text.indices) return ""
    fun isWordChar(ch: Char) = ch.isLetter() || ch == '\'' || ch == '-'
    if (!isWordChar(text[index])) return ""
    var l = index
    var r = index
    while (l > 0 && isWordChar(text[l - 1])) l--
    while (r < text.length - 1 && isWordChar(text[r + 1])) r++
    return text.substring(l, r + 1).trim('\'', '-')
}

@Composable
fun ReadingListScreen(
    papers: List<ReadingPaper>,
    deck: String,
    progressMap: Map<String, PaperProgress>,
    coreWordCounts: Map<String, Int> = emptyMap(),
    onStudyPaperWords: (ReadingPaper) -> Unit = {},
    onOpenPaper: (ReadingPaper) -> Unit
) {
    val c = LocalGoziColors.current
    val haptics = LocalGoziHaptics.current
    val dockClearance = adaptiveDockClearance()
    val grouped = remember(papers, deck) {
        val filtered = when (deck) {
            "4" -> papers.filter { it.level == 4 }
            "6" -> papers.filter { it.level == 6 }
            else -> papers
        }.sortedWith(
            compareByDescending<ReadingPaper> { it.year }
                .thenByDescending { it.session.toIntOrNull() ?: 0 }
                .thenBy { it.set }
                .thenBy { it.level }
        )
        filtered.groupBy { "${it.year}年${it.session.toIntOrNull() ?: it.session}月 · ${if (it.level == 4) "四级" else "六级"}" }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = dockClearance + 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "reading_scope_summary") {
            val scopeText = when (deck) {
                "4" -> "四级真题"
                "6" -> "六级真题"
                else -> "全部真题"
            }
            val totalFiltered = grouped.values.sumOf { it.size }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(scopeText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.textSecondary)
                Text(
                    "共 $totalFiltered 套",
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    color = c.textTertiary
                )
            }
        }

        grouped.forEach { (header, list) ->
            item(key = "hdr_$header") {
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
                val done = (prog?.cloze?.size ?: 0) + (prog?.match?.size ?: 0) + (prog?.mcq?.size ?: 0)
                val matchTitle = p.sections.firstOrNull { it.type == "matching" }?.passageTitle
                val isSix = p.level == 6
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.borderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            haptics?.tap()
                            onOpenPaper(p)
                        }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp)) {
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val coreCount = coreWordCounts[p.id] ?: 0
                                if (coreCount > 0) {
                                    Text(
                                        "刷核心词 $coreCount",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.textPrimary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c.bgRaised)
                                            .border(1.dp, c.borderSubtle, RoundedCornerShape(8.dp))
                                            .clickable {
                                                haptics?.tap()
                                                onStudyPaperWords(p)
                                            }
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                if (done > 0) {
                                    Text(
                                        "已练 $done/30",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.mint,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(c.mintSoft)
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            matchTitle ?: "选词填空 · 长篇匹配 · 仔细阅读",
                            fontSize = 12.5.sp,
                            color = c.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (done > 0) {
                            Spacer(Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(c.borderSubtle)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth((done / 30f).coerceIn(0.04f, 1f))
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(c.signal)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReadingPaperScreen(
    paper: ReadingPaper,
    progress: PaperProgress,
    initialJump: ReadingJumpTarget? = null,
    wordIndex: Map<String, WordItem> = emptyMap(),
    repo: GoziRepository? = null,
    coreWordCount: Int = 0,
    onStudyCoreWords: () -> Unit = {},
    onUpdateProgress: (PaperProgress) -> Unit,
    onBack: () -> Unit,
    onWordTap: (String) -> Unit
) {
    val c = LocalGoziColors.current
    val haptics = LocalGoziHaptics.current
    var activeSecType by remember(paper.id, initialJump) {
        mutableStateOf(initialJump?.sectionType ?: paper.sections.firstOrNull()?.type ?: "cloze")
    }
    val activeSec = paper.sections.firstOrNull { it.type == activeSecType } ?: paper.sections.firstOrNull()

    Box(modifier = Modifier.fillMaxSize()) {
        GoziBackdropLayer(modifier = Modifier.fillMaxSize())
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
        ) {
        // Seamless Full-Screen Top Bar (extends behind transparent status bar & punch-hole)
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
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (coreWordCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(c.signalSoft)
                                    .border(1.dp, c.signal.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                                    .clickable {
                                        haptics?.tap()
                                        onStudyCoreWords()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("核心词", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.signal)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(c.surfaceHover)
                                .clickable {
                                    haptics?.tap()
                                    val next = when (activeSecType) {
                                        "cloze" -> progress.copy(cloze = emptyMap(), clozeChecked = false)
                                        "matching" -> progress.copy(match = emptyMap())
                                        else -> progress.copy(mcq = emptyMap(), elim = emptySet())
                                    }
                                    onUpdateProgress(next)
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("重做", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.textSecondary)
                        }
                    }
                }

                // Sliding Section Switcher Pill Tabs
                val labels = mapOf("cloze" to "选词", "matching" to "匹配", "mcq" to "精读")
                val secOptions = paper.sections.map { sec ->
                    val secDone = when (sec.type) {
                        "cloze" -> progress.cloze.size
                        "matching" -> progress.match.size
                        else -> progress.mcq.size
                    }
                    val secTotal = when (sec.type) {
                        "cloze" -> sec.answers?.size ?: 10
                        "matching" -> sec.questions?.size ?: 10
                        else -> sec.passages?.sumOf { it.questions.size } ?: 10
                    }
                    sec.type to "${labels[sec.type] ?: sec.type} $secDone/$secTotal"
                }
                GoziSlidingSegmentedControl(
                    options = secOptions,
                    selectedKey = activeSecType,
                    onSelect = { activeSecType = it },
                    compact = true,
                    showBorder = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
                HorizontalDivider(color = c.borderSubtle, thickness = 0.5.dp)
            }
        }

        // Section Content
        val jumpHighlight = initialJump?.takeIf { it.paper.id == paper.id && it.sectionType == activeSec?.type }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(
                targetState = activeSec?.type,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(130)) },
                label = "readingSection"
            ) { targetSecType ->
                val secObj = paper.sections.firstOrNull { it.type == targetSecType }
                when (secObj?.type) {
                    "cloze" -> ClozeNativeView(
                        sec = secObj,
                        progress = progress,
                        highlightWord = jumpHighlight?.highlightWordBase,
                        wordIndex = wordIndex,
                        repo = repo,
                        onUpdateProgress = onUpdateProgress,
                        onWordTap = onWordTap
                    )
                    "matching" -> MatchingNativeView(
                        sec = secObj,
                        progress = progress,
                        initialParagraphKey = jumpHighlight?.paragraphKey,
                        highlightWord = jumpHighlight?.highlightWordBase,
                        wordIndex = wordIndex,
                        repo = repo,
                        onUpdateProgress = onUpdateProgress,
                        onWordTap = onWordTap
                    )
                    "mcq" -> McqNativeView(
                        sec = secObj,
                        progress = progress,
                        initialPassageIndex = jumpHighlight?.passageIndex ?: 0,
                        highlightWord = jumpHighlight?.highlightWordBase,
                        wordIndex = wordIndex,
                        repo = repo,
                        onUpdateProgress = onUpdateProgress,
                        onWordTap = onWordTap
                    )
                }
            }
        }
        }
    }
}

/* ==================== Section A: 选词填空（InlineTextContent 原生行内空格） ==================== */
@Composable
private fun ClozeNativeView(
    sec: ReadingSection,
    progress: PaperProgress,
    highlightWord: String? = null,
    wordIndex: Map<String, WordItem> = emptyMap(),
    repo: GoziRepository? = null,
    onUpdateProgress: (PaperProgress) -> Unit,
    onWordTap: (String) -> Unit
) {
    val c = LocalGoziColors.current
    val haptics = LocalGoziHaptics.current
    val answers = sec.answers ?: emptyMap()
    val bank = sec.wordBank ?: emptyList()
    val blankNums = remember(answers) { answers.keys.mapNotNull { it.toIntOrNull() }.sorted() }
    val keyToWord = remember(bank) { bank.associate { it.key to it.word } }

    var activeBlank by remember(sec) { mutableIntStateOf(blankNums.firstOrNull() ?: 26) }
    var drawerOpen by remember { mutableStateOf(true) }
    val scrollState = rememberScrollState()

    val usedByKey = remember(progress.cloze) {
        progress.cloze.entries.associate { (n, k) -> k to n }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Reading Passage with Inline Blank Chips
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text("点词查义 · 点空选词", fontSize = 11.5.sp, color = c.textTertiary)
            Spacer(Modifier.height(10.dp))

            val paras = remember(sec.passage) { (sec.passage ?: "").split(Regex("\\n+")).filter { it.isNotBlank() } }
            val blankRegex = remember { Regex("\\{\\{(\\d+)\\}\\}") }

            paras.forEach { para ->
                val inlineContent = HashMap<String, InlineTextContent>()
                val annotated: AnnotatedString = buildAnnotatedString {
                    var last = 0
                    for (m in blankRegex.findAll(para)) {
                        if (m.range.first > last) {
                            appendWithHighlight(
                                segment = para.substring(last, m.range.first),
                                highlightWord = highlightWord,
                                wordIndex = wordIndex,
                                repo = repo,
                                highlightBg = c.signalSoft,
                                highlightFg = c.signal
                            )
                        }
                        val n = m.groupValues[1].toIntOrNull() ?: 0
                        val id = "blank_$n"
                        appendInlineContent(id, "[$n]")

                        val chosenKey = progress.cloze[n]
                        val chosenWord = chosenKey?.let { keyToWord[it] }
                        val rightKey = answers[n.toString()]
                        val rightWord = rightKey?.let { keyToWord[it] } ?: ""

                        val label = when {
                            progress.clozeChecked && chosenKey == rightKey -> "$n ${chosenWord ?: ""}"
                            progress.clozeChecked -> "$n ${if (chosenWord != null) "$chosenWord→" else ""}$rightWord"
                            chosenWord != null -> "$n $chosenWord"
                            else -> "$n"
                        }
                        val widthSp = (label.length * 8.5f + 20f).coerceAtLeast(38f)

                        inlineContent[id] = InlineTextContent(
                            Placeholder(
                                width = widthSp.sp,
                                height = 24.sp,
                                placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                            )
                        ) {
                            val isCur = activeBlank == n && !progress.clozeChecked
                            val bg = when {
                                progress.clozeChecked && chosenKey == rightKey -> c.mintSoft
                                progress.clozeChecked -> c.dangerSoft
                                isCur -> c.signalSoft
                                chosenKey != null -> c.warningSoft
                                else -> c.surfaceHover
                            }
                            val fg = when {
                                progress.clozeChecked && chosenKey == rightKey -> c.mint
                                progress.clozeChecked -> c.danger
                                isCur -> c.signal
                                chosenKey != null -> c.textPrimary
                                else -> c.textSecondary
                            }
                            val borderCol = when {
                                progress.clozeChecked && chosenKey == rightKey -> c.mint
                                progress.clozeChecked -> c.danger
                                isCur -> c.signal
                                else -> c.borderStrong
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 2.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(bg)
                                    .border(1.dp, borderCol, RoundedCornerShape(6.dp))
                                    .clickable {
                                        activeBlank = n
                                        drawerOpen = true
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = fg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        last = m.range.last + 1
                    }
                    if (last < para.length) {
                        appendWithHighlight(
                            segment = para.substring(last),
                            highlightWord = highlightWord,
                            wordIndex = wordIndex,
                            repo = repo,
                            highlightBg = c.signalSoft,
                            highlightFg = c.signal
                        )
                    }
                }

                var layoutRes by remember { mutableStateOf<TextLayoutResult?>(null) }
                Text(
                    text = annotated,
                    inlineContent = inlineContent,
                    color = c.textPrimary,
                    fontSize = 16.sp,
                    lineHeight = 30.sp,
                    onTextLayout = { layoutRes = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                        .pointerInput(annotated.text) {
                            detectTapGestures { pos ->
                                val res = layoutRes ?: return@detectTapGestures
                                val idx = res.getOffsetForPosition(pos).coerceIn(0, (annotated.text.length - 1).coerceAtLeast(0))
                                val w = extractWordAt(annotated.text, idx)
                                if (w.isNotEmpty()) onWordTap(w)
                            }
                        }
                )
            }
        }

        // Floating Bottom Word Bank Drawer
        val bottomSafe = adaptiveDockBottomPad()
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.borderStrong),
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = bottomSafe + 4.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("#$activeBlank", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.signal)
                        if (progress.cloze.containsKey(activeBlank) && !progress.clozeChecked) {
                            SmallChip("清空") {
                                haptics?.tick()
                                onUpdateProgress(progress.copy(cloze = progress.cloze - activeBlank))
                            }
                        }
                        SmallChip(
                            text = if (progress.clozeChecked) "隐藏答案" else "核对",
                            active = progress.clozeChecked,
                            activeBg = c.mint,
                            activeFg = c.onMint
                        ) {
                            haptics?.success()
                            onUpdateProgress(progress.copy(clozeChecked = !progress.clozeChecked))
                        }
                        if (progress.clozeChecked) {
                            val okCount = blankNums.count { progress.cloze[it] == answers[it.toString()] }
                            Text("$okCount/${blankNums.size}", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.mint)
                        }
                    }
                    SmallChip(if (drawerOpen) "收起" else "展开词库") {
                        haptics?.tick()
                        drawerOpen = !drawerOpen
                    }
                }

                AnimatedVisibility(visible = drawerOpen) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 185.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        bank.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowItems.forEach { item ->
                                    val usedN = usedByKey[item.key]
                                    val isCur = usedN == activeBlank
                                    val isJumpMatch = !highlightWord.isNullOrBlank() && repo != null &&
                                        tokenMatchesBaseWord(item.word, highlightWord, wordIndex, repo)
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isCur || isJumpMatch) c.signalSoft else c.bgRaised,
                                        border = BorderStroke(1.dp, if (isCur || isJumpMatch) c.signal else c.borderSubtle),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(enabled = !progress.clozeChecked) {
                                                haptics?.tick()
                                                val mutable = progress.cloze.toMutableMap()
                                                // 唯一使用：清掉之前占用此词的空
                                                mutable.entries.removeAll { it.value == item.key && it.key != activeBlank }
                                                mutable[activeBlank] = item.key
                                                onUpdateProgress(progress.copy(cloze = mutable))
                                                // 只向后顺延，绝不跳回 26！
                                                val curIdx = blankNums.indexOf(activeBlank)
                                                for (i in (curIdx + 1) until blankNums.size) {
                                                    if (!mutable.containsKey(blankNums[i])) {
                                                        activeBlank = blankNums[i]
                                                        break
                                                    }
                                                }
                                            }
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(item.key, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = if (isCur) c.signal else c.textTertiary)
                                                if (usedN != null) {
                                                    Text("#$usedN", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = c.textTertiary)
                                                }
                                            }
                                            Text(
                                                item.word,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (usedN != null && !isCur) c.textTertiary else c.textPrimary,
                                                textDecoration = if (usedN != null && !isCur) TextDecoration.LineThrough else TextDecoration.None,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ==================== Section B: 长篇匹配（LazyColumn 120Hz + 绑当前段） ==================== */
@Composable
private fun MatchingNativeView(
    sec: ReadingSection,
    progress: PaperProgress,
    initialParagraphKey: String? = null,
    highlightWord: String? = null,
    wordIndex: Map<String, WordItem> = emptyMap(),
    repo: GoziRepository? = null,
    onUpdateProgress: (PaperProgress) -> Unit,
    onWordTap: (String) -> Unit
) {
    val c = LocalGoziColors.current
    val haptics = LocalGoziHaptics.current
    val paragraphs = sec.paragraphs ?: emptyList()
    val questions = sec.questions ?: emptyList()
    if (paragraphs.isEmpty() || questions.isEmpty()) return

    var matchIdx by remember(sec) { mutableIntStateOf(0) }
    val curQ = questions[matchIdx.coerceIn(0, questions.lastIndex)]
    val chosen = progress.match[curQ.n]
    val isRight = chosen != null && chosen == curQ.answer

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val hasTitle = !sec.passageTitle.isNullOrBlank()

    LaunchedEffect(sec, initialParagraphKey, highlightWord) {
        if (!initialParagraphKey.isNullOrBlank()) {
            val targetIdx = paragraphs.indexOfFirst { it.key == initialParagraphKey }
            if (targetIdx >= 0) {
                listState.scrollToItem(targetIdx + if (hasTitle) 1 else 0)
            }
        }
    }
    val visibleParaKey by remember(paragraphs, hasTitle) {
        derivedStateOf {
            val rawIdx = listState.firstVisibleItemIndex - if (hasTitle) 1 else 0
            paragraphs.getOrNull(rawIdx.coerceIn(0, paragraphs.lastIndex))?.key ?: paragraphs.first().key
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Quick Jump A..R Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.surface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            paragraphs.forEachIndexed { idx, para ->
                val vis = visibleParaKey == para.key
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (vis) c.signal else Color.Transparent)
                        .clickable {
                            haptics?.tick()
                            scope.launch { listState.animateScrollToItem(idx + if (hasTitle) 1 else 0) }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        para.key,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = if (vis) c.onSignal else c.textSecondary
                    )
                }
            }
        }
        HorizontalDivider(color = c.borderSubtle, thickness = 0.5.dp)

        // Paragraphs List
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (hasTitle) {
                item(key = "match_title") {
                    TappableEnglishText(
                        text = sec.passageTitle ?: "",
                        fontSize = 17,
                        lineHeight = 25,
                        fontWeight = FontWeight.Bold,
                        highlightWord = highlightWord,
                        wordIndex = wordIndex,
                        repo = repo,
                        onWordTap = onWordTap
                    )
                }
            }
            itemsIndexed(paragraphs, key = { _, p -> p.key }) { _, para ->
                val isAns = chosen != null && curQ.answer == para.key
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isAns) c.mintSoft else Color.Transparent)
                        .padding(if (isAns) 8.dp else 0.dp)
                ) {
                    Text(para.key + ".", fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = c.signal)
                    TappableEnglishText(
                        text = para.text,
                        fontSize = 15,
                        lineHeight = 27,
                        highlightWord = highlightWord,
                        wordIndex = wordIndex,
                        repo = repo,
                        onWordTap = onWordTap
                    )
                }
            }
        }

        // Floating Bottom Statement Card
        val bottomSafe = adaptiveDockBottomPad()
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.borderStrong),
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = bottomSafe + 4.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Q${curQ.n}  (${matchIdx + 1}/${questions.size})",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = c.signal
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (chosen == null) {
                            SmallChip("绑当前 $visibleParaKey 段") {
                                if (visibleParaKey == curQ.answer) haptics?.success() else haptics?.softWarn()
                                onUpdateProgress(progress.copy(match = progress.match + (curQ.n to visibleParaKey)))
                            }
                        } else {
                            SmallChip("定位 ${curQ.answer} 段", active = true, activeBg = c.mint, activeFg = c.onMint) {
                                haptics?.tick()
                                val targetIdx = paragraphs.indexOfFirst { it.key == curQ.answer }
                                if (targetIdx >= 0) {
                                    scope.launch { listState.animateScrollToItem(targetIdx + if (hasTitle) 1 else 0) }
                                }
                            }
                        }
                        SmallChip("‹") {
                            haptics?.tick()
                            matchIdx = (matchIdx - 1 + questions.size) % questions.size
                        }
                        SmallChip("›") {
                            haptics?.tick()
                            matchIdx = (matchIdx + 1) % questions.size
                        }
                    }
                }

                TappableEnglishText(text = curQ.text, fontSize = 13, lineHeight = 20, onWordTap = onWordTap)

                // Wrap-safe paragraph pills (handles 10 to 18 paragraphs cleanly)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    paragraphs.forEach { para ->
                        val bg = when {
                            chosen != null && para.key == curQ.answer -> c.mint
                            chosen != null && para.key == chosen -> c.danger
                            else -> c.surfaceHover
                        }
                        val fg = when {
                            chosen != null && para.key == curQ.answer -> c.onMint
                            chosen != null && para.key == chosen -> c.onDanger
                            else -> c.textSecondary
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(bg)
                                .clickable {
                                    if (para.key == curQ.answer) haptics?.success() else haptics?.softWarn()
                                    onUpdateProgress(progress.copy(match = progress.match + (curQ.n to para.key)))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(para.key, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = fg)
                        }
                    }
                }

                if (chosen != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isRight) c.mintSoft else c.dangerSoft)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isRight) "答对了 ✓（${curQ.answer} 段）" else "正确答案：${curQ.answer} 段（你选了 $chosen）",
                            fontSize = 12.sp,
                            color = if (isRight) c.mint else c.danger
                        )
                        Text(
                            "下一题 ›",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isRight) c.mint else c.danger,
                            modifier = Modifier.clickable {
                                haptics?.tick()
                                matchIdx = (matchIdx + 1) % questions.size
                            }
                        )
                    }
                }
            }
        }
    }
}

/* ==================== Section C: 仔细阅读（丝滑拖拽分屏 + 选项划除） ==================== */
@Composable
private fun McqNativeView(
    sec: ReadingSection,
    progress: PaperProgress,
    initialPassageIndex: Int = 0,
    highlightWord: String? = null,
    wordIndex: Map<String, WordItem> = emptyMap(),
    repo: GoziRepository? = null,
    onUpdateProgress: (PaperProgress) -> Unit,
    onWordTap: (String) -> Unit
) {
    val c = LocalGoziColors.current
    val haptics = LocalGoziHaptics.current
    val passages = sec.passages ?: emptyList()
    if (passages.isEmpty()) return

    var psgIdx by remember(sec, initialPassageIndex) {
        mutableIntStateOf(initialPassageIndex.coerceIn(0, passages.lastIndex))
    }
    var qIdx by remember(sec) { mutableIntStateOf(0) }
    var splitFraction by remember { mutableFloatStateOf(0.48f) }
    var totalHeightPx by remember { mutableFloatStateOf(1f) }

    val psg = passages[psgIdx.coerceIn(0, passages.lastIndex)]
    val curQ = psg.questions.getOrNull(qIdx.coerceIn(0, (psg.questions.size - 1).coerceAtLeast(0))) ?: return
    val chosen = progress.mcq[curQ.n]
    val isRight = chosen != null && chosen == curQ.answer

    Column(modifier = Modifier.fillMaxSize()) {
        // Passage + Question Number Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.surface)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                passages.indices.forEach { idx ->
                    val on = idx == psgIdx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (on) c.textPrimary else Color.Transparent)
                            .clickable {
                                haptics?.tick()
                                psgIdx = idx
                                qIdx = 0
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Passage ${idx + 1}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (on) c.bgBase else c.textSecondary)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                psg.questions.forEachIndexed { qi, qq ->
                    val ans = progress.mcq[qq.n]
                    val bg = when {
                        ans == qq.answer -> c.mintSoft
                        ans != null -> c.dangerSoft
                        else -> c.surfaceHover
                    }
                    val fg = when {
                        ans == qq.answer -> c.mint
                        ans != null -> c.danger
                        qi == qIdx -> c.textPrimary
                        else -> c.textSecondary
                    }
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(bg)
                            .then(if (qi == qIdx) Modifier.border(1.5.dp, c.textPrimary, RoundedCornerShape(7.dp)) else Modifier)
                            .clickable {
                                haptics?.tick()
                                qIdx = qi
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${qq.n}", fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = fg)
                    }
                }
            }
        }
        HorizontalDivider(color = c.borderSubtle, thickness = 0.5.dp)

        // Split Pane
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { if (it.height > 0) totalHeightPx = it.height.toFloat() }
        ) {
            // Top Passage
            val topScroll = rememberScrollState()
            LaunchedEffect(psgIdx) { topScroll.scrollTo(0) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(splitFraction)
                    .verticalScroll(topScroll)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val paras = remember(psg.passage) { psg.passage.split(Regex("\\n+")).filter { it.isNotBlank() } }
                paras.forEachIndexed { pi, pText ->
                    TappableEnglishText(
                        text = "${pi + 1}. $pText",
                        fontSize = 15,
                        lineHeight = 27,
                        highlightWord = highlightWord,
                        wordIndex = wordIndex,
                        repo = repo,
                        onWordTap = onWordTap
                    )
                }
            }

            // Draggable Handle
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
                    .background(c.bgRaised)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { _, dragAmount ->
                            splitFraction = (splitFraction + dragAmount / totalHeightPx).coerceIn(0.22f, 0.76f)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(c.borderStrong)
                )
            }

            // Bottom Question Card
            val bottomSafe = adaptiveDockBottomPad()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f - splitFraction)
                    .background(c.surface)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = bottomSafe + 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TappableEnglishText(
                    text = "${curQ.n}. ${curQ.text}",
                    fontSize = 14,
                    lineHeight = 21,
                    fontWeight = FontWeight.SemiBold,
                    highlightWord = highlightWord,
                    wordIndex = wordIndex,
                    repo = repo,
                    onWordTap = onWordTap
                )

                curQ.options.forEach { opt ->
                    val elimKey = "${curQ.n}-${opt.key}"
                    val isElim = progress.elim.contains(elimKey)
                    val bg = when {
                        chosen != null && opt.key == curQ.answer -> c.mintSoft
                        chosen != null && opt.key == chosen -> c.dangerSoft
                        else -> c.bgRaised
                    }
                    val borderCol = when {
                        chosen != null && opt.key == curQ.answer -> c.mint
                        chosen != null && opt.key == chosen -> c.danger
                        else -> c.borderSubtle
                    }
                    val fg = when {
                        chosen != null && opt.key == curQ.answer -> c.mint
                        chosen != null && opt.key == chosen -> c.danger
                        isElim -> c.textTertiary
                        else -> c.textPrimary
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = bg,
                            border = BorderStroke(1.dp, borderCol),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (opt.key == curQ.answer) haptics?.success() else haptics?.softWarn()
                                    onUpdateProgress(
                                        progress.copy(
                                            mcq = progress.mcq + (curQ.n to opt.key),
                                            elim = progress.elim - elimKey
                                        )
                                    )
                                }
                        ) {
                            Text(
                                text = "${opt.key}) ${opt.text}",
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp,
                                color = fg,
                                textDecoration = if (chosen == null && isElim) TextDecoration.LineThrough else TextDecoration.None,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                        if (chosen == null) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isElim) c.dangerSoft else Color.Transparent)
                                    .clickable {
                                        haptics?.tick()
                                        val nextElim = if (isElim) progress.elim - elimKey else progress.elim + elimKey
                                        onUpdateProgress(progress.copy(elim = nextElim))
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                GoziIconClose(Modifier.size(12.dp), if (isElim) c.danger else c.textTertiary)
                            }
                        }
                    }
                }

                if (chosen != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isRight) c.mintSoft else c.dangerSoft)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isRight) "答对了 ✓（${curQ.answer}）" else "正确答案：${curQ.answer}（你选了 $chosen）",
                            fontSize = 12.sp,
                            color = if (isRight) c.mint else c.danger
                        )
                        Text(
                            if (qIdx < psg.questions.lastIndex) "下一题 ›" else if (psgIdx < passages.lastIndex) "下一篇 ›" else "已完成",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isRight) c.mint else c.danger,
                            modifier = Modifier.clickable {
                                if (qIdx < psg.questions.lastIndex) qIdx++
                                else if (psgIdx < passages.lastIndex) { psgIdx++; qIdx = 0 }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WordLookupPopover(
    word: WordItem?,
    onSpeak: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalGoziColors.current
    AnimatedVisibility(
        visible = word != null,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        if (word != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = c.surfaceElevated,
                border = if (c.isGlass) null else BorderStroke(1.dp, c.borderStrong),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .goziGlassRim(RoundedCornerShape(16.dp), elevated = true)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(c.signal)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(word.w, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                            if (word.p.isNotBlank()) {
                                Text(word.p, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = c.textTertiary)
                            }
                            Text(
                                if (word.lv == 6) "六级" else "四级",
                                fontSize = 10.sp,
                                color = c.warning,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(c.warningSoft)
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(word.m, fontSize = 13.5.sp, color = c.textSecondary)
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(c.bgRaised)
                            .border(1.dp, c.borderSubtle, CircleShape)
                            .clickable { onSpeak(word.w) },
                        contentAlignment = Alignment.Center
                    ) {
                        GoziIconSpeaker(Modifier.size(15.dp), c.signal)
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(c.bgRaised)
                            .border(1.dp, c.borderSubtle, CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        GoziIconClose(Modifier.size(13.dp), c.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallChip(
    text: String,
    active: Boolean = false,
    activeBg: Color = LocalGoziColors.current.signal,
    activeFg: Color = LocalGoziColors.current.onSignal,
    onClick: () -> Unit
) {
    val c = LocalGoziColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) activeBg else c.surfaceHover)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) activeFg else c.textSecondary
        )
    }
}
