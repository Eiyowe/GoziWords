package com.goziwords.nativeapp

import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private lateinit var repo: GoziRepository
    private lateinit var tts: TtsManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = GoziRepository(this)
        tts = TtsManager(this)

        val savedMode = repo.getThemeMode()
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val initialLight = when (savedMode) {
            "light" -> true
            "dark" -> false
            else -> !systemDark
        }
        applySystemBars(initialLight)

        setContent {
            GoziNativeApp(
                repo = repo,
                tts = tts,
                onThemeChanged = { light -> applySystemBars(light) },
                onShowToast = { msg -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }
            )
        }
    }

    private fun applySystemBars(light: Boolean) {
        val style = if (light) {
            SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        } else {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }
}

@Composable
fun GoziNativeApp(
    repo: GoziRepository,
    tts: TtsManager,
    onThemeChanged: (Boolean) -> Unit,
    onShowToast: (String) -> Unit
) {
    var themeMode by remember { mutableStateOf(repo.getThemeMode()) } // system, light, dark
    var accentId by remember { mutableStateOf(repo.getAccentId()) }
    var glassEnabled by remember { mutableStateOf(repo.getGlassEnabled()) }
    var bgPreset by remember { mutableStateOf(repo.getBgPreset()) }
    var bgBlur by remember { mutableFloatStateOf(repo.getBgBlur()) }
    var bgDim by remember { mutableFloatStateOf(repo.getBgDim()) }
    var customBgBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    val systemDark = isSystemInDarkTheme()
    val isLight = when (themeMode) {
        "light" -> true
        "dark" -> false
        else -> !systemDark
    }
    val activeAccent = remember(accentId) { findGoziAccent(accentId) }
    val hasBackdrop = bgPreset != "solid"
    val colors = animateGoziColors(
        remember(isLight, activeAccent, glassEnabled, hasBackdrop) {
            buildGoziColors(
                isLight = isLight,
                accent = activeAccent,
                isGlass = glassEnabled,
                hasBackdrop = hasBackdrop
            )
        }
    )

    var deck by remember { mutableStateOf(repo.getDeck()) }
    var groupIdx by remember { mutableIntStateOf(repo.getGroupIdx(deck)) }
    var autoSpeak by remember { mutableStateOf(repo.getAutoSpeak()) }
    var hapticEnabled by remember { mutableStateOf(repo.getHapticEnabled()) }
    var soundEnabled by remember { mutableStateOf(repo.getSoundEnabled()) }

    val context = LocalContext.current
    val view = LocalView.current
    val haptics = remember { GoziHaptics(context) }
    SideEffect {
        haptics.attachView(view)
        haptics.enabled = hapticEnabled
        haptics.soundEnabled = soundEnabled
    }
    DisposableEffect(haptics) {
        onDispose { haptics.release() }
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })
    val scope = rememberCoroutineScope()
    val bgPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { repo.saveCustomBgFromUri(uri) }
                if (bmp != null) {
                    customBgBitmap = bmp.asImageBitmap()
                    bgPreset = "custom"
                    repo.setBgPreset("custom")
                    if (!glassEnabled) {
                        glassEnabled = true
                        repo.setGlassEnabled(true)
                    }
                    haptics.success()
                    onShowToast("背景已更新")
                } else {
                    haptics.softWarn()
                    onShowToast("图片读取失败")
                }
            }
        }
    }
    var showSettings by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showPaperPicker by remember { mutableStateOf(false) }
    var showGroqConfig by remember { mutableStateOf(false) }

    var allWords by remember { mutableStateOf<List<WordItem>>(emptyList()) }
    var wordIndex by remember { mutableStateOf<Map<String, WordItem>>(emptyMap()) }
    var allPapers by remember { mutableStateOf<List<ReadingPaper>>(emptyList()) }
    var allWriteTransPapers by remember { mutableStateOf<List<WriteTransPaper>>(emptyList()) }
    var paperWordIndex by remember { mutableStateOf(PaperWordIndex(emptyMap(), emptyMap())) }
    var dataReady by remember { mutableStateOf(false) }
    var showSplash by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableFloatStateOf(0.08f) }
    var loadStage by remember { mutableStateOf("正在初始化词库…") }

    var sm2States by remember { mutableStateOf(repo.loadSm2States()) }
    var readProgress by remember { mutableStateOf(repo.loadReadProgress()) }
    var writeTransProgress by remember { mutableStateOf(repo.loadWriteTransProgress()) }
    var groqApiKey by remember { mutableStateOf(repo.getGroqApiKey()) }
    var groqModel by remember { mutableStateOf(repo.getGroqModel()) }
    var aiBaseUrl by remember { mutableStateOf(repo.getAiBaseUrl()) }
    var activePaper by remember { mutableStateOf<ReadingPaper?>(null) }
    var displayedPaper by remember { mutableStateOf<ReadingPaper?>(null) }
    if (activePaper != null) displayedPaper = activePaper
    var activeWritePaper by remember { mutableStateOf<WriteTransPaper?>(null) }
    var displayedWritePaper by remember { mutableStateOf<WriteTransPaper?>(null) }
    if (activeWritePaper != null) displayedWritePaper = activeWritePaper
    var activeWriteInitialMode by remember { mutableStateOf("writing") }
    var readingJumpTarget by remember { mutableStateOf<ReadingJumpTarget?>(null) }
    var studyPaper by remember { mutableStateOf<ReadingPaper?>(null) }
    var popupWord by remember { mutableStateOf<WordItem?>(null) }
    var focusCardWord by remember { mutableStateOf<WordItem?>(null) }

    LaunchedEffect(isLight) {
        onThemeChanged(isLight)
    }

    val hapticGuard = remember { PagerHapticGuard() }
    val dockOverride = remember { DockOverrideState() }
    val pagerJumpShift = remember { Animatable(0f) }
    val pagerJumpAlpha = remember { Animatable(1f) }

    LaunchedEffect(pagerState.interactionSource) {
        pagerState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                hapticGuard.suppressedTarget = -1
            }
        }
    }

    LaunchedEffect(pagerState) {
        var prevPage = pagerState.currentPage
        snapshotFlow { pagerState.currentPage }.collect { page ->
            if (page != 1) tts.stop()
            if (page != prevPage) {
                prevPage = page
                if (!hapticGuard.dockDragging &&
                    hapticGuard.programmaticCount == 0 &&
                    page != hapticGuard.suppressedTarget
                ) {
                    haptics.tap()
                }
                if (page == hapticGuard.suppressedTarget) {
                    hapticGuard.suppressedTarget = -1
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        loadProgress = 0.12f
        loadStage = "加载核心词库"
        val words = withContext(Dispatchers.IO) { repo.loadWords() }

        loadProgress = 0.38f
        loadStage = "构建词形索引"
        val index = withContext(Dispatchers.IO) { repo.buildWordIndex(words) }

        loadProgress = 0.64f
        loadStage = "解析四六级真题"
        val papers = withContext(Dispatchers.IO) { repo.loadReadings() }
        val wtPapers = withContext(Dispatchers.IO) { repo.loadWriteTransPapers() }

        loadProgress = 0.88f
        loadStage = "关联真题核心词"
        val pWordIdx = withContext(Dispatchers.IO) { buildPaperWordIndex(words, index, papers, repo) }
        val loadedBg = withContext(Dispatchers.IO) { repo.loadCustomBg()?.asImageBitmap() }

        allWords = words
        wordIndex = index
        allPapers = papers
        allWriteTransPapers = wtPapers
        paperWordIndex = pWordIdx
        customBgBitmap = loadedBg
        if (bgPreset == "custom" && loadedBg == null) {
            bgPreset = "aurora"
            repo.setBgPreset("aurora")
        }
        loadProgress = 1.0f
        loadStage = "准备就绪"
        dataReady = true
        delay(220)
        showSplash = false
    }

    val paperById = remember(allPapers) { allPapers.associateBy { it.id } }
    val coreWordCounts = remember(paperWordIndex) {
        paperWordIndex.paperCoreWords.mapValues { it.value.size }
    }

    val deckWords = remember(allWords, deck) {
        when (deck) {
            "4" -> allWords.filter { it.lv == 4 }
            "6" -> allWords.filter { it.lv == 6 }
            else -> allWords
        }
    }
    val groups = remember(deckWords) { deckWords.chunked(20) }
    val totalGroups = groups.size.coerceAtLeast(1)
    val safeGroupIdx = groupIdx.coerceIn(0, (groups.size - 1).coerceAtLeast(0))
    val curGroupWords = groups.getOrNull(safeGroupIdx) ?: emptyList()

    val activeStudyWords = if (studyPaper != null) {
        paperWordIndex.paperCoreWords[studyPaper!!.id].orEmpty()
    } else {
        curGroupWords
    }

    fun selectThemeMode(nextMode: String) {
        themeMode = nextMode
        repo.setThemeMode(nextMode)
    }

    fun selectAccent(accent: GoziAccent) {
        accentId = accent.id
        repo.setAccentId(accent.id)
    }

    fun selectDeck(nextDeck: String) {
        deck = nextDeck
        repo.setDeck(nextDeck)
        groupIdx = repo.getGroupIdx(nextDeck)
    }

    fun changeGroup(nextIdx: Int) {
        val clamped = nextIdx.coerceIn(0, (totalGroups - 1).coerceAtLeast(0))
        groupIdx = clamped
        repo.setGroupIdx(deck, clamped)
    }

    fun animateToTab(page: Int, fromUserTap: Boolean = false) {
        if (page != 1) tts.stop()
        if (fromUserTap && page != pagerState.targetPage) {
            haptics.tap()
        }
        val curPage = pagerState.currentPage
        val startPos = if (dockOverride.active) {
            dockOverride.progress.value.coerceIn(0f, 3f)
        } else {
            (curPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 3f)
        }
        val span = abs(page - curPage)
        if (page != curPage) {
            hapticGuard.suppressedTarget = page
        }
        hapticGuard.tabAnimJob?.cancel()
        hapticGuard.programmaticCount++
        hapticGuard.tabAnimJob = scope.launch {
            try {
                if (span >= 2) {
                    dockOverride.progress.snapTo(startPos)
                    dockOverride.targetTab = page
                    dockOverride.active = true
                    val jumpEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                    pagerJumpShift.snapTo(if (page > startPos) 44f else -44f)
                    pagerJumpAlpha.snapTo(0.88f)
                    pagerState.scrollToPage(page)
                    val capsuleJob = launch {
                        dockOverride.progress.animateTo(
                            targetValue = page.toFloat(),
                            animationSpec = tween(durationMillis = 270, easing = jumpEase)
                        )
                    }
                    val shiftJob = launch {
                        pagerJumpShift.animateTo(0f, tween(durationMillis = 200, easing = jumpEase))
                    }
                    val alphaJob = launch {
                        pagerJumpAlpha.animateTo(1f, tween(durationMillis = 180, easing = FastOutSlowInEasing))
                    }
                    capsuleJob.join()
                    shiftJob.join()
                    alphaJob.join()
                } else {
                    dockOverride.active = false
                    dockOverride.targetTab = -1
                    pagerJumpShift.snapTo(0f)
                    pagerJumpAlpha.snapTo(1f)
                    pagerState.animateScrollToPage(
                        page = page,
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                    )
                }
            } finally {
                hapticGuard.programmaticCount = (hapticGuard.programmaticCount - 1).coerceAtLeast(0)
                if (hapticGuard.programmaticCount == 0) {
                    dockOverride.active = false
                    dockOverride.targetTab = -1
                }
            }
        }
    }

    fun jumpToOccurrence(word: WordItem, occ: WordOccurrence) {
        val paper = paperById[occ.paperId] ?: return
        showSearch = false
        readingJumpTarget = ReadingJumpTarget(
            paper = paper,
            sectionType = occ.sectionType,
            passageIndex = occ.passageIndex,
            paragraphKey = occ.paragraphKey,
            highlightWordBase = word.w.lowercase()
        )
        activePaper = paper
        popupWord = word
    }

    fun openWordInBestPaper(word: WordItem) {
        val occs = paperWordIndex.prioritizedOccurrences(word, deck)
        if (occs.isNotEmpty()) {
            jumpToOccurrence(word, occs.first())
        } else {
            showSearch = false
            studyPaper = null
            val idx = allWords.indexOfFirst { it.w == word.w }
            if (idx >= 0) {
                deck = "all"
                repo.setDeck("all")
                val g = idx / 20
                groupIdx = g
                repo.setGroupIdx("all", g)
            }
            focusCardWord = word
            animateToTab(0)
            onShowToast("真题未收录「${word.w}」，已切至词卡")
        }
    }

    fun startPaperCoreWords(paper: ReadingPaper) {
        val core = paperWordIndex.paperCoreWords[paper.id].orEmpty()
        if (core.isEmpty()) {
            onShowToast("该试卷暂无可刷核心词")
            return
        }
        studyPaper = paper
        showPaperPicker = false
        activePaper = null
        readingJumpTarget = null
        popupWord = null
        animateToTab(0)
    }

    val hasInternalBack by remember {
        derivedStateOf {
            popupWord != null || showGroqConfig || showSettings || showPaperPicker || activeWritePaper != null || activePaper != null || showSearch || pagerState.currentPage != 0
        }
    }
    BackHandler(enabled = hasInternalBack) {
        when {
            popupWord != null -> popupWord = null
            showGroqConfig -> showGroqConfig = false
            showSettings -> showSettings = false
            showPaperPicker -> showPaperPicker = false
            activeWritePaper != null -> {
                popupWord = null
                activeWritePaper = null
            }
            activePaper != null -> {
                popupWord = null
                activePaper = null
                readingJumpTarget = null
            }
            showSearch -> showSearch = false
            pagerState.currentPage != 0 -> animateToTab(0)
        }
    }

    val adaptiveNavBottomPad = adaptiveDockBottomPad()
    val backdropConfig = remember(bgPreset, glassEnabled, bgBlur, bgDim, customBgBitmap) {
        GoziBackdropConfig(
            preset = bgPreset,
            glassEnabled = glassEnabled,
            blurDp = bgBlur,
            dimAlpha = bgDim,
            customBitmap = customBgBitmap
        )
    }

    CompositionLocalProvider(
        LocalGoziColors provides colors,
        LocalGoziHaptics provides haptics,
        LocalGoziBackdrop provides backdropConfig
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            GoziBackdropLayer(modifier = Modifier.fillMaxSize())
            if (dataReady) {
                // Main Pager Screen (stays mounted beneath ReadingPaperScreen for smooth push/pop)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(
                            WindowInsets.statusBars
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                ) {
                    // Clean Header Bar: Brand Logo + Search Icon (left of Settings) + Settings Icon
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GoziBrandLogo(height = 27.dp)

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surface)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(10.dp))
                                    .clickable {
                                        haptics.tap()
                                        showSearch = true
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                GoziIconSearch(modifier = Modifier.size(17.dp), tint = colors.textPrimary)
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surface)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(10.dp))
                                    .clickable {
                                        haptics.tap()
                                        showSettings = true
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                GoziIconSettings(modifier = Modifier.size(17.dp), tint = colors.textPrimary)
                            }
                        }
                    }

                    // Unified Architectural 3-Column Stats Bar
                    val (learned, masterPct, due) = remember(sm2States) {
                        val now = System.currentTimeMillis()
                        val l = sm2States.size
                        val m = sm2States.values.count { it.rp >= 2 && it.lg != 0 }
                        val d = sm2States.values.count { it.due in 1..now }
                        Triple(l, if (l > 0) m * 100 / l else 0, d)
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surface,
                        border = if (colors.isGlass) null else BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp)
                            .goziGlassRim(RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatCell(
                                label = "已学",
                                value = "$learned",
                                dotColor = colors.textTertiary,
                                valueColor = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .padding(vertical = 8.dp)
                                    .background(colors.borderSubtle)
                            )
                            StatCell(
                                label = "掌握",
                                value = "$masterPct%",
                                dotColor = colors.mint,
                                valueColor = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .padding(vertical = 8.dp)
                                    .background(colors.borderSubtle)
                            )
                            StatCell(
                                label = "待复习",
                                value = "$due",
                                dotColor = colors.warning,
                                valueColor = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Swipeable HorizontalPager pre-warming all 4 tabs and synced 1:1 with bottom dock
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationX = pagerJumpShift.value
                                alpha = pagerJumpAlpha.value
                            }
                    ) { page ->
                        when (page) {
                            0 -> CardStudyScreen(
                                groupWords = activeStudyWords,
                                groupIndex = safeGroupIdx,
                                totalGroups = totalGroups,
                                studyPaper = studyPaper,
                                sm2States = sm2States,
                                autoSpeak = autoSpeak,
                                onGrade = { wd, g ->
                                    val (_, nextState) = Sm2Engine.preview(sm2States[wd.w], g)
                                    val updated = sm2States + (wd.w to nextState)
                                    sm2States = updated
                                    repo.saveSm2States(updated)
                                },
                                onPrevGroup = { if (safeGroupIdx > 0) changeGroup(safeGroupIdx - 1) },
                                onNextGroup = { if (safeGroupIdx < totalGroups - 1) changeGroup(safeGroupIdx + 1) },
                                onSpeak = { tts.speak(it) },
                                onOpenPaperPicker = { showPaperPicker = true },
                                onExitStudyPaper = { studyPaper = null },
                                hasPaperOccurrence = { wd ->
                                    paperWordIndex.prioritizedOccurrences(wd, deck).isNotEmpty()
                                },
                                onOpenWordInPaper = { wd -> openWordInBestPaper(wd) },
                                focusWord = focusCardWord,
                                onConsumedFocusWord = { focusCardWord = null }
                            )
                            1 -> ListenScreen(
                                groupWords = activeStudyWords,
                                groupIndex = safeGroupIdx,
                                totalGroups = totalGroups,
                                studyPaper = studyPaper,
                                tts = tts
                            )
                            2 -> ReadingListScreen(
                                papers = allPapers,
                                deck = deck,
                                progressMap = readProgress,
                                coreWordCounts = coreWordCounts,
                                onStudyPaperWords = { startPaperCoreWords(it) },
                                onOpenPaper = {
                                    readingJumpTarget = null
                                    activePaper = it
                                }
                            )
                            else -> WriteTransListScreen(
                                papers = allWriteTransPapers,
                                deck = deck,
                                progressMap = writeTransProgress,
                                hasGroqKey = groqApiKey.isNotBlank(),
                                aiBaseUrl = aiBaseUrl,
                                groqModel = groqModel,
                                onOpenGroqConfig = { showGroqConfig = true },
                                onOpenPaper = { wp, initialMode ->
                                    activeWriteInitialMode = initialMode
                                    activeWritePaper = wp
                                }
                            )
                        }
                    }
                }

                // Adaptive Lower Bottom Dock: supports both instant tap & 1:1 continuous horizontal drag
                GoziBottomDock(
                    pagerState = pagerState,
                    bottomPad = adaptiveNavBottomPad,
                    dockOverride = dockOverride,
                    onSelectTab = { idx -> animateToTab(idx, fromUserTap = true) },
                    onDockDragStart = {
                        hapticGuard.tabAnimJob?.cancel()
                        dockOverride.active = false
                        dockOverride.targetTab = -1
                        hapticGuard.dockDragging = true
                        hapticGuard.suppressedTarget = -1
                    },
                    onDockDetent = { haptics.tick() },
                    onDockDragEnd = { target ->
                        hapticGuard.dockDragging = false
                        animateToTab(target, fromUserTap = false)
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )

                // Animated Push/Pop Reading Paper Screen
                AnimatedVisibility(
                    visible = activePaper != null,
                    enter = slideInHorizontally(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) { it / 3 } + fadeIn(tween(180)),
                    exit = slideOutHorizontally(animationSpec = tween(180)) { it / 3 } + fadeOut(tween(140))
                ) {
                    val p = displayedPaper
                    if (p != null) {
                        ReadingPaperScreen(
                            paper = p,
                            progress = readProgress[p.id] ?: PaperProgress(),
                            initialJump = readingJumpTarget,
                            wordIndex = wordIndex,
                            repo = repo,
                            coreWordCount = coreWordCounts[p.id] ?: 0,
                            onStudyCoreWords = { startPaperCoreWords(p) },
                            onUpdateProgress = { next ->
                                val updated = readProgress + (p.id to next)
                                readProgress = updated
                                repo.saveReadProgress(updated)
                            },
                            onBack = {
                                popupWord = null
                                activePaper = null
                                readingJumpTarget = null
                            },
                            onWordTap = { raw ->
                                val found = repo.lookupWord(wordIndex, raw)
                                if (found != null) popupWord = found
                                else onShowToast("词库未收录：$raw")
                            }
                        )
                    }
                }

                // Animated Push/Pop Writing & Translation Practice Screen
                AnimatedVisibility(
                    visible = activeWritePaper != null,
                    enter = slideInHorizontally(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) { it / 3 } + fadeIn(tween(180)),
                    exit = slideOutHorizontally(animationSpec = tween(180)) { it / 3 } + fadeOut(tween(140))
                ) {
                    val wp = displayedWritePaper
                    if (wp != null) {
                        WriteTransPracticeScreen(
                            paper = wp,
                            initialMode = activeWriteInitialMode,
                            progress = writeTransProgress[wp.id] ?: WriteTransProgress(),
                            wordIndex = wordIndex,
                            repo = repo,
                            hasGroqKey = groqApiKey.isNotBlank(),
                            aiBaseUrl = aiBaseUrl,
                            groqApiKey = groqApiKey,
                            groqModel = groqModel,
                            onUpdateProgress = { next ->
                                val updated = writeTransProgress + (wp.id to next)
                                writeTransProgress = updated
                                repo.saveWriteTransProgress(updated)
                            },
                            onOpenGroqConfig = { showGroqConfig = true },
                            onBack = {
                                popupWord = null
                                activeWritePaper = null
                            },
                            onWordTap = { raw ->
                                val found = repo.lookupWord(wordIndex, raw)
                                if (found != null) popupWord = found
                                else onShowToast("词库未收录：$raw")
                            },
                            onSpeak = { tts.speak(it) },
                            onShowToast = onShowToast
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showSplash,
                exit = fadeOut(tween(220))
            ) {
                GoziPixelSplashScreen(
                    isLight = isLight,
                    progress = loadProgress,
                    stageText = loadStage
                )
            }

            // On-Demand Full-Database Word Search Overlay
            WordSearchOverlay(
                visible = showSearch,
                allWords = allWords,
                deck = deck,
                paperWordIndex = paperWordIndex,
                onSelectWord = {
                    haptics.tap()
                    openWordInBestPaper(it)
                },
                onSelectOccurrence = { wd, occ ->
                    haptics.tap()
                    jumpToOccurrence(wd, occ)
                },
                onSpeak = {
                    haptics.tick()
                    tts.speak(it)
                },
                onDismiss = { showSearch = false }
            )

            // Paper Picker Sheet for Core Words
            PaperPickerOverlay(
                visible = showPaperPicker,
                papers = allPapers,
                deck = deck,
                studyPaper = studyPaper,
                safeGroupIdx = safeGroupIdx,
                totalGroups = totalGroups,
                coreWordCounts = coreWordCounts,
                onSelectPaper = {
                    haptics.tap()
                    startPaperCoreWords(it)
                },
                onExitPaperMode = {
                    haptics.tap()
                    studyPaper = null
                    showPaperPicker = false
                },
                onDismiss = { showPaperPicker = false }
            )

            // Floating Word Lookup Popover
            WordLookupPopover(
                word = popupWord,
                onSpeak = {
                    haptics.tick()
                    tts.speak(it, 0.92f)
                },
                onDismiss = { popupWord = null },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = adaptiveNavBottomPad)
            )

            // Consolidated Settings Dialog Sheet with Animated Entrance/Exit
            SettingsOverlay(
                visible = showSettings,
                themeMode = themeMode,
                activeAccent = activeAccent,
                isLight = isLight,
                glassEnabled = glassEnabled,
                bgPreset = bgPreset,
                bgBlur = bgBlur,
                bgDim = bgDim,
                customBgBitmap = customBgBitmap,
                deck = deck,
                safeGroupIdx = safeGroupIdx,
                totalGroups = totalGroups,
                totalWords = deckWords.size,
                autoSpeak = autoSpeak,
                hapticEnabled = hapticEnabled,
                onSelectThemeMode = { selectThemeMode(it) },
                onSelectAccent = {
                    haptics.accent()
                    selectAccent(it)
                },
                onToggleGlass = {
                    glassEnabled = it
                    repo.setGlassEnabled(it)
                    haptics.accent()
                },
                onSelectBgPreset = { preset ->
                    bgPreset = preset
                    repo.setBgPreset(preset)
                    haptics.tick()
                },
                onPickCustomBg = {
                    haptics.tap()
                    try {
                        bgPickerLauncher.launch("image/*")
                    } catch (_: Throwable) {
                        onShowToast("无法打开相册")
                    }
                },
                onClearCustomBg = {
                    haptics.tick()
                    repo.clearCustomBg()
                    customBgBitmap = null
                    if (bgPreset == "custom") {
                        bgPreset = "aurora"
                        repo.setBgPreset("aurora")
                    }
                    onShowToast("已清除自定义背景")
                },
                onChangeBgBlur = { v ->
                    bgBlur = v
                    repo.setBgBlur(v)
                },
                onChangeBgDim = { v ->
                    bgDim = v
                    repo.setBgDim(v)
                },
                onSelectDeck = { selectDeck(it) },
                onChangeGroup = {
                    haptics.tick()
                    changeGroup(it)
                },
                onToggleAutoSpeak = {
                    haptics.accent()
                    autoSpeak = it
                    repo.setAutoSpeak(it)
                },
                onToggleHaptic = {
                    hapticEnabled = it
                    haptics.enabled = it
                    repo.setHapticEnabled(it)
                    if (it) haptics.accent()
                },
                soundEnabled = soundEnabled,
                onToggleSound = {
                    soundEnabled = it
                    haptics.soundEnabled = it
                    repo.setSoundEnabled(it)
                    if (it) haptics.accent()
                },
                hasGroqKey = groqApiKey.isNotBlank(),
                aiBaseUrl = aiBaseUrl,
                groqModel = groqModel,
                onOpenGroqConfig = {
                    showGroqConfig = true
                },
                onDismiss = { showSettings = false }
            )

            // Universal OpenAI-Compatible AI Grading Config Overlay
            GroqConfigOverlay(
                visible = showGroqConfig,
                initialBaseUrl = aiBaseUrl,
                initialKey = groqApiKey,
                initialModel = groqModel,
                onSave = { newBaseUrl, newKey, newModel ->
                    aiBaseUrl = newBaseUrl
                    groqApiKey = newKey
                    groqModel = newModel
                    repo.setAiBaseUrl(newBaseUrl)
                    repo.setGroqApiKey(newKey)
                    repo.setGroqModel(newModel)
                    showGroqConfig = false
                    val providerName = GroqGrader.providerShortName(newBaseUrl)
                    onShowToast(if (newKey.isNotEmpty()) "$providerName AI 配置已保存" else "已清除 AI API Key")
                },
                onDismiss = { showGroqConfig = false }
            )
        }
    }
}

private data class QuadData<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private fun sectionTitleZh(secType: String): String = when (secType) {
    "cloze" -> "选词"
    "matching" -> "匹配"
    else -> "精读"
}

@Composable
private fun WordSearchOverlay(
    visible: Boolean,
    allWords: List<WordItem>,
    deck: String,
    paperWordIndex: PaperWordIndex,
    onSelectWord: (WordItem) -> Unit,
    onSelectOccurrence: (WordItem, WordOccurrence) -> Unit,
    onSpeak: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalGoziColors.current
    val haptics = LocalGoziHaptics.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { -it / 16 },
        exit = fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 16 }
    ) {
        var query by remember { mutableStateOf("") }
        var expandedWord by remember { mutableStateOf<String?>(null) }
        val focusRequester = remember { FocusRequester() }
        val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
        val bottomPad = maxOf(adaptiveDockBottomPad() + 16.dp, imeBottom + 16.dp)

        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }

        val hits = remember(query, allWords) {
            val q = query.trim().lowercase()
            if (q.isEmpty()) emptyList()
            else {
                val exact = ArrayList<WordItem>(4)
                val prefix = ArrayList<WordItem>(30)
                val contains = ArrayList<WordItem>(60)
                for (wd in allWords) {
                    val wl = wd.w.lowercase()
                    when {
                        wl == q -> exact.add(wd)
                        wl.startsWith(q) -> if (prefix.size < 40) prefix.add(wd)
                        wl.contains(q) || wd.m.contains(q) -> if (contains.size < 50) contains.add(wd)
                    }
                    if (exact.size + prefix.size + contains.size >= 80 && exact.isNotEmpty()) break
                }
                (exact + prefix + contains).take(80)
            }
        }

        val priorityHint = when (deck) {
            "4" -> "优先跳转：四级真题"
            "6" -> "优先跳转：六级真题"
            else -> "优先跳转：最新真题"
        }

        Box(modifier = Modifier.fillMaxSize()) {
            GoziBackdropLayer(modifier = Modifier.fillMaxSize())
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.statusBars
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surface)
                        .border(1.dp, c.borderStrong, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GoziIconSearch(Modifier.size(16.dp), c.signal)
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text("输入单词或中文释义…", fontSize = 14.sp, color = c.textTertiary)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = {
                                query = it
                                expandedWord = null
                            },
                            singleLine = true,
                            textStyle = TextStyle(color = c.textPrimary, fontSize = 14.5.sp),
                            cursorBrush = SolidColor(c.signal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }
                    if (query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(c.bgRaised)
                                .clickable {
                                    query = ""
                                    expandedWord = null
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            GoziIconClose(Modifier.size(11.dp), c.textSecondary)
                        }
                    }
                }

                Text(
                    "取消",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = c.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 6.dp, vertical = 8.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(priorityHint, fontSize = 11.5.sp, color = c.textTertiary)
                if (query.isNotBlank()) {
                    Text(
                        "${hits.size} 条匹配",
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = c.textTertiary
                    )
                }
            }

            HorizontalDivider(
                color = c.borderSubtle,
                thickness = 0.5.dp,
                modifier = Modifier.padding(top = 6.dp)
            )

            if (query.isBlank()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "检索词库共 ${allWords.size} 词",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.textPrimary
                        )
                        Text(
                            "输入英文或中文，点按直达真题",
                            fontSize = 12.5.sp,
                            color = c.textTertiary
                        )
                    }
                }
            } else if (hits.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("未找到匹配单词", fontSize = 13.5.sp, color = c.textTertiary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomPad),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(hits, key = { it.w }) { wd ->
                        val occs = remember(wd.w, deck) { paperWordIndex.prioritizedOccurrences(wd, deck) }
                        val topOcc = occs.firstOrNull()
                        val isExpanded = expandedWord == wd.w

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = c.surface,
                            border = BorderStroke(1.dp, if (isExpanded) c.signal else c.borderSubtle),
                            shadowElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectWord(wd) }
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(wd.w, fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = c.textPrimary)
                                            if (wd.p.isNotBlank()) {
                                                Text(
                                                    wd.p,
                                                    fontSize = 11.5.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = c.textTertiary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (wd.lv == 6) {
                                                Text(
                                                    "六级",
                                                    fontSize = 10.sp,
                                                    color = c.warning,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .border(1.dp, c.warning.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            wd.m,
                                            fontSize = 13.sp,
                                            color = c.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(5.dp))
                                        if (topOcc != null) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(c.signal)
                                                )
                                                Text(
                                                    "${topOcc.paperYear}.${topOcc.paperSession} ${if (topOcc.paperLevel == 4) "四级" else "六级"} 第${topOcc.paperSet}套 · ${sectionTitleZh(topOcc.sectionType)}",
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = c.signal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        } else {
                                            Text(
                                                "真题未收录 · 点按跳词卡",
                                                fontSize = 11.sp,
                                                color = c.textTertiary
                                            )
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (occs.size > 1) {
                                            Text(
                                                if (isExpanded) "收起 ▴" else "共 ${occs.size} 篇 ▾",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isExpanded) c.onSignal else c.textPrimary,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (isExpanded) c.signal else c.bgRaised)
                                                    .border(1.dp, if (isExpanded) c.signal else c.borderSubtle, RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        haptics?.tick()
                                                        expandedWord = if (isExpanded) null else wd.w
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(c.bgRaised)
                                                .border(1.dp, c.borderSubtle, CircleShape)
                                                .clickable { onSpeak(wd.w) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            GoziIconSpeaker(Modifier.size(14.dp), c.textSecondary)
                                        }
                                    }
                                }

                                AnimatedVisibility(
                                    visible = isExpanded && occs.size > 1,
                                    enter = expandVertically(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    ) + fadeIn(tween(160)),
                                    exit = shrinkVertically(tween(150)) + fadeOut(tween(120))
                                ) {
                                    Column {
                                        HorizontalDivider(color = c.borderSubtle, thickness = 0.5.dp)
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(c.bgRaised)
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            occs.take(12).forEach { occ ->
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(c.surface)
                                                        .border(1.dp, c.borderSubtle, RoundedCornerShape(10.dp))
                                                        .clickable { onSelectOccurrence(wd, occ) }
                                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            "${occ.paperYear}.${occ.paperSession} ${if (occ.paperLevel == 4) "四级" else "六级"} 第${occ.paperSet}套 · ${sectionTitleZh(occ.sectionType)}",
                                                            fontSize = 11.5.sp,
                                                            fontFamily = FontFamily.Monospace,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = c.textPrimary
                                                        )
                                                        Text("直达 ›", fontSize = 11.sp, color = c.signal, fontWeight = FontWeight.SemiBold)
                                                    }
                                                    if (occ.snippet.isNotBlank()) {
                                                        Spacer(Modifier.height(3.dp))
                                                        Text(
                                                            occ.snippet,
                                                            fontSize = 11.5.sp,
                                                            color = c.textTertiary,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun PaperPickerOverlay(
    visible: Boolean,
    papers: List<ReadingPaper>,
    deck: String,
    studyPaper: ReadingPaper?,
    safeGroupIdx: Int,
    totalGroups: Int,
    coreWordCounts: Map<String, Int>,
    onSelectPaper: (ReadingPaper) -> Unit,
    onExitPaperMode: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalGoziColors.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150))
    ) {
        val sortedPapers = remember(papers, deck) {
            when (deck) {
                "4" -> papers.filter { it.level == 4 }
                "6" -> papers.filter { it.level == 6 }
                else -> papers
            }.sortedWith(
                compareByDescending<ReadingPaper> { it.year }
                    .thenByDescending { it.session.toIntOrNull() ?: 0 }
                    .thenBy { it.level }
                    .thenBy { it.set }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                color = c.surfaceElevated,
                border = if (c.isGlass) null else BorderStroke(1.dp, c.borderStrong),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.74f)
                    .goziGlassRim(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp), elevated = true)
                    .animateEnterExit(
                        enter = slideInVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) { it },
                        exit = slideOutVertically(tween(180)) { it }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = adaptiveDockBottomPad())
                ) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(36.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(c.borderStrong)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("选择试卷刷核心词", fontSize = 16.5.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                            Text("卡片与听力模式同步切换为该卷高频实词", fontSize = 11.5.sp, color = c.textTertiary)
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(c.bgRaised)
                                .border(1.dp, c.borderSubtle, CircleShape)
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            GoziIconClose(Modifier.size(13.dp), c.textSecondary)
                        }
                    }

                    if (studyPaper != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.bgRaised)
                                .border(1.dp, c.borderStrong, RoundedCornerShape(12.dp))
                                .clickable(onClick = onExitPaperMode)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "切回系统词库（第 ${safeGroupIdx + 1}/$totalGroups 组）",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.textPrimary
                            )
                            Text("恢复", fontSize = 12.sp, color = c.signal, fontWeight = FontWeight.Bold)
                        }
                    }

                    HorizontalDivider(color = c.borderSubtle, thickness = 0.5.dp)

                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(sortedPapers, key = { it.id }) { p ->
                            val isActive = studyPaper?.id == p.id
                            val coreCount = coreWordCounts[p.id] ?: 0
                            val subtitle = p.sections.firstOrNull { it.type == "matching" }?.passageTitle
                                ?: "选词填空 · 长篇匹配 · 仔细阅读"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isActive) c.bgRaised else c.bgBase)
                                    .border(1.dp, if (isActive) c.signal else c.borderSubtle, RoundedCornerShape(12.dp))
                                    .clickable { onSelectPaper(p) }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${p.year}.${p.session} ${if (p.level == 4) "四级" else "六级"} 第${p.set}套",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isActive) c.signal else c.textPrimary
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        subtitle,
                                        fontSize = 11.5.sp,
                                        color = c.textTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    "${coreCount} 词",
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isActive) c.onSignal else c.textSecondary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isActive) c.signal else c.surface)
                                        .border(1.dp, if (isActive) c.signal else c.borderSubtle, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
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
private fun StatCell(
    label: String,
    value: String,
    dotColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val c = LocalGoziColors.current
    Row(
        modifier = modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 11.sp, color = c.textTertiary)
        Spacer(Modifier.width(6.dp))
        Text(
            value,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = valueColor
        )
    }
}

@Composable
private fun SettingsOverlay(
    visible: Boolean,
    themeMode: String,
    activeAccent: GoziAccent,
    isLight: Boolean,
    glassEnabled: Boolean,
    bgPreset: String,
    bgBlur: Float,
    bgDim: Float,
    customBgBitmap: ImageBitmap?,
    deck: String,
    safeGroupIdx: Int,
    totalGroups: Int,
    totalWords: Int,
    autoSpeak: Boolean,
    hapticEnabled: Boolean,
    soundEnabled: Boolean,
    hasGroqKey: Boolean,
    aiBaseUrl: String,
    groqModel: String,
    onSelectThemeMode: (String) -> Unit,
    onSelectAccent: (GoziAccent) -> Unit,
    onToggleGlass: (Boolean) -> Unit,
    onSelectBgPreset: (String) -> Unit,
    onPickCustomBg: () -> Unit,
    onClearCustomBg: () -> Unit,
    onChangeBgBlur: (Float) -> Unit,
    onChangeBgDim: (Float) -> Unit,
    onSelectDeck: (String) -> Unit,
    onChangeGroup: (Int) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onToggleHaptic: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onOpenGroqConfig: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalGoziColors.current
    val haptics = LocalGoziHaptics.current

    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        ) { it } + fadeIn(tween(140)),
        exit = slideOutHorizontally(animationSpec = tween(220)) { it } + fadeOut(tween(140))
    ) {
        var showGroupPicker by remember { mutableStateOf(false) }

        BackHandler(enabled = showGroupPicker) {
            showGroupPicker = false
        }

        Box(modifier = Modifier.fillMaxSize()) {
            GoziBackdropLayer(modifier = Modifier.fillMaxSize())

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            ) {
                // Full-screen Top Bar
                Surface(color = c.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.windowInsetsPadding(
                            WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)
                        )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(c.surfaceHover)
                                    .clickable {
                                        haptics?.tap()
                                        onDismiss()
                                    }
                                    .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                GoziIconChevronLeft(Modifier.size(16.dp), c.textPrimary)
                                Text("返回", fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = c.textPrimary)
                            }
                            Text(
                                "设置",
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.textPrimary,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        HorizontalDivider(color = c.borderSubtle, thickness = 0.5.dp)
                    }
                }

                // Scrollable Settings Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = 14.dp,
                            bottom = adaptiveDockBottomPad() + 28.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. 外观与背景
                    SettingsSectionCard(title = "外观与背景") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("外观模式", fontSize = 13.5.sp, color = c.textSecondary)
                            GoziSlidingSegmentedControl(
                                options = listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色"),
                                selectedKey = themeMode,
                                onSelect = onSelectThemeMode,
                                pillRadius = 10.dp,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("强调色", fontSize = 13.5.sp, color = c.textSecondary)
                                Text(
                                    activeAccent.name,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.signal
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                GoziAccents.chunked(6).forEach { rowAccents ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        rowAccents.forEach { accent ->
                                            val selected = accent.id == activeAccent.id
                                            val dotColor = if (isLight) accent.lightSignal else accent.darkSignal
                                            val checkColor = if (isLight) accent.onLightSignal else accent.onDarkSignal
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .border(
                                                        width = if (selected) 2.dp else 1.dp,
                                                        color = if (selected) dotColor else c.borderSubtle,
                                                        shape = CircleShape
                                                    )
                                                    .padding(4.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                                    .clickable { onSelectAccent(accent) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (selected) {
                                                    GoziIconCheck(Modifier.size(14.dp), checkColor)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = c.borderSubtle, thickness = 0.5.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("全局毛玻璃", fontSize = 13.5.sp, color = c.textPrimary)
                            Switch(
                                checked = glassEnabled,
                                onCheckedChange = onToggleGlass,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = c.onSignal,
                                    checkedTrackColor = c.signal
                                )
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("背景", fontSize = 13.5.sp, color = c.textSecondary)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val presetItems = listOf(
                                    "solid" to "纯色",
                                    "aurora" to "流光",
                                    "mist" to "晨雾",
                                    "dusk" to "暮色",
                                    "custom" to "相册"
                                )
                                presetItems.forEach { (key, label) ->
                                    val selected = bgPreset == key
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                if (key == "custom" && customBgBitmap == null) {
                                                    onPickCustomBg()
                                                } else {
                                                    onSelectBgPreset(key)
                                                }
                                            }
                                            .padding(vertical = 2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .border(
                                                    width = if (selected) 2.dp else 1.dp,
                                                    color = if (selected) c.signal else c.borderSubtle,
                                                    shape = RoundedCornerShape(10.dp)
                                                )
                                                .background(
                                                    when (key) {
                                                        "aurora" -> Brush.linearGradient(
                                                            listOf(c.signal.copy(alpha = 0.55f), Color(0xFF38BDF8).copy(alpha = 0.55f), Color(0xFFA855F7).copy(alpha = 0.55f))
                                                        )
                                                        "mist" -> Brush.linearGradient(
                                                            listOf(Color(0xFF34D399).copy(alpha = 0.55f), Color(0xFF60A5FA).copy(alpha = 0.50f), Color(0xFF94A3B8).copy(alpha = 0.45f))
                                                        )
                                                        "dusk" -> Brush.linearGradient(
                                                            listOf(Color(0xFFF59E0B).copy(alpha = 0.55f), Color(0xFFFB7185).copy(alpha = 0.55f), Color(0xFF6366F1).copy(alpha = 0.50f))
                                                        )
                                                        "custom" -> Brush.linearGradient(listOf(c.bgRaised, c.bgBase))
                                                        else -> Brush.linearGradient(listOf(c.bgBase, c.bgBase))
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (key == "custom") {
                                                if (customBgBitmap != null) {
                                                    Image(
                                                        bitmap = customBgBitmap,
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                } else {
                                                    GoziIconImage(Modifier.size(16.dp), c.textSecondary)
                                                }
                                            }
                                        }
                                        Text(
                                            label,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) c.signal else c.textSecondary
                                        )
                                    }
                                }
                            }

                            if (bgPreset == "custom" && customBgBitmap != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "更换图片",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.signal,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c.signalSoft)
                                            .clickable(onClick = onPickCustomBg)
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                    Text(
                                        "清除图片",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = c.textSecondary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c.bgRaised)
                                            .border(1.dp, c.borderSubtle, RoundedCornerShape(8.dp))
                                            .clickable(onClick = onClearCustomBg)
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("模糊", fontSize = 12.sp, color = c.textSecondary, modifier = Modifier.width(30.dp))
                                    Slider(
                                        value = bgBlur,
                                        onValueChange = onChangeBgBlur,
                                        valueRange = 0f..28f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = c.signal,
                                            activeTrackColor = c.signal
                                        ),
                                        modifier = Modifier.weight(1f).height(26.dp)
                                    )
                                    Text(
                                        "${bgBlur.roundToInt()}dp",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = c.textTertiary,
                                        modifier = Modifier.width(34.dp)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("遮罩", fontSize = 12.sp, color = c.textSecondary, modifier = Modifier.width(30.dp))
                                    Slider(
                                        value = bgDim,
                                        onValueChange = onChangeBgDim,
                                        valueRange = 0.08f..0.75f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = c.signal,
                                            activeTrackColor = c.signal
                                        ),
                                        modifier = Modifier.weight(1f).height(26.dp)
                                    )
                                    Text(
                                        "${(bgDim * 100).roundToInt()}%",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = c.textTertiary,
                                        modifier = Modifier.width(34.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 2. 学习与分组
                    SettingsSectionCard(title = "学习与分组") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("词库范围", fontSize = 13.5.sp, color = c.textPrimary)
                            GoziSlidingSegmentedControl(
                                options = listOf("all" to "全部", "4" to "四级", "6" to "六级"),
                                selectedKey = deck,
                                onSelect = onSelectDeck,
                                compact = true,
                                pillRadius = 9.dp,
                                modifier = Modifier.width(156.dp)
                            )
                        }

                        HorizontalDivider(color = c.borderSubtle, thickness = 0.5.dp)

                        val startWord = safeGroupIdx * 20 + 1
                        val endWord = ((safeGroupIdx + 1) * 20).coerceAtMost(totalWords.coerceAtLeast(1))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("当前分组", fontSize = 13.5.sp, color = c.textPrimary)
                                    if (totalWords > 0) {
                                        Text(
                                            "第 $startWord–$endWord 词",
                                            fontSize = 11.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = c.textTertiary
                                        )
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SettingsStepChip("‹", enabled = safeGroupIdx > 0) {
                                        onChangeGroup(safeGroupIdx - 1)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(c.signalSoft)
                                            .border(1.dp, c.signal.copy(alpha = 0.35f), RoundedCornerShape(9.dp))
                                            .clickable {
                                                haptics?.tap()
                                                showGroupPicker = true
                                            }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            "第 ${safeGroupIdx + 1} / $totalGroups 组 ▾",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = c.signal
                                        )
                                    }
                                    SettingsStepChip("›", enabled = safeGroupIdx < totalGroups - 1) {
                                        onChangeGroup(safeGroupIdx + 1)
                                    }
                                }
                            }

                            if (totalGroups > 1) {
                                var sliderPos by remember(safeGroupIdx, totalGroups) {
                                    mutableFloatStateOf(safeGroupIdx.toFloat())
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Slider(
                                        value = sliderPos,
                                        onValueChange = { raw ->
                                            val idx = raw.roundToInt().coerceIn(0, totalGroups - 1)
                                            sliderPos = raw
                                            if (idx != safeGroupIdx) {
                                                onChangeGroup(idx)
                                            }
                                        },
                                        valueRange = 0f..(totalGroups - 1).toFloat(),
                                        colors = SliderDefaults.colors(
                                            thumbColor = c.signal,
                                            activeTrackColor = c.signal,
                                            inactiveTrackColor = c.bgRaised
                                        ),
                                        modifier = Modifier.fillMaxWidth().height(28.dp)
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            "第 1 组",
                                            fontSize = 10.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = c.textTertiary
                                        )
                                        Text(
                                            "拖动快速定位 · 第 $totalGroups 组",
                                            fontSize = 10.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = c.textTertiary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. 声音与触感
                    SettingsSectionCard(title = "声音与触感") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("自动朗读", fontSize = 13.5.sp, color = c.textPrimary)
                            Switch(
                                checked = autoSpeak,
                                onCheckedChange = onToggleAutoSpeak,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = c.onSignal,
                                    checkedTrackColor = c.signal
                                )
                            )
                        }

                        HorizontalDivider(color = c.borderSubtle, thickness = 0.5.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("触控反馈", fontSize = 13.5.sp, color = c.textPrimary)
                            Switch(
                                checked = hapticEnabled,
                                onCheckedChange = onToggleHaptic,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = c.onSignal,
                                    checkedTrackColor = c.signal
                                )
                            )
                        }

                        HorizontalDivider(color = c.borderSubtle, thickness = 0.5.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("交互音效", fontSize = 13.5.sp, color = c.textPrimary)
                            Switch(
                                checked = soundEnabled,
                                onCheckedChange = onToggleSound,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = c.onSignal,
                                    checkedTrackColor = c.signal
                                )
                            )
                        }
                    }

                    // 4. AI 批改
                    SettingsSectionCard(title = "AI 批改") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    haptics?.tap()
                                    onOpenGroqConfig()
                                }
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text("模型配置", fontSize = 13.5.sp, color = c.textPrimary)
                                Text(
                                    if (hasGroqKey) "${GroqGrader.providerShortName(aiBaseUrl)} · ${groqModel.substringAfterLast('/')}" else "未配置",
                                    fontSize = 11.5.sp,
                                    color = c.textTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (hasGroqKey) c.mintSoft else c.signalSoft)
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    if (hasGroqKey) "已就绪" else "去配置",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (hasGroqKey) c.mint else c.signal
                                )
                                GoziIconChevronRight(Modifier.size(12.dp), if (hasGroqKey) c.mint else c.signal)
                            }
                        }
                    }

                    // Bottom Brand Footer
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GoziBrandLogo(height = 24.dp)
                        Text(
                            text = "AI加持的英语学习工具",
                            fontSize = 11.5.sp,
                            letterSpacing = 0.5.sp,
                            color = c.textTertiary
                        )
                    }
                }
            }

            // 1-tap 5-column Group Picker Bottom Sheet
            GroupPickerSheet(
                visible = showGroupPicker,
                safeGroupIdx = safeGroupIdx,
                totalGroups = totalGroups,
                onSelectGroup = { idx ->
                    onChangeGroup(idx)
                    showGroupPicker = false
                },
                onDismiss = { showGroupPicker = false }
            )
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalGoziColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = c.textTertiary,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = c.surface,
            border = if (c.isGlass) null else BorderStroke(1.dp, c.borderSubtle),
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .goziGlassRim(RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content
            )
        }
    }
}

@Composable
private fun GroupPickerSheet(
    visible: Boolean,
    safeGroupIdx: Int,
    totalGroups: Int,
    onSelectGroup: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalGoziColors.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(140))
    ) {
        val gridState = rememberLazyGridState()
        LaunchedEffect(visible) {
            if (visible && totalGroups > 0) {
                gridState.scrollToItem((safeGroupIdx - 5).coerceAtLeast(0))
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.44f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                color = c.surfaceElevated,
                border = if (c.isGlass) null else BorderStroke(1.dp, c.borderStrong),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.66f)
                    .animateEnterExit(
                        enter = slideInVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) { it },
                        exit = slideOutVertically(tween(180)) { it }
                    )
                    .goziGlassRim(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp), elevated = true)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = adaptiveDockBottomPad())
                ) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(c.borderStrong)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("选择分组", fontSize = 16.5.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                            Text("共 $totalGroups 组 · 每组 20 词", fontSize = 11.5.sp, color = c.textTertiary)
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "第 1 组",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (safeGroupIdx == 0) c.textTertiary else c.signal,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.bgRaised)
                                    .border(1.dp, c.borderSubtle, RoundedCornerShape(8.dp))
                                    .clickable(enabled = safeGroupIdx != 0) { onSelectGroup(0) }
                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                            Text(
                                "末尾组",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (safeGroupIdx == totalGroups - 1) c.textTertiary else c.signal,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.bgRaised)
                                    .border(1.dp, c.borderSubtle, RoundedCornerShape(8.dp))
                                    .clickable(enabled = totalGroups > 1 && safeGroupIdx != totalGroups - 1) {
                                        onSelectGroup(totalGroups - 1)
                                    }
                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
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

                    HorizontalDivider(color = c.borderSubtle, thickness = 0.5.dp)

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(5),
                        state = gridState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(totalGroups) { i ->
                            val isSelected = i == safeGroupIdx
                            Box(
                                modifier = Modifier
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) c.signal else c.bgRaised)
                                    .border(
                                        1.dp,
                                        if (isSelected) c.signal else c.borderSubtle,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onSelectGroup(i) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${i + 1}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isSelected) c.onSignal else c.textPrimary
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
private fun SettingsStepChip(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val c = LocalGoziColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) c.bgRaised else Color.Transparent)
            .border(1.dp, if (enabled) c.borderStrong else c.borderSubtle, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(
            label,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) c.textPrimary else c.textTertiary
        )
    }
}

@Composable
private fun GoziPixelSplashScreen(
    isLight: Boolean,
    progress: Float,
    stageText: String
) {
    val c = LocalGoziColors.current
    val animProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "splashProgress"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bgBase)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GoziBrandLogo(height = 44.dp)
            Spacer(Modifier.height(28.dp))
            GoziPixelProgressBar(
                progress = animProgress,
                modifier = Modifier
                    .width(228.dp)
                    .height(24.dp)
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.width(228.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stageText,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    color = c.textTertiary
                )
                Text(
                    text = "${(animProgress * 100).toInt().coerceIn(0, 100)}%",
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary
                )
            }
        }
    }
}

@Composable
private fun GoziPixelProgressBar(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val c = LocalGoziColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "pixelPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pixelLeadAlpha"
    )
    Canvas(modifier = modifier) {
        val strokePx = 2.dp.toPx()
        val insetPx = 5.dp.toPx()
        val gapPx = 3.dp.toPx()
        val totalBlocks = 16

        // Crisp flat pixel outer box (fill surface + sharp border)
        drawRect(
            color = c.surface,
            topLeft = Offset.Zero,
            size = size
        )
        // Outer pixel frame (4 crisp bars leaving 1-stroke pixel corners)
        drawRect(color = c.borderStrong, topLeft = Offset(strokePx, 0f), size = Size(size.width - strokePx * 2f, strokePx))
        drawRect(color = c.borderStrong, topLeft = Offset(strokePx, size.height - strokePx), size = Size(size.width - strokePx * 2f, strokePx))
        drawRect(color = c.borderStrong, topLeft = Offset(0f, strokePx), size = Size(strokePx, size.height - strokePx * 2f))
        drawRect(color = c.borderStrong, topLeft = Offset(size.width - strokePx, strokePx), size = Size(strokePx, size.height - strokePx * 2f))

        val innerW = (size.width - insetPx * 2f).coerceAtLeast(1f)
        val innerH = (size.height - insetPx * 2f).coerceAtLeast(1f)
        val blockW = ((innerW - gapPx * (totalBlocks - 1)) / totalBlocks).coerceAtLeast(2f)
        val filledBlocks = (progress.coerceIn(0f, 1f) * totalBlocks).toInt().coerceIn(0, totalBlocks)

        for (i in 0 until totalBlocks) {
            val blockColor = when {
                i < filledBlocks -> c.signal
                i == filledBlocks && progress < 0.999f -> c.signal.copy(alpha = pulseAlpha)
                else -> c.borderSubtle
            }
            val left = insetPx + i * (blockW + gapPx)
            drawRect(
                color = blockColor,
                topLeft = Offset(left, insetPx),
                size = Size(blockW, innerH)
            )
        }
    }
}

private class PagerHapticGuard(
    var programmaticCount: Int = 0,
    var suppressedTarget: Int = -1,
    var dockDragging: Boolean = false,
    var tabAnimJob: Job? = null
)

@Stable
private class DockOverrideState {
    val progress = Animatable(0f)
    var active by mutableStateOf(false)
    var targetTab by mutableIntStateOf(-1)
}

@Composable
private fun GoziBrandLogo(
    height: Dp,
    modifier: Modifier = Modifier
) {
    val c = LocalGoziColors.current
    val fontSp = (height.value * 0.80f).sp
    Row(
        modifier = modifier.height(height),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(height * 0.34f)
                .clip(CircleShape)
                .background(c.signal)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Gozi",
                fontSize = fontSp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.6).sp,
                color = c.textPrimary
            )
            Text(
                text = "Words",
                fontSize = fontSp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                color = c.signal
            )
        }
    }
}

@Composable
private fun GoziBottomDock(
    pagerState: PagerState,
    bottomPad: Dp,
    dockOverride: DockOverrideState,
    onSelectTab: (Int) -> Unit,
    onDockDragStart: () -> Unit,
    onDockDetent: () -> Unit,
    onDockDragEnd: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalGoziColors.current
    val dragScope = rememberCoroutineScope()

    val activeTab by remember(pagerState, dockOverride) {
        derivedStateOf {
            if (dockOverride.active && dockOverride.targetTab in 0..3) {
                dockOverride.targetTab
            } else {
                (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                    .coerceIn(0f, 3f)
                    .roundToInt()
                    .coerceIn(0, 3)
            }
        }
    }

    val capsuleShape = RoundedCornerShape(999.dp)
    val glassBgBrush = remember(c.isLight) {
        if (c.isLight) {
            Brush.verticalGradient(
                listOf(
                    Color(0xFFFFFFFF).copy(alpha = 0.90f),
                    Color(0xFFF6F6F8).copy(alpha = 0.76f),
                    Color(0xFFECEEF2).copy(alpha = 0.86f)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color(0xFF28282E).copy(alpha = 0.82f),
                    Color(0xFF18181C).copy(alpha = 0.74f),
                    Color(0xFF141418).copy(alpha = 0.84f)
                )
            )
        }
    }
    val glassRimBrush = remember(c.isLight) {
        if (c.isLight) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.98f),
                    Color(0xFFD0D4DC).copy(alpha = 0.55f),
                    Color.White.copy(alpha = 0.85f)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.26f),
                    Color.White.copy(alpha = 0.06f),
                    Color.White.copy(alpha = 0.16f)
                )
            )
        }
    }
    val pillSheenBrush = remember {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.36f),
                Color.White.copy(alpha = 0.08f),
                Color.Transparent,
                Color.Black.copy(alpha = 0.14f)
            )
        )
    }
    val pillRimBrush = remember {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.62f),
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.30f)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, bottom = bottomPad + 6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .shadow(
                    elevation = if (c.isLight) 16.dp else 20.dp,
                    shape = capsuleShape,
                    ambientColor = Color.Black.copy(alpha = if (c.isLight) 0.14f else 0.65f),
                    spotColor = Color.Black.copy(alpha = if (c.isLight) 0.22f else 0.85f)
                )
                .clip(capsuleShape)
                .background(glassBgBrush)
                .border(1.25.dp, glassRimBrush, capsuleShape)
                .padding(4.dp)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val tabWidth = maxWidth / 4
                val tabWidthPx = with(LocalDensity.current) { tabWidth.toPx() }.coerceAtLeast(1f)
                val currentTabWidthPx by rememberUpdatedState(tabWidthPx)
                val latestOnSelectTab by rememberUpdatedState(onSelectTab)
                val latestOnDragStart by rememberUpdatedState(onDockDragStart)
                val latestOnDetent by rememberUpdatedState(onDockDetent)
                val latestOnDragEnd by rememberUpdatedState(onDockDragEnd)

                val dragState = remember {
                    object {
                        var dragging = false
                        var progress = 0f
                        var lastDetent = 0
                        var job: Job? = null
                    }
                }

                val draggableState = rememberDraggableState { dx ->
                    if (!dragState.dragging) {
                        val cur = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                            .coerceIn(0f, 3f)
                        dragState.dragging = true
                        dragState.progress = cur
                        dragState.lastDetent = cur.roundToInt().coerceIn(0, 3)
                        latestOnDragStart()
                    }
                    dragState.progress = (dragState.progress + dx / currentTabWidthPx).coerceIn(0f, 3f)
                    val nearest = dragState.progress.roundToInt().coerceIn(0, 3)
                    val frac = (dragState.progress - nearest).coerceIn(-0.5f, 0.5f)
                    dragState.job?.cancel()
                    dragState.job = dragScope.launch(start = CoroutineStart.UNDISPATCHED) {
                        pagerState.scrollToPage(nearest, frac)
                    }
                    if (nearest != dragState.lastDetent) {
                        dragState.lastDetent = nearest
                        latestOnDetent()
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .draggable(
                            state = draggableState,
                            orientation = Orientation.Horizontal,
                            onDragStarted = {
                                if (!dragState.dragging) {
                                    val cur = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                        .coerceIn(0f, 3f)
                                    dragState.dragging = true
                                    dragState.progress = cur
                                    dragState.lastDetent = cur.roundToInt().coerceIn(0, 3)
                                    latestOnDragStart()
                                }
                            },
                            onDragStopped = { velocity ->
                                dragState.dragging = false
                                dragState.job?.cancel()
                                dragState.job = null
                                val adjusted = when {
                                    velocity > 600f -> (dragState.progress + 0.35f).coerceIn(0f, 3f)
                                    velocity < -600f -> (dragState.progress - 0.35f).coerceIn(0f, 3f)
                                    else -> dragState.progress
                                }
                                val target = adjusted.roundToInt().coerceIn(0, 3)
                                if (target != dragState.lastDetent) {
                                    dragState.lastDetent = target
                                    latestOnDetent()
                                }
                                latestOnDragEnd(target)
                            }
                        )
                ) {
                    // Subtle glass slot divider hairlines behind the active pill
                    val dividerColor = c.textTertiary.copy(alpha = if (c.isLight) 0.22f else 0.18f)
                    for (divIdx in 1..3) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .offset(x = tabWidth * divIdx - 0.5.dp)
                                .width(1.dp)
                                .height(18.dp)
                                .background(dividerColor)
                        )
                    }

                    // Sculpted liquid-glass sliding active pill (GPU Draw phase only)
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                val p = if (dockOverride.active) {
                                    dockOverride.progress.value.coerceIn(0f, 3f)
                                } else {
                                    (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                        .coerceIn(0f, 3f)
                                }
                                translationX = tabWidthPx * p
                            }
                            .width(tabWidth)
                            .fillMaxHeight()
                            .shadow(
                                elevation = 10.dp,
                                shape = capsuleShape,
                                ambientColor = c.signal.copy(alpha = 0.36f),
                                spotColor = c.signal.copy(alpha = 0.52f)
                            )
                            .clip(capsuleShape)
                            .background(c.signal)
                            .background(pillSheenBrush)
                            .border(1.1.dp, pillRimBrush, capsuleShape)
                    )

                    Row(modifier = Modifier.fillMaxSize()) {
                        listOf("单词", "听力", "阅读", "写译").forEachIndexed { idx, label ->
                            val selected = activeTab == idx
                            val contentTint by animateColorAsState(
                                targetValue = if (selected) c.onSignal else c.textSecondary,
                                animationSpec = tween(140),
                                label = "tabTint$idx"
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(capsuleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { latestOnSelectTab(idx) },
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                when (idx) {
                                    0 -> GoziIconCards(Modifier.size(14.5.dp), contentTint)
                                    1 -> GoziIconHeadphones(Modifier.size(14.5.dp), contentTint)
                                    2 -> GoziIconBook(Modifier.size(14.5.dp), contentTint)
                                    else -> GoziIconPen(Modifier.size(14.5.dp), contentTint)
                                }
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    label,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = contentTint
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
