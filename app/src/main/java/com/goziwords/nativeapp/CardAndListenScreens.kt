package com.goziwords.nativeapp

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin

@Composable
fun CardStudyScreen(
    groupWords: List<WordItem>,
    groupIndex: Int,
    totalGroups: Int,
    studyPaper: ReadingPaper?,
    sm2States: Map<String, WordSm2State>,
    autoSpeak: Boolean,
    onGrade: (WordItem, Int) -> Unit,
    onPrevGroup: () -> Unit,
    onNextGroup: () -> Unit,
    onSpeak: (String) -> Unit,
    onOpenPaperPicker: () -> Unit,
    onExitStudyPaper: () -> Unit,
    hasPaperOccurrence: (WordItem) -> Boolean,
    onOpenWordInPaper: (WordItem) -> Unit,
    focusWord: WordItem? = null,
    onConsumedFocusWord: () -> Unit = {}
) {
    val c = LocalGoziColors.current
    val haptics = LocalGoziHaptics.current
    val dockClearance = adaptiveDockClearance()
    val queueKey = studyPaper?.id ?: groupWords

    var queue by remember(queueKey) {
        val now = System.currentTimeMillis()
        val due = groupWords.filter { val s = sm2States[it.w]; s != null && s.due in 1..now }
        val fresh = groupWords.filter { sm2States[it.w] == null }
        val later = groupWords.filter { val s = sm2States[it.w]; s != null && (s.due <= 0L || s.due > now) }
        mutableStateOf(due + fresh + later)
    }
    var qPos by remember(queueKey) { mutableIntStateOf(0) }
    var flipped by remember(queueKey) { mutableStateOf(false) }
    var sessionKnown by remember(queueKey) { mutableIntStateOf(0) }

    LaunchedEffect(focusWord, queueKey) {
        if (focusWord != null) {
            val idx = queue.indexOfFirst { it.w == focusWord.w }
            if (idx >= 0) {
                qPos = idx
                flipped = false
            }
            onConsumedFocusWord()
        }
    }

    val curWord = queue.getOrNull(qPos)

    LaunchedEffect(curWord?.w, autoSpeak) {
        if (curWord != null && autoSpeak) onSpeak(curWord.w)
    }

    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 340f),
        label = "cardFlip"
    )
    val flipScale = 1f - 0.035f * sin(Math.toRadians(rotation.toDouble())).toFloat()

    val progressFraction by animateFloatAsState(
        targetValue = if (queue.isEmpty()) 1f else (qPos.toFloat() / queue.size.toFloat()).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "groupProgress"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = dockClearance + 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Group Stepper or Paper-Core-Word Banner + 3dp Progress Line
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (studyPaper == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GroupStepperButton(enabled = groupIndex > 0, onClick = {
                            haptics?.tick()
                            onPrevGroup()
                        }) {
                            GoziIconChevronLeft(
                                Modifier.size(15.dp),
                                if (groupIndex > 0) c.textPrimary else c.textTertiary
                            )
                        }
                        GroupStepperButton(enabled = groupIndex < totalGroups - 1, onClick = {
                            haptics?.tick()
                            onNextGroup()
                        }) {
                            GoziIconChevronRight(
                                Modifier.size(15.dp),
                                if (groupIndex < totalGroups - 1) c.textPrimary else c.textTertiary
                            )
                        }
                    }

                    Text(
                        text = if (curWord != null) {
                            "第 ${groupIndex + 1}/$totalGroups 组 · ${minOf(qPos + 1, queue.size)}/${queue.size}"
                        } else {
                            "第 ${groupIndex + 1}/$totalGroups 组 · 完成"
                        },
                        color = c.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.surface)
                            .border(1.dp, c.borderSubtle, RoundedCornerShape(8.dp))
                            .clickable {
                                haptics?.tap()
                                onOpenPaperPicker()
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(c.signal)
                        )
                        Text("刷真题词", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = c.textPrimary)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surface)
                        .border(1.dp, c.signal.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(c.signal)
                        )
                        Text(
                            "${studyPaper.year}.${studyPaper.session} ${if (studyPaper.level == 4) "四级" else "六级"} 第${studyPaper.set}套 核心词 · ${minOf(qPos + 1, queue.size)}/${queue.size}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "换卷",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.signal,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(c.bgRaised)
                                .clickable {
                                haptics?.tap()
                                onOpenPaperPicker()
                            }
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(c.bgRaised)
                                .clickable {
                                    haptics?.tap()
                                    onExitStudyPaper()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            GoziIconClose(Modifier.size(11.dp), c.textSecondary)
                        }
                    }
                }
            }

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
                        .fillMaxWidth(progressFraction.coerceAtLeast(if (curWord != null) 0.03f else 1f))
                        .clip(RoundedCornerShape(999.dp))
                        .background(c.signal)
                )
            }
        }

        // Animated Card Slot (slides smoothly to next word)
        AnimatedContent(
            targetState = curWord?.w to qPos,
            transitionSpec = {
                (slideInHorizontally(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
                ) { it / 5 } + fadeIn(tween(180))) togetherWith
                    (slideOutHorizontally(animationSpec = tween(150)) { -it / 5 } + fadeOut(tween(130)))
            },
            label = "nextWordCard"
        ) {
            if (curWord == null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.borderStrong),
                    modifier = Modifier.fillMaxWidth().height(340.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(c.mint)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            if (studyPaper == null) "本组完成" else "本卷核心词完成",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.textPrimary
                        )
                        Spacer(Modifier.height(6.dp))
                        val rate = if (groupWords.isEmpty()) 100 else (sessionKnown * 100 / groupWords.size).coerceAtMost(100)
                        Text(
                            "初次掌握率 $rate%",
                            fontSize = 13.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = c.mint,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(22.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    queue = groupWords
                                    qPos = 0
                                    sessionKnown = 0
                                    flipped = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.signal)
                            ) { Text("再练一遍", color = c.onSignal, fontWeight = FontWeight.SemiBold) }
                            if (studyPaper == null && groupIndex < totalGroups - 1) {
                                OutlinedButton(
                                    onClick = onNextGroup,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, c.borderStrong)
                                ) { Text("下一组 ›", color = c.textPrimary) }
                            } else if (studyPaper != null) {
                                OutlinedButton(
                                    onClick = onOpenPaperPicker,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, c.borderStrong)
                                ) { Text("换套试卷", color = c.textPrimary) }
                            }
                        }
                    }
                }
            } else {
                val now = System.currentTimeMillis()
                val wdState = sm2States[curWord.w]
                val (statusLabel, statusDot) = when {
                    wdState == null -> "新词" to c.signal
                    wdState.due in 1..now -> "待复习" to c.warning
                    wdState.rp >= 2 && wdState.lg != 0 -> "已掌握" to c.mint
                    else -> "学习中" to c.textTertiary
                }

                // 3D Flip Card with subtle spring scale breath
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .graphicsLayer {
                            rotationY = rotation
                            scaleX = flipScale
                            scaleY = flipScale
                            cameraDistance = 14f * density
                        }
                        .clip(RoundedCornerShape(18.dp))
                        .background(c.surface)
                        .then(
                            if (flipped) {
                                Modifier.border(1.dp, c.signal, RoundedCornerShape(18.dp))
                            } else if (c.isGlass) {
                                Modifier.goziGlassRim(RoundedCornerShape(18.dp))
                            } else {
                                Modifier.border(1.dp, c.borderSubtle, RoundedCornerShape(18.dp))
                            }
                        )
                        .clickable {
                            haptics?.flip()
                            flipped = !flipped
                        }
                        .padding(18.dp)
                ) {
                    if (rotation <= 90f) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .border(1.dp, c.borderSubtle, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = if (curWord.lv == 6) "CET-6" else "CET-4",
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (curWord.lv == 6) c.warning else c.textSecondary
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(statusDot)
                                    )
                                    Text(
                                        statusLabel,
                                        fontSize = 11.sp,
                                        color = c.textSecondary
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = curWord.w,
                                    fontSize = 38.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.5).sp,
                                    color = c.textPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (curWord.p.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        curWord.p,
                                        fontSize = 15.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = c.textTertiary
                                    )
                                }
                                Spacer(Modifier.height(20.dp))
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(c.bgRaised)
                                        .border(1.dp, c.borderStrong, CircleShape)
                                        .clickable {
                                        haptics?.tick()
                                        onSpeak(curWord.w)
                                    },
                                    contentAlignment = Alignment.Center
                                ) {
                                    GoziIconSpeaker(Modifier.size(19.dp), c.textPrimary)
                                }
                            }

                            Text(
                                "轻点卡片翻面",
                                fontSize = 11.sp,
                                color = c.textTertiary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { rotationY = 180f },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    curWord.w,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = c.signal
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (hasPaperOccurrence(curWord)) {
                                        Text(
                                            "真题原文 ›",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = c.textPrimary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(c.bgRaised)
                                                .border(1.dp, c.borderSubtle, RoundedCornerShape(8.dp))
                                                .clickable {
                                                    haptics?.tap()
                                                    onOpenWordInPaper(curWord)
                                                }
                                                .padding(horizontal = 9.dp, vertical = 5.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(c.bgRaised)
                                            .border(1.dp, c.borderStrong, CircleShape)
                                            .clickable {
                                        haptics?.tick()
                                        onSpeak(curWord.w)
                                    },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        GoziIconSpeaker(Modifier.size(15.dp), c.signal)
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = curWord.m,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = c.textPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (curWord.ex.isNotBlank()) {
                                    Spacer(Modifier.height(14.dp))
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(c.bgRaised)
                                            .border(1.dp, c.borderSubtle, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = curWord.ex,
                                            fontSize = 13.5.sp,
                                            lineHeight = 19.sp,
                                            color = c.textSecondary,
                                            textAlign = TextAlign.Center,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        if (curWord.cn.isNotBlank()) {
                                            Text(
                                                text = curWord.cn,
                                                fontSize = 12.sp,
                                                color = c.textTertiary,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.fillMaxWidth()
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

        // Flip CTA or Flat Hairline SM-2 Grade Row
        if (curWord != null) {
            AnimatedContent(
                targetState = flipped,
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(
                        initialScale = 0.96f,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
                    )) togetherWith fadeOut(tween(120))
                },
                label = "gradeActionArea"
            ) { isFlipped ->
                if (!isFlipped) {
                    val btnShape = RoundedCornerShape(16.dp)
                    val tintWash = remember(c.signal, c.isLight, c.isGlass) {
                        Brush.verticalGradient(
                            listOf(
                                c.signal.copy(alpha = if (c.isLight) 0.15f else 0.22f),
                                c.signal.copy(alpha = if (c.isLight) 0.06f else 0.10f)
                            )
                        )
                    }
                    val rimBrush = remember(c.signal, c.isLight, c.isGlass) {
                        Brush.verticalGradient(
                            listOf(
                                if (c.isLight) Color.White.copy(alpha = 0.88f) else c.signal.copy(alpha = 0.45f),
                                c.signal.copy(alpha = if (c.isLight) 0.34f else 0.22f)
                            )
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(btnShape)
                            .background(c.surface)
                            .background(tintWash)
                            .border(1.dp, rimBrush, btnShape)
                            .clickable {
                                haptics?.flip()
                                flipped = true
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GoziIconFlip(
                            modifier = Modifier.size(16.dp),
                            tint = c.signal
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "翻面查看释义",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.4.sp,
                            color = c.textPrimary
                        )
                    }
                } else {
                    val curState = sm2States[curWord.w]
                    val grades = listOf(
                        Triple(0, "不认识", c.danger),
                        Triple(1, "有点难", c.warning),
                        Triple(2, "认识", c.mint),
                        Triple(3, "太简单", c.signal)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        grades.forEach { (g, title, tint) ->
                            val previewLabel = Sm2Engine.preview(curState, g).first
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.surface,
                                border = BorderStroke(1.dp, tint.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(58.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (g >= 2) haptics?.success() else haptics?.softWarn()
                                        onGrade(curWord, g)
                                        if (g >= 2) sessionKnown++
                                        if (g == 0) queue = queue + curWord
                                        qPos++
                                        flipped = false
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(tint)
                                        )
                                        Text(
                                            title,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = c.textPrimary
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        previewLabel,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = c.textTertiary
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

@Composable
private fun GroupStepperButton(
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val c = LocalGoziColors.current
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) c.surface else Color.Transparent)
            .border(1.dp, if (enabled) c.borderSubtle else Color.Transparent, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
fun ListenScreen(
    groupWords: List<WordItem>,
    groupIndex: Int,
    totalGroups: Int,
    studyPaper: ReadingPaper? = null,
    tts: TtsManager
) {
    val c = LocalGoziColors.current
    val haptics = LocalGoziHaptics.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val dockClearance = adaptiveDockClearance()
    val queueKey = studyPaper?.id ?: groupWords

    var lPos by remember(queueKey) { mutableIntStateOf(0) }
    var subMode by remember { mutableStateOf("on") } // on, blind, off
    var revealed by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(false) }
    var autoNext by remember { mutableStateOf(true) }
    var speed by remember { mutableFloatStateOf(1.0f) }
    var autoNextJob by remember { mutableStateOf<Job?>(null) }

    val cur = groupWords.getOrNull(lPos)

    fun stopPlayback() {
        autoNextJob?.cancel()
        autoNextJob = null
        playing = false
        tts.stop()
    }

    fun playAt(index: Int) {
        val wd = groupWords.getOrNull(index) ?: return
        autoNextJob?.cancel()
        autoNextJob = null
        lPos = index
        revealed = subMode == "on"
        playing = true
        tts.speak(wd.w, 0.95f * speed) {
            playing = false
            if (autoNext && groupWords.isNotEmpty()) {
                autoNextJob = scope.launch {
                    delay(650)
                    if (autoNext) {
                        val next = (lPos + 1) % groupWords.size
                        playAt(next)
                    }
                }
            }
        }
    }

    DisposableEffect(queueKey) {
        onDispose {
            autoNextJob?.cancel()
            tts.stop()
        }
    }

    LaunchedEffect(lPos) {
        if (groupWords.isNotEmpty()) listState.animateScrollToItem(lPos)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = dockClearance + 8.dp)
    ) {
        // Flat Matte Subtitle Stage with left/right swipe gesture
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(c.surface)
                .border(1.dp, c.borderSubtle, RoundedCornerShape(18.dp))
                .pointerInput(queueKey) {
                    var dragAcc = 0f
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (groupWords.isNotEmpty()) {
                                if (dragAcc < -60f) {
                                    haptics?.tick()
                                    playAt((lPos + 1) % groupWords.size)
                                } else if (dragAcc > 60f) {
                                    haptics?.tick()
                                    playAt((lPos - 1 + groupWords.size) % groupWords.size)
                                }
                            }
                            dragAcc = 0f
                        },
                        onHorizontalDrag = { _, delta -> dragAcc += delta }
                    )
                }
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .border(1.dp, c.borderSubtle, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(c.signal)
                    )
                    val headerText = if (studyPaper != null) {
                        "${studyPaper.year}.${studyPaper.session} 核心词 · ${lPos + 1}/${groupWords.size.coerceAtLeast(1)}"
                    } else {
                        "${groupIndex + 1}/$totalGroups · ${lPos + 1}/${groupWords.size.coerceAtLeast(1)}"
                    }
                    Text(
                        headerText,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = c.textSecondary
                    )
                }
                Text("左右滑动切词", fontSize = 11.sp, color = c.textTertiary)
            }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = cur?.w,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(130)) },
                    label = "listenWordStage"
                ) { _ ->
                    if (cur != null) {
                        val hideAll = subMode == "off" && !revealed
                        val blurSub = subMode == "blind" && !revealed
                        Box(contentAlignment = Alignment.Center) {
                            if (!hideAll) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = if (blurSub) Modifier.blur(10.dp) else Modifier
                                ) {
                                    Text(
                                        cur.w,
                                        fontSize = 34.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.4).sp,
                                        color = c.textPrimary,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "${cur.p}  ${cur.m}".trim(),
                                        fontSize = 14.sp,
                                        color = c.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (subMode != "on" && !revealed) {
                                OutlinedButton(
                                    onClick = { revealed = true },
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = c.bgRaised),
                                    border = BorderStroke(1.dp, c.borderStrong),
                                    shape = RoundedCornerShape(999.dp)
                                ) { Text("显示字幕", color = c.textPrimary, fontSize = 13.sp) }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Sliding Subtitle Mode Control
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            GoziSlidingSegmentedControl(
                options = listOf("on" to "字幕开", "blind" to "盲听", "off" to "字幕关"),
                selectedKey = subMode,
                onSelect = { k ->
                    subMode = k
                    revealed = k == "on"
                },
                compact = true,
                trackBg = c.surface,
                modifier = Modifier.width(234.dp)
            )
        }

        // Example sentence (respects blind/off subtitle mode!)
        if (cur != null && cur.ex.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            val hideEx = subMode == "off" && !revealed
            val blurEx = subMode == "blind" && !revealed
            if (!hideEx) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .then(if (blurEx) Modifier.blur(7.dp) else Modifier),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        cur.ex,
                        fontSize = 13.5.sp,
                        color = c.textPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (cur.cn.isNotBlank()) {
                        Text(
                            cur.cn,
                            fontSize = 12.sp,
                            color = c.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(34.dp))
            }
        }

        Spacer(Modifier.height(10.dp))

        // Transport controls (flat solid signal play circle + hairline prev/next)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(c.surface)
                    .border(1.dp, c.borderStrong, CircleShape)
                    .clickable {
                        if (groupWords.isNotEmpty()) {
                            haptics?.tick()
                            playAt((lPos - 1 + groupWords.size) % groupWords.size)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                GoziIconPrev(Modifier.size(18.dp), c.textPrimary)
            }

            Spacer(Modifier.width(22.dp))

            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(c.signal)
                    .clickable {
                        haptics?.tap()
                        if (playing || autoNextJob?.isActive == true) {
                            stopPlayback()
                        } else {
                            playAt(lPos)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (playing) {
                    GoziIconPause(Modifier.size(21.dp), c.onSignal)
                } else {
                    GoziIconPlay(Modifier.size(21.dp), c.onSignal)
                }
            }

            Spacer(Modifier.width(22.dp))

            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(c.surface)
                    .border(1.dp, c.borderStrong, CircleShape)
                    .clickable {
                        if (groupWords.isNotEmpty()) {
                            haptics?.tick()
                            playAt((lPos + 1) % groupWords.size)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                GoziIconNext(Modifier.size(18.dp), c.textPrimary)
            }
        }

        Spacer(Modifier.height(8.dp))

        // Auto-next & Speed row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = autoNext,
                onCheckedChange = {
                    autoNext = it
                    if (!it) autoNextJob?.cancel()
                },
                colors = CheckboxDefaults.colors(
                    checkedColor = c.signal,
                    checkmarkColor = c.onSignal
                )
            )
            Text(
                "连播",
                fontSize = 13.sp,
                color = c.textSecondary,
                modifier = Modifier.clickable {
                    val next = !autoNext
                    autoNext = next
                    if (!next) autoNextJob?.cancel()
                }
            )
            Spacer(Modifier.width(16.dp))
            listOf(0.75f, 1.0f, 1.25f).forEach { sp ->
                val sel = speed == sp
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) c.bgRaised else c.surface)
                        .border(1.dp, if (sel) c.signal else c.borderSubtle, RoundedCornerShape(8.dp))
                        .clickable { speed = sp }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        "${sp}x",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                        color = if (sel) c.signal else c.textSecondary
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Playlist
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(c.surface)
                .border(1.dp, c.borderSubtle, RoundedCornerShape(14.dp))
        ) {
            itemsIndexed(groupWords) { idx, wd ->
                val active = idx == lPos
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (active) c.bgRaised else Color.Transparent)
                        .clickable { playAt(idx) }
                        .padding(start = 0.dp, end = 14.dp, top = 11.dp, bottom = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(16.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (active) c.signal else Color.Transparent)
                        )
                        Spacer(Modifier.width(11.dp))
                        Text(
                            wd.w,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 14.5.sp,
                            color = if (active) c.signal else c.textPrimary
                        )
                    }
                    Text(
                        wd.m,
                        fontSize = 12.5.sp,
                        color = c.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
                HorizontalDivider(color = c.borderSubtle, thickness = 0.5.dp)
            }
        }
    }
}
