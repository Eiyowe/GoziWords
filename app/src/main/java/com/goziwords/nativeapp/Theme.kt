package com.goziwords.nativeapp

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class GoziColors(
    val isLight: Boolean,
    val isGlass: Boolean = true,
    val bgBase: Color,
    val bgRaised: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHover: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val signal: Color,
    val signalSoft: Color,
    val onSignal: Color,
    val mint: Color,
    val mintSoft: Color,
    val onMint: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val onDanger: Color
)

@Immutable
data class GoziAccent(
    val id: String,
    val name: String,
    val darkSignal: Color,
    val onDarkSignal: Color,
    val lightSignal: Color,
    val onLightSignal: Color
)

val GoziAccents: List<GoziAccent> = listOf(
    GoziAccent(
        id = "crimson",
        name = "朱红",
        darkSignal = Color(0xFFEF4444),
        onDarkSignal = Color.White,
        lightSignal = Color(0xFFD93036),
        onLightSignal = Color.White
    ),
    GoziAccent(
        id = "amber",
        name = "琥珀",
        darkSignal = Color(0xFFF59E0B),
        onDarkSignal = Color(0xFF1C1204),
        lightSignal = Color(0xFFD97706),
        onLightSignal = Color.White
    ),
    GoziAccent(
        id = "emerald",
        name = "松绿",
        darkSignal = Color(0xFF10B981),
        onDarkSignal = Color(0xFF041C13),
        lightSignal = Color(0xFF1F8A55),
        onLightSignal = Color.White
    ),
    GoziAccent(
        id = "teal",
        name = "青瓷",
        darkSignal = Color(0xFF2DD4BF),
        onDarkSignal = Color(0xFF04201C),
        lightSignal = Color(0xFF0F766E),
        onLightSignal = Color.White
    ),
    GoziAccent(
        id = "cobalt",
        name = "钴蓝",
        darkSignal = Color(0xFF38BDF8),
        onDarkSignal = Color(0xFF061320),
        lightSignal = Color(0xFF2563EB),
        onLightSignal = Color.White
    ),
    GoziAccent(
        id = "violet",
        name = "电紫",
        darkSignal = Color(0xFFA855F7),
        onDarkSignal = Color.White,
        lightSignal = Color(0xFF7C3AED),
        onLightSignal = Color.White
    ),
    GoziAccent(
        id = "rose",
        name = "绯粉",
        darkSignal = Color(0xFFFB7185),
        onDarkSignal = Color.White,
        lightSignal = Color(0xFFE11D6D),
        onLightSignal = Color.White
    ),
    GoziAccent(
        id = "indigo",
        name = "黛蓝",
        darkSignal = Color(0xFF818CF8),
        onDarkSignal = Color(0xFF0D102B),
        lightSignal = Color(0xFF4338CA),
        onLightSignal = Color.White
    ),
    GoziAccent(
        id = "bronze",
        name = "陶褐",
        darkSignal = Color(0xFFD6A276),
        onDarkSignal = Color(0xFF1F140A),
        lightSignal = Color(0xFF8C5A3C),
        onLightSignal = Color.White
    ),
    GoziAccent(
        id = "slate",
        name = "岩灰",
        darkSignal = Color(0xFF94A3B8),
        onDarkSignal = Color(0xFF0F172A),
        lightSignal = Color(0xFF475569),
        onLightSignal = Color.White
    ),
    GoziAccent(
        id = "graphite",
        name = "石墨",
        darkSignal = Color(0xFFA1A1AA),
        onDarkSignal = Color(0xFF111113),
        lightSignal = Color(0xFF52525B),
        onLightSignal = Color.White
    ),
    GoziAccent(
        id = "ink",
        name = "墨灰",
        darkSignal = Color(0xFFE4E4E7),
        onDarkSignal = Color(0xFF111113),
        lightSignal = Color(0xFF1F2024),
        onLightSignal = Color.White
    )
)

fun findGoziAccent(id: String): GoziAccent =
    GoziAccents.firstOrNull { it.id == id } ?: GoziAccents.first()

fun buildGoziColors(
    isLight: Boolean,
    accent: GoziAccent,
    isGlass: Boolean = true,
    hasBackdrop: Boolean = true
): GoziColors {
    return if (isLight) {
        val surface = if (isGlass) {
            Color(0xFFFFFFFF).copy(alpha = if (hasBackdrop) 0.72f else 0.90f)
        } else {
            Color(0xFFFFFFFF)
        }
        val surfaceElevated = if (isGlass) {
            Color(0xFFFFFFFF).copy(alpha = if (hasBackdrop) 0.86f else 0.96f)
        } else {
            Color(0xFFFFFFFF)
        }
        val bgRaised = if (isGlass) {
            Color(0xFFFFFFFF).copy(alpha = if (hasBackdrop) 0.48f else 0.70f)
        } else {
            Color(0xFFEAE8E2)
        }
        val borderSubtle = if (isGlass) {
            if (hasBackdrop) Color.White.copy(alpha = 0.68f) else Color(0x1C141411)
        } else {
            Color(0x1A141411)
        }
        val borderStrong = if (isGlass) {
            if (hasBackdrop) Color.White.copy(alpha = 0.90f) else Color(0x36141411)
        } else {
            Color(0x33141411)
        }
        GoziColors(
            isLight = true,
            isGlass = isGlass,
            bgBase = Color(0xFFF4F3EF),
            bgRaised = bgRaised,
            surface = surface,
            surfaceElevated = surfaceElevated,
            surfaceHover = if (isGlass) Color(0x12141411) else Color(0x0E141411),
            textPrimary = Color(0xFF161614),
            textSecondary = Color(0xFF52514B),
            textTertiary = Color(0xFF7F7D75),
            borderSubtle = borderSubtle,
            borderStrong = borderStrong,
            signal = accent.lightSignal,
            signalSoft = accent.lightSignal.copy(alpha = 0.12f),
            onSignal = accent.onLightSignal,
            mint = Color(0xFF1B7F56),
            mintSoft = Color(0x181B7F56),
            onMint = Color.White,
            warning = Color(0xFFB7791F),
            warningSoft = Color(0x18B7791F),
            danger = Color(0xFFD93036),
            dangerSoft = Color(0x16D93036),
            onDanger = Color.White
        )
    } else {
        val surface = if (isGlass) {
            Color(0xFF181920).copy(alpha = if (hasBackdrop) 0.56f else 0.86f)
        } else {
            Color(0xFF111113)
        }
        val surfaceElevated = if (isGlass) {
            Color(0xFF1E2028).copy(alpha = if (hasBackdrop) 0.84f else 0.94f)
        } else {
            Color(0xFF18181B)
        }
        val bgRaised = if (isGlass) {
            Color(0xFFFFFFFF).copy(alpha = if (hasBackdrop) 0.09f else 0.08f)
        } else {
            Color(0xFF17171A)
        }
        val borderSubtle = if (isGlass) {
            Color.White.copy(alpha = if (hasBackdrop) 0.16f else 0.12f)
        } else {
            Color(0x1CF2F2EE)
        }
        val borderStrong = if (isGlass) {
            Color.White.copy(alpha = if (hasBackdrop) 0.28f else 0.22f)
        } else {
            Color(0x38F2F2EE)
        }
        GoziColors(
            isLight = false,
            isGlass = isGlass,
            bgBase = Color(0xFF080809),
            bgRaised = bgRaised,
            surface = surface,
            surfaceElevated = surfaceElevated,
            surfaceHover = if (isGlass) Color(0x16FFFFFF) else Color(0x14FFFFFF),
            textPrimary = Color(0xFFF3F3EE),
            textSecondary = Color(0xFFB5B5B0),
            textTertiary = Color(0xFF767672),
            borderSubtle = borderSubtle,
            borderStrong = borderStrong,
            signal = accent.darkSignal,
            signalSoft = accent.darkSignal.copy(alpha = 0.15f),
            onSignal = accent.onDarkSignal,
            mint = Color(0xFF34D399),
            mintSoft = Color(0x1E34D399),
            onMint = Color(0xFF061B12),
            warning = Color(0xFFF59E0B),
            warningSoft = Color(0x1EF59E0B),
            danger = Color(0xFFEF4444),
            dangerSoft = Color(0x1FEF4444),
            onDanger = Color.White
        )
    }
}

@Composable
fun animateGoziColors(target: GoziColors): GoziColors {
    val spec = tween<Color>(durationMillis = 240)
    val bgBase by animateColorAsState(target.bgBase, spec, label = "bgBase")
    val bgRaised by animateColorAsState(target.bgRaised, spec, label = "bgRaised")
    val surface by animateColorAsState(target.surface, spec, label = "surface")
    val surfaceElevated by animateColorAsState(target.surfaceElevated, spec, label = "surfaceElevated")
    val textPrimary by animateColorAsState(target.textPrimary, spec, label = "textPrimary")
    val textSecondary by animateColorAsState(target.textSecondary, spec, label = "textSecondary")
    val signal by animateColorAsState(target.signal, spec, label = "signal")
    val signalSoft by animateColorAsState(target.signalSoft, spec, label = "signalSoft")
    return target.copy(
        bgBase = bgBase,
        bgRaised = bgRaised,
        surface = surface,
        surfaceElevated = surfaceElevated,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        signal = signal,
        signalSoft = signalSoft
    )
}

@Composable
fun adaptiveDockBottomPad(): Dp {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return when {
        navBottom > 32.dp -> navBottom + 4.dp
        navBottom >= 14.dp -> (navBottom - 6.dp).coerceAtLeast(12.dp)
        else -> 12.dp
    }
}

@Composable
fun adaptiveDockClearance(): Dp = 60.dp + adaptiveDockBottomPad()

@Composable
fun GoziSlidingSegmentedControl(
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    pillRadius: Dp = 999.dp,
    trackBg: Color = LocalGoziColors.current.bgRaised,
    showBorder: Boolean = true
) {
    if (options.isEmpty()) return
    val c = LocalGoziColors.current
    val haptics = LocalGoziHaptics.current
    val selectedIdx = options.indexOfFirst { it.first == selectedKey }.coerceAtLeast(0)
    val shape = RoundedCornerShape(pillRadius)
    val itemHeight = if (compact) 28.dp else 34.dp
    val pad = 3.dp

    BoxWithConstraints(
        modifier = modifier
            .clip(shape)
            .background(trackBg)
            .then(if (showBorder) Modifier.border(1.dp, c.borderSubtle, shape) else Modifier)
            .padding(pad)
            .height(itemHeight)
    ) {
        val tabWidth = maxWidth / options.size
        val indicatorOffset by animateDpAsState(
            targetValue = tabWidth * selectedIdx,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "segOffset"
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(tabWidth)
                .fillMaxHeight()
                .clip(shape)
                .background(c.signal)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            options.forEach { (key, label) ->
                val on = key == selectedKey
                val fg by animateColorAsState(
                    targetValue = if (on) c.onSignal else c.textSecondary,
                    animationSpec = tween(180),
                    label = "segFg_$key"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(shape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (key != selectedKey) haptics?.tick()
                            onSelect(key)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = if (compact) 11.5.sp else 12.5.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

val LocalGoziColors = compositionLocalOf { buildGoziColors(false, GoziAccents.first()) }

@Immutable
data class GoziBackdropConfig(
    val preset: String = "aurora",
    val glassEnabled: Boolean = true,
    val blurDp: Float = 16f,
    val dimAlpha: Float = 0.34f,
    val customBitmap: ImageBitmap? = null
)

val LocalGoziBackdrop = compositionLocalOf { GoziBackdropConfig() }

fun Modifier.goziGlassRim(shape: Shape, elevated: Boolean = false): Modifier = composed {
    val c = LocalGoziColors.current
    if (!c.isGlass) return@composed this
    val rimBrush = remember(c.isLight, elevated) {
        if (c.isLight) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (elevated) 0.96f else 0.86f),
                    Color.White.copy(alpha = 0.34f),
                    Color(0xFFD6DAE2).copy(alpha = 0.42f)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (elevated) 0.30f else 0.22f),
                    Color.White.copy(alpha = 0.06f),
                    Color.White.copy(alpha = 0.12f)
                )
            )
        }
    }
    val sheenBrush = remember(c.isLight, elevated) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (c.isLight) (if (elevated) 0.42f else 0.30f) else (if (elevated) 0.09f else 0.06f)),
                Color.Transparent
            )
        )
    }
    this
        .background(sheenBrush, shape)
        .border(1.dp, rimBrush, shape)
}

@Composable
fun GoziBackdropLayer(modifier: Modifier = Modifier) {
    val c = LocalGoziColors.current
    val bg = LocalGoziBackdrop.current
    Box(
        modifier = modifier.background(c.bgBase)
    ) {
        if (bg.preset == "custom" && bg.customBitmap != null) {
            Image(
                bitmap = bg.customBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (bg.blurDp > 0.5f) {
                            Modifier.blur(bg.blurDp.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                        } else {
                            Modifier
                        }
                    )
            )
            val scrimColor = if (c.isLight) Color(0xFFF6F5F2) else Color(0xFF0A0A0E)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor.copy(alpha = bg.dimAlpha))
            )
        } else if (bg.preset != "solid") {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val (c1, c2, c3) = when (bg.preset) {
                    "mist" -> if (c.isLight) {
                        Triple(
                            Color(0xFF34D399).copy(alpha = 0.24f),
                            Color(0xFF60A5FA).copy(alpha = 0.22f),
                            Color(0xFFCBD5E1).copy(alpha = 0.30f)
                        )
                    } else {
                        Triple(
                            Color(0xFF10B981).copy(alpha = 0.22f),
                            Color(0xFF38BDF8).copy(alpha = 0.20f),
                            Color(0xFF334155).copy(alpha = 0.26f)
                        )
                    }
                    "dusk" -> if (c.isLight) {
                        Triple(
                            Color(0xFFF59E0B).copy(alpha = 0.24f),
                            Color(0xFFFB7185).copy(alpha = 0.24f),
                            Color(0xFF818CF8).copy(alpha = 0.20f)
                        )
                    } else {
                        Triple(
                            Color(0xFFEA580C).copy(alpha = 0.22f),
                            Color(0xFFE11D48).copy(alpha = 0.22f),
                            Color(0xFF4F46E5).copy(alpha = 0.24f)
                        )
                    }
                    else -> if (c.isLight) { // "aurora"
                        Triple(
                            c.signal.copy(alpha = 0.24f),
                            Color(0xFF38BDF8).copy(alpha = 0.24f),
                            Color(0xFFA855F7).copy(alpha = 0.20f)
                        )
                    } else {
                        Triple(
                            c.signal.copy(alpha = 0.24f),
                            Color(0xFF0EA5E9).copy(alpha = 0.22f),
                            Color(0xFF9333EA).copy(alpha = 0.22f)
                        )
                    }
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(c1, Color.Transparent),
                        center = Offset(w * 0.85f, h * 0.14f),
                        radius = w * 0.85f
                    ),
                    radius = w * 0.85f,
                    center = Offset(w * 0.85f, h * 0.14f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(c2, Color.Transparent),
                        center = Offset(w * 0.12f, h * 0.48f),
                        radius = w * 0.90f
                    ),
                    radius = w * 0.90f,
                    center = Offset(w * 0.12f, h * 0.48f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(c3, Color.Transparent),
                        center = Offset(w * 0.78f, h * 0.86f),
                        radius = w * 0.88f
                    ),
                    radius = w * 0.88f,
                    center = Offset(w * 0.78f, h * 0.86f)
                )
            }
        }
    }
}
