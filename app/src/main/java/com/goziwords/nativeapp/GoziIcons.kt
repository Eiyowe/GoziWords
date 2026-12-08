package com.goziwords.nativeapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GoziIconSpeaker(modifier: Modifier = Modifier.size(18.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val body = Path().apply {
            moveTo(w * 0.16f, h * 0.38f)
            lineTo(w * 0.34f, h * 0.38f)
            lineTo(w * 0.54f, h * 0.20f)
            lineTo(w * 0.54f, h * 0.80f)
            lineTo(w * 0.34f, h * 0.62f)
            lineTo(w * 0.16f, h * 0.62f)
            close()
        }
        drawPath(body, color = tint, style = stroke)
        drawArc(
            color = tint,
            startAngle = -42f,
            sweepAngle = 84f,
            useCenter = false,
            topLeft = Offset(w * 0.50f, h * 0.31f),
            size = Size(w * 0.22f, h * 0.38f),
            style = stroke
        )
        drawArc(
            color = tint,
            startAngle = -48f,
            sweepAngle = 96f,
            useCenter = false,
            topLeft = Offset(w * 0.54f, h * 0.17f),
            size = Size(w * 0.34f, h * 0.66f),
            style = stroke
        )
    }
}

@Composable
fun GoziIconSettings(modifier: Modifier = Modifier.size(18.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawCircle(color = tint, radius = w * 0.16f, center = Offset(cx, cy), style = stroke)
        val innerR = w * 0.31f
        val outerR = w * 0.43f
        for (i in 0 until 8) {
            val angle = i * (PI / 4.0)
            drawLine(
                color = tint,
                start = Offset((cx + cos(angle) * innerR).toFloat(), (cy + sin(angle) * innerR).toFloat()),
                end = Offset((cx + cos(angle) * outerR).toFloat(), (cy + sin(angle) * outerR).toFloat()),
                strokeWidth = w * 0.105f,
                cap = StrokeCap.Round
            )
        }
        drawCircle(color = tint, radius = w * 0.32f, center = Offset(cx, cy), style = stroke)
    }
}

@Composable
fun GoziIconPalette(modifier: Modifier = Modifier.size(18.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawArc(
            color = tint,
            startAngle = 35f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(w * 0.12f, h * 0.12f),
            size = Size(w * 0.76f, h * 0.76f),
            style = stroke
        )
        drawCircle(color = tint, radius = w * 0.065f, center = Offset(w * 0.35f, h * 0.36f))
        drawCircle(color = tint, radius = w * 0.065f, center = Offset(w * 0.56f, h * 0.29f))
        drawCircle(color = tint, radius = w * 0.065f, center = Offset(w * 0.69f, h * 0.46f))
        drawCircle(color = tint, radius = w * 0.08f, center = Offset(w * 0.36f, h * 0.61f))
    }
}

@Composable
fun GoziIconSearch(modifier: Modifier = Modifier.size(16.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.105f, cap = StrokeCap.Round)
        drawCircle(color = tint, radius = w * 0.28f, center = Offset(w * 0.42f, h * 0.42f), style = stroke)
        drawLine(
            color = tint,
            start = Offset(w * 0.63f, h * 0.63f),
            end = Offset(w * 0.86f, h * 0.86f),
            strokeWidth = w * 0.11f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun GoziIconClose(modifier: Modifier = Modifier.size(16.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.115f
        drawLine(tint, Offset(w * 0.24f, h * 0.24f), Offset(w * 0.76f, h * 0.76f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.76f, h * 0.24f), Offset(w * 0.24f, h * 0.76f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
fun GoziIconPrev(modifier: Modifier = Modifier.size(18.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawLine(tint, Offset(w * 0.24f, h * 0.24f), Offset(w * 0.24f, h * 0.76f), strokeWidth = w * 0.11f, cap = StrokeCap.Round)
        val tri = Path().apply {
            moveTo(w * 0.78f, h * 0.23f)
            lineTo(w * 0.37f, h * 0.50f)
            lineTo(w * 0.78f, h * 0.77f)
            close()
        }
        drawPath(tri, color = tint)
    }
}

@Composable
fun GoziIconNext(modifier: Modifier = Modifier.size(18.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawLine(tint, Offset(w * 0.76f, h * 0.24f), Offset(w * 0.76f, h * 0.76f), strokeWidth = w * 0.11f, cap = StrokeCap.Round)
        val tri = Path().apply {
            moveTo(w * 0.22f, h * 0.23f)
            lineTo(w * 0.63f, h * 0.50f)
            lineTo(w * 0.22f, h * 0.77f)
            close()
        }
        drawPath(tri, color = tint)
    }
}

@Composable
fun GoziIconPlay(modifier: Modifier = Modifier.size(22.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val tri = Path().apply {
            moveTo(w * 0.30f, h * 0.20f)
            lineTo(w * 0.80f, h * 0.50f)
            lineTo(w * 0.30f, h * 0.80f)
            close()
        }
        drawPath(tri, color = tint)
    }
}

@Composable
fun GoziIconPause(modifier: Modifier = Modifier.size(22.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val barW = w * 0.18f
        val radius = CornerRadius(w * 0.06f, w * 0.06f)
        drawRoundRect(tint, topLeft = Offset(w * 0.24f, h * 0.22f), size = Size(barW, h * 0.56f), cornerRadius = radius)
        drawRoundRect(tint, topLeft = Offset(w * 0.58f, h * 0.22f), size = Size(barW, h * 0.56f), cornerRadius = radius)
    }
}

@Composable
fun GoziIconCards(modifier: Modifier = Modifier.size(18.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.15f, h * 0.24f),
            size = Size(w * 0.56f, h * 0.62f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
            style = stroke
        )
        val backCard = Path().apply {
            moveTo(w * 0.32f, h * 0.24f)
            lineTo(w * 0.32f, h * 0.14f)
            lineTo(w * 0.85f, h * 0.14f)
            lineTo(w * 0.85f, h * 0.72f)
            lineTo(w * 0.71f, h * 0.72f)
        }
        drawPath(backCard, color = tint, style = stroke)
    }
}

@Composable
fun GoziIconHeadphones(modifier: Modifier = Modifier.size(18.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.16f, h * 0.16f),
            size = Size(w * 0.68f, h * 0.68f),
            style = stroke
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.13f, h * 0.50f),
            size = Size(w * 0.18f, h * 0.32f),
            cornerRadius = CornerRadius(w * 0.07f, w * 0.07f),
            style = stroke
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.69f, h * 0.50f),
            size = Size(w * 0.18f, h * 0.32f),
            cornerRadius = CornerRadius(w * 0.07f, w * 0.07f),
            style = stroke
        )
    }
}

@Composable
fun GoziIconBook(modifier: Modifier = Modifier.size(18.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(w * 0.50f, h * 0.25f)
            lineTo(w * 0.50f, h * 0.82f)
            moveTo(w * 0.50f, h * 0.25f)
            quadraticTo(w * 0.32f, h * 0.17f, w * 0.14f, h * 0.22f)
            lineTo(w * 0.14f, h * 0.77f)
            quadraticTo(w * 0.32f, h * 0.72f, w * 0.50f, h * 0.82f)
            moveTo(w * 0.50f, h * 0.25f)
            quadraticTo(w * 0.68f, h * 0.17f, w * 0.86f, h * 0.22f)
            lineTo(w * 0.86f, h * 0.77f)
            quadraticTo(w * 0.68f, h * 0.72f, w * 0.50f, h * 0.82f)
        }
        drawPath(path, color = tint, style = stroke)
    }
}

@Composable
fun GoziIconChevronLeft(modifier: Modifier = Modifier.size(16.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.64f, h * 0.22f)
            lineTo(w * 0.34f, h * 0.50f)
            lineTo(w * 0.64f, h * 0.78f)
        }
        drawPath(path, color = tint, style = Stroke(width = w * 0.115f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun GoziIconChevronRight(modifier: Modifier = Modifier.size(16.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.36f, h * 0.22f)
            lineTo(w * 0.66f, h * 0.50f)
            lineTo(w * 0.36f, h * 0.78f)
        }
        drawPath(path, color = tint, style = Stroke(width = w * 0.115f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun GoziIconCheck(modifier: Modifier = Modifier.size(15.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.20f, h * 0.52f)
            lineTo(w * 0.42f, h * 0.74f)
            lineTo(w * 0.82f, h * 0.28f)
        }
        drawPath(path, color = tint, style = Stroke(width = w * 0.125f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun GoziIconPen(modifier: Modifier = Modifier.size(18.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val body = Path().apply {
            moveTo(w * 0.67f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.33f)
            lineTo(w * 0.36f, h * 0.81f)
            lineTo(w * 0.17f, h * 0.85f)
            lineTo(w * 0.21f, h * 0.66f)
            close()
        }
        drawPath(body, color = tint, style = stroke)
        drawLine(
            color = tint,
            start = Offset(w * 0.56f, h * 0.27f),
            end = Offset(w * 0.73f, h * 0.44f),
            strokeWidth = w * 0.095f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.48f, h * 0.85f),
            end = Offset(w * 0.86f, h * 0.85f),
            strokeWidth = w * 0.095f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun GoziIconSparkle(modifier: Modifier = Modifier.size(16.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val star = Path().apply {
            moveTo(w * 0.50f, h * 0.10f)
            quadraticTo(w * 0.52f, h * 0.48f, w * 0.90f, h * 0.50f)
            quadraticTo(w * 0.52f, h * 0.52f, w * 0.50f, h * 0.90f)
            quadraticTo(w * 0.48f, h * 0.52f, w * 0.10f, h * 0.50f)
            quadraticTo(w * 0.48f, h * 0.48f, w * 0.50f, h * 0.10f)
            close()
        }
        drawPath(star, color = tint)
    }
}

@Composable
fun GoziIconCamera(modifier: Modifier = Modifier.size(16.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.12f, h * 0.28f),
            size = Size(w * 0.76f, h * 0.54f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = stroke
        )
        val topHump = Path().apply {
            moveTo(w * 0.34f, h * 0.28f)
            lineTo(w * 0.40f, h * 0.17f)
            lineTo(w * 0.60f, h * 0.17f)
            lineTo(w * 0.66f, h * 0.28f)
        }
        drawPath(topHump, color = tint, style = stroke)
        drawCircle(
            color = tint,
            radius = w * 0.15f,
            center = Offset(w * 0.50f, h * 0.55f),
            style = stroke
        )
    }
}

@Composable
fun GoziIconImage(modifier: Modifier = Modifier.size(16.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.14f, h * 0.18f),
            size = Size(w * 0.72f, h * 0.64f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = stroke
        )
        drawCircle(color = tint, radius = w * 0.065f, center = Offset(w * 0.34f, h * 0.38f))
        val hills = Path().apply {
            moveTo(w * 0.18f, h * 0.72f)
            lineTo(w * 0.42f, h * 0.50f)
            lineTo(w * 0.58f, h * 0.64f)
            lineTo(w * 0.70f, h * 0.52f)
            lineTo(w * 0.84f, h * 0.72f)
        }
        drawPath(hills, color = tint, style = stroke)
    }
}

@Composable
fun GoziIconFlip(modifier: Modifier = Modifier.size(16.dp), tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val topArc = Path().apply {
            moveTo(w * 0.22f, h * 0.44f)
            cubicTo(w * 0.28f, h * 0.20f, w * 0.68f, h * 0.18f, w * 0.78f, h * 0.40f)
            moveTo(w * 0.66f, h * 0.38f)
            lineTo(w * 0.79f, h * 0.42f)
            lineTo(w * 0.81f, h * 0.28f)
        }
        val bottomArc = Path().apply {
            moveTo(w * 0.78f, h * 0.56f)
            cubicTo(w * 0.72f, h * 0.80f, w * 0.32f, h * 0.82f, w * 0.22f, h * 0.60f)
            moveTo(w * 0.34f, h * 0.62f)
            lineTo(w * 0.21f, h * 0.58f)
            lineTo(w * 0.19f, h * 0.72f)
        }
        drawPath(topArc, color = tint, style = stroke)
        drawPath(bottomArc, color = tint, style = stroke)
    }
}
