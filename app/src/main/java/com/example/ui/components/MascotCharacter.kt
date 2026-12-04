package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.CompanionMood
import com.example.ui.theme.MascotBodyCream
import com.example.ui.theme.MascotBodyOutline
import com.example.ui.theme.MascotCheekPink
import com.example.ui.theme.MascotFeatureInk
import com.example.ui.theme.MascotLeafDark
import com.example.ui.theme.MascotLeafLight
import com.example.ui.theme.MascotSparkle

/**
 * Original Sprout companion character rendered cleanly in Compose Canvas
 * with 6 animated expressions: IDLE, HAPPY, THINKING, DISAPPOINTED, SLEEPING, CELEBRATING.
 */
@Composable
fun SproutMascot(
    mood: CompanionMood,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    contentDesc: String = "Sprout study companion feeling ${mood.name.lowercase()}"
) {
    val transition = rememberInfiniteTransition(label = "sprout_motion")

    val bobOffset by transition.animateFloat(
        initialValue = -0.025f,
        targetValue = when (mood) {
            CompanionMood.CELEBRATING -> 0.055f
            CompanionMood.HAPPY -> 0.035f
            CompanionMood.SLEEPING -> 0.012f
            else -> 0.025f
        },
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mood) {
                    CompanionMood.CELEBRATING -> 650
                    CompanionMood.SLEEPING -> 2200
                    else -> 1500
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bob"
    )

    val leafSway by transition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (mood == CompanionMood.CELEBRATING) 700 else 1800,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "leaf_sway"
    )

    val floatPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "phase"
    )

    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w * 0.5f
            val bodyCenterY = h * (0.61f - bobOffset)

            // Soft ground shadow
            drawOval(
                color = Color(0x142E7D5B),
                topLeft = Offset(w * 0.25f, h * 0.87f),
                size = Size(w * 0.5f, h * 0.07f)
            )

            // Stem & Leaves (droop slightly when disappointed or sleeping)
            val stemBase = Offset(cx, bodyCenterY - h * 0.22f)
            val droopAngle = when (mood) {
                CompanionMood.DISAPPOINTED -> 18f
                CompanionMood.SLEEPING -> 10f
                CompanionMood.THINKING -> -8f
                else -> 0f
            }

            // Left leaf
            rotate(degrees = -26f + leafSway - droopAngle, pivot = stemBase) {
                val leftLeaf = Path().apply {
                    moveTo(stemBase.x, stemBase.y)
                    cubicTo(
                        stemBase.x - w * 0.19f, stemBase.y - h * 0.03f,
                        stemBase.x - w * 0.20f, stemBase.y - h * 0.22f,
                        stemBase.x - w * 0.02f, stemBase.y - h * 0.23f
                    )
                    cubicTo(
                        stemBase.x + w * 0.04f, stemBase.y - h * 0.14f,
                        stemBase.x + w * 0.02f, stemBase.y - h * 0.04f,
                        stemBase.x, stemBase.y
                    )
                    close()
                }
                drawPath(leftLeaf, color = MascotLeafLight)
            }

            // Right leaf
            rotate(degrees = 26f + leafSway + droopAngle, pivot = stemBase) {
                val rightLeaf = Path().apply {
                    moveTo(stemBase.x, stemBase.y)
                    cubicTo(
                        stemBase.x + w * 0.19f, stemBase.y - h * 0.03f,
                        stemBase.x + w * 0.20f, stemBase.y - h * 0.22f,
                        stemBase.x + w * 0.02f, stemBase.y - h * 0.23f
                    )
                    cubicTo(
                        stemBase.x - w * 0.04f, stemBase.y - h * 0.14f,
                        stemBase.x - w * 0.02f, stemBase.y - h * 0.04f,
                        stemBase.x, stemBase.y
                    )
                    close()
                }
                drawPath(rightLeaf, color = MascotLeafDark)
            }

            // Plump rounded cream seed body
            val bodyWidth = w * 0.56f
            val bodyHeight = h * 0.50f
            val topY = bodyCenterY - bodyHeight * 0.48f
            val bottomY = bodyCenterY + bodyHeight * 0.52f

            val bodyPath = Path().apply {
                moveTo(cx, topY)
                cubicTo(
                    cx + bodyWidth * 0.26f, topY + bodyHeight * 0.06f,
                    cx + bodyWidth * 0.52f, bodyCenterY - bodyHeight * 0.05f,
                    cx + bodyWidth * 0.50f, bodyCenterY + bodyHeight * 0.18f
                )
                cubicTo(
                    cx + bodyWidth * 0.48f, bottomY,
                    cx + bodyWidth * 0.22f, bottomY,
                    cx, bottomY
                )
                cubicTo(
                    cx - bodyWidth * 0.22f, bottomY,
                    cx - bodyWidth * 0.48f, bottomY,
                    cx - bodyWidth * 0.50f, bodyCenterY + bodyHeight * 0.18f
                )
                cubicTo(
                    cx - bodyWidth * 0.52f, bodyCenterY - bodyHeight * 0.05f,
                    cx - bodyWidth * 0.26f, topY + bodyHeight * 0.06f,
                    cx, topY
                )
                close()
            }

            drawPath(path = bodyPath, color = MascotBodyCream)
            drawPath(
                path = bodyPath,
                color = MascotBodyOutline,
                style = Stroke(width = w * 0.018f)
            )

            // Rosy cheeks
            val cheekY = bodyCenterY + h * 0.075f
            val cheekAlpha = if (mood == CompanionMood.DISAPPOINTED) 0.35f else 0.75f
            drawOval(
                color = MascotCheekPink.copy(alpha = cheekAlpha),
                topLeft = Offset(cx - w * 0.19f, cheekY - h * 0.025f),
                size = Size(w * 0.08f, h * 0.05f)
            )
            drawOval(
                color = MascotCheekPink.copy(alpha = cheekAlpha),
                topLeft = Offset(cx + w * 0.11f, cheekY - h * 0.025f),
                size = Size(w * 0.08f, h * 0.05f)
            )

            // Facial expression
            drawExpression(
                mood = mood,
                cx = cx,
                cy = bodyCenterY + h * 0.02f,
                w = w,
                h = h,
                floatPhase = floatPhase
            )
        }
    }
}

private fun DrawScope.drawExpression(
    mood: CompanionMood,
    cx: Float,
    cy: Float,
    w: Float,
    h: Float,
    floatPhase: Float
) {
    val strokeW = w * 0.024f
    val eyeDx = w * 0.095f
    val eyeY = cy - h * 0.015f
    val mouthY = cy + h * 0.06f

    when (mood) {
        CompanionMood.IDLE -> {
            // Calm dot eyes
            drawCircle(MascotFeatureInk, radius = w * 0.025f, center = Offset(cx - eyeDx, eyeY))
            drawCircle(MascotFeatureInk, radius = w * 0.025f, center = Offset(cx + eyeDx, eyeY))
            // Soft smile
            val smile = Path().apply {
                moveTo(cx - w * 0.045f, mouthY)
                quadraticTo(cx, mouthY + h * 0.038f, cx + w * 0.045f, mouthY)
            }
            drawPath(smile, color = MascotFeatureInk, style = Stroke(strokeW, cap = StrokeCap.Round))
        }

        CompanionMood.HAPPY -> {
            // Happy upward arches ^ ^
            listOf(-eyeDx, eyeDx).forEach { dx ->
                val arch = Path().apply {
                    moveTo(cx + dx - w * 0.032f, eyeY + h * 0.01f)
                    quadraticTo(cx + dx, eyeY - h * 0.03f, cx + dx + w * 0.032f, eyeY + h * 0.01f)
                }
                drawPath(arch, color = MascotFeatureInk, style = Stroke(strokeW, cap = StrokeCap.Round))
            }
            // Cheerful open smile
            val openSmile = Path().apply {
                moveTo(cx - w * 0.052f, mouthY - h * 0.005f)
                quadraticTo(cx, mouthY + h * 0.055f, cx + w * 0.052f, mouthY - h * 0.005f)
                close()
            }
            drawPath(openSmile, color = MascotFeatureInk)
        }

        CompanionMood.THINKING -> {
            // Eyes glancing up-right
            drawCircle(
                MascotFeatureInk,
                radius = w * 0.024f,
                center = Offset(cx - eyeDx + w * 0.012f, eyeY - h * 0.01f)
            )
            drawCircle(
                MascotFeatureInk,
                radius = w * 0.024f,
                center = Offset(cx + eyeDx + w * 0.012f, eyeY - h * 0.01f)
            )
            // Tiny thoughtful 'o' mouth
            drawCircle(
                color = MascotFeatureInk,
                radius = w * 0.018f,
                center = Offset(cx + w * 0.012f, mouthY + h * 0.01f),
                style = Stroke(strokeW)
            )
            // Floating thought dots
            val drift = floatPhase * h * 0.02f
            drawCircle(MascotLeafDark.copy(alpha = 0.55f), radius = w * 0.016f, center = Offset(cx + w * 0.25f, cy - h * 0.20f - drift))
            drawCircle(MascotLeafDark.copy(alpha = 0.7f), radius = w * 0.022f, center = Offset(cx + w * 0.31f, cy - h * 0.27f - drift))
            drawCircle(MascotLeafDark.copy(alpha = 0.85f), radius = w * 0.028f, center = Offset(cx + w * 0.37f, cy - h * 0.35f - drift))
        }

        CompanionMood.DISAPPOINTED -> {
            // Soft slanted brows + dot eyes
            drawCircle(MascotFeatureInk, radius = w * 0.022f, center = Offset(cx - eyeDx, eyeY + h * 0.008f))
            drawCircle(MascotFeatureInk, radius = w * 0.022f, center = Offset(cx + eyeDx, eyeY + h * 0.008f))
            drawLine(
                color = MascotFeatureInk,
                start = Offset(cx - eyeDx - w * 0.03f, eyeY - h * 0.025f),
                end = Offset(cx - eyeDx + w * 0.025f, eyeY - h * 0.012f),
                strokeWidth = strokeW * 0.8f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = MascotFeatureInk,
                start = Offset(cx + eyeDx - w * 0.025f, eyeY - h * 0.012f),
                end = Offset(cx + eyeDx + w * 0.03f, eyeY - h * 0.025f),
                strokeWidth = strokeW * 0.8f,
                cap = StrokeCap.Round
            )
            // Small gentle frown
            val frown = Path().apply {
                moveTo(cx - w * 0.04f, mouthY + h * 0.022f)
                quadraticTo(cx, mouthY - h * 0.01f, cx + w * 0.04f, mouthY + h * 0.022f)
            }
            drawPath(frown, color = MascotFeatureInk, style = Stroke(strokeW, cap = StrokeCap.Round))
        }

        CompanionMood.SLEEPING -> {
            // Peaceful closed curved eyes U U
            listOf(-eyeDx, eyeDx).forEach { dx ->
                val sleepEye = Path().apply {
                    moveTo(cx + dx - w * 0.03f, eyeY)
                    quadraticTo(cx + dx, eyeY + h * 0.028f, cx + dx + w * 0.03f, eyeY)
                }
                drawPath(sleepEye, color = MascotFeatureInk, style = Stroke(strokeW, cap = StrokeCap.Round))
            }
            // Tiny peaceful oval breath mouth
            drawOval(
                color = MascotFeatureInk,
                topLeft = Offset(cx - w * 0.016f, mouthY),
                size = Size(w * 0.032f, h * 0.022f),
                style = Stroke(strokeW * 0.8f)
            )
            // Minimalist floating Z lines
            val zDrift = floatPhase * h * 0.03f
            drawMiniZ(Offset(cx + w * 0.25f, cy - h * 0.20f - zDrift), w * 0.045f, strokeW * 0.7f)
            drawMiniZ(Offset(cx + w * 0.34f, cy - h * 0.30f - zDrift), w * 0.06f, strokeW * 0.8f)
        }

        CompanionMood.CELEBRATING -> {
            // Bright happy eyes + beaming smile + golden sparkles
            listOf(-eyeDx, eyeDx).forEach { dx ->
                val arch = Path().apply {
                    moveTo(cx + dx - w * 0.034f, eyeY + h * 0.01f)
                    quadraticTo(cx + dx, eyeY - h * 0.032f, cx + dx + w * 0.034f, eyeY + h * 0.01f)
                }
                drawPath(arch, color = MascotFeatureInk, style = Stroke(strokeW, cap = StrokeCap.Round))
            }
            val beam = Path().apply {
                moveTo(cx - w * 0.06f, mouthY - h * 0.008f)
                quadraticTo(cx, mouthY + h * 0.065f, cx + w * 0.06f, mouthY - h * 0.008f)
                close()
            }
            drawPath(beam, color = MascotFeatureInk)

            // Sparkle stars
            val pulse = 0.75f + floatPhase * 0.35f
            drawSparkle(Offset(cx - w * 0.34f, cy - h * 0.25f), w * 0.042f * pulse, MascotSparkle)
            drawSparkle(Offset(cx + w * 0.35f, cy - h * 0.22f), w * 0.048f * pulse, MascotSparkle)
            drawSparkle(Offset(cx + w * 0.26f, cy - h * 0.39f), w * 0.03f * pulse, MascotLeafLight)
        }
    }
}

private fun DrawScope.drawMiniZ(origin: Offset, size: Float, strokeWidth: Float) {
    val path = Path().apply {
        moveTo(origin.x, origin.y)
        lineTo(origin.x + size, origin.y)
        lineTo(origin.x, origin.y + size)
        lineTo(origin.x + size, origin.y + size)
    }
    drawPath(
        path = path,
        color = MascotLeafDark.copy(alpha = 0.75f),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawSparkle(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color = color)
}
