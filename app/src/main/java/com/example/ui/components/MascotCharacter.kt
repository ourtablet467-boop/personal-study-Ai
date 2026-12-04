package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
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

@Stable
data class NovaAnimationState(
    val bobOffset: Float,
    val leafSway: Float,
    val floatPhase: Float,
    val isBlinking: Boolean
)

@Composable
fun rememberNovaAnimationState(
    mood: CompanionMood,
    reducedMotion: Boolean
): NovaAnimationState {
    if (reducedMotion) {
        return NovaAnimationState(
            bobOffset = 0f,
            leafSway = 0f,
            floatPhase = 0.5f,
            isBlinking = false
        )
    }

    val transition = rememberInfiniteTransition(label = "nova_motion")

    val bobOffset by transition.animateFloat(
        initialValue = -0.022f,
        targetValue = when (mood) {
            CompanionMood.CELEBRATING -> 0.055f
            CompanionMood.MOTIVATING -> 0.042f
            CompanionMood.HAPPY -> 0.032f
            CompanionMood.FOCUSED -> 0.014f
            CompanionMood.SLEEPING -> 0.01f
            else -> 0.022f
        },
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mood) {
                    CompanionMood.CELEBRATING -> 620
                    CompanionMood.MOTIVATING -> 760
                    CompanionMood.SLEEPING -> 2400
                    CompanionMood.FOCUSED -> 2000
                    else -> 1500
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "nova_bob"
    )

    val leafSway by transition.animateFloat(
        initialValue = -4.5f,
        targetValue = 4.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mood) {
                    CompanionMood.CELEBRATING, CompanionMood.MOTIVATING -> 700
                    CompanionMood.WORRIED -> 480
                    else -> 1850
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "nova_leaf_sway"
    )

    val floatPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "nova_phase"
    )

    val blinkCycle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "nova_blink"
    )

    val isBlinking = blinkCycle in 0.93f..0.975f &&
        mood != CompanionMood.SLEEPING &&
        mood != CompanionMood.HAPPY &&
        mood != CompanionMood.CELEBRATING

    return NovaAnimationState(
        bobOffset = bobOffset,
        leafSway = leafSway,
        floatPhase = floatPhase,
        isBlinking = isBlinking
    )
}

/**
 * NOVA — original Sprout AI study companion rendered in Compose Canvas
 * with 9 expressive animated states and reduced-motion accessibility support.
 */
@Composable
fun SproutMascot(
    mood: CompanionMood,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    reducedMotion: Boolean = false,
    companionName: String = "NOVA",
    contentDesc: String = "$companionName study companion feeling ${mood.name.lowercase()}"
) {
    val anim = rememberNovaAnimationState(mood = mood, reducedMotion = reducedMotion)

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
            val bodyCenterY = h * (0.61f - anim.bobOffset)

            // Mood aura for FOCUSED / MOTIVATING / CELEBRATING
            when (mood) {
                CompanionMood.FOCUSED -> {
                    drawCircle(
                        color = MascotLeafLight.copy(alpha = 0.14f),
                        radius = w * 0.42f,
                        center = Offset(cx, bodyCenterY)
                    )
                }
                CompanionMood.MOTIVATING -> {
                    val pulse = 0.39f + anim.floatPhase * 0.05f
                    drawCircle(
                        color = MascotSparkle.copy(alpha = 0.16f),
                        radius = w * pulse,
                        center = Offset(cx, bodyCenterY)
                    )
                }
                CompanionMood.CELEBRATING -> {
                    drawCircle(
                        color = MascotSparkle.copy(alpha = 0.14f),
                        radius = w * 0.43f,
                        center = Offset(cx, bodyCenterY)
                    )
                }
                else -> Unit
            }

            // Soft ground shadow
            drawOval(
                color = Color(0x182E7D5B),
                topLeft = Offset(w * 0.24f, h * 0.88f),
                size = Size(w * 0.52f, h * 0.065f)
            )

            // Twin sprouting crest leaves
            val stemBase = Offset(cx, bodyCenterY - h * 0.22f)
            val droopAngle = when (mood) {
                CompanionMood.DISAPPOINTED -> 20f
                CompanionMood.WORRIED -> 13f
                CompanionMood.SLEEPING -> 10f
                CompanionMood.THINKING -> -8f
                CompanionMood.MOTIVATING -> -10f
                else -> 0f
            }

            rotate(degrees = -26f + anim.leafSway - droopAngle, pivot = stemBase) {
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

            rotate(degrees = 26f + anim.leafSway + droopAngle, pivot = stemBase) {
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

            // Rounded NOVA study-creature silhouette
            val bodyWidth = w * 0.58f
            val bodyHeight = h * 0.51f
            val topY = bodyCenterY - bodyHeight * 0.48f
            val bottomY = bodyCenterY + bodyHeight * 0.52f

            val bodyPath = Path().apply {
                moveTo(cx, topY)
                cubicTo(
                    cx + bodyWidth * 0.28f, topY + bodyHeight * 0.05f,
                    cx + bodyWidth * 0.53f, bodyCenterY - bodyHeight * 0.05f,
                    cx + bodyWidth * 0.50f, bodyCenterY + bodyHeight * 0.20f
                )
                cubicTo(
                    cx + bodyWidth * 0.47f, bottomY,
                    cx + bodyWidth * 0.22f, bottomY,
                    cx, bottomY
                )
                cubicTo(
                    cx - bodyWidth * 0.22f, bottomY,
                    cx - bodyWidth * 0.47f, bottomY,
                    cx - bodyWidth * 0.50f, bodyCenterY + bodyHeight * 0.20f
                )
                cubicTo(
                    cx - bodyWidth * 0.53f, bodyCenterY - bodyHeight * 0.05f,
                    cx - bodyWidth * 0.28f, topY + bodyHeight * 0.05f,
                    cx, topY
                )
                close()
            }

            drawPath(path = bodyPath, color = MascotBodyCream)
            drawPath(
                path = bodyPath,
                color = MascotBodyOutline,
                style = Stroke(width = w * 0.020f)
            )

            // Signature soft leaf-green chest collar / scarf accent
            val collarPath = Path().apply {
                moveTo(cx - bodyWidth * 0.30f, bodyCenterY + bodyHeight * 0.27f)
                quadraticTo(
                    cx,
                    bodyCenterY + bodyHeight * 0.38f,
                    cx + bodyWidth * 0.30f,
                    bodyCenterY + bodyHeight * 0.27f
                )
            }
            drawPath(
                path = collarPath,
                color = MascotLeafDark.copy(alpha = 0.28f),
                style = Stroke(width = w * 0.022f, cap = StrokeCap.Round)
            )

            // Rosy cheeks
            val cheekY = bodyCenterY + h * 0.075f
            val cheekAlpha = when (mood) {
                CompanionMood.DISAPPOINTED, CompanionMood.WORRIED -> 0.30f
                CompanionMood.MOTIVATING, CompanionMood.CELEBRATING -> 0.85f
                else -> 0.72f
            }
            drawOval(
                color = MascotCheekPink.copy(alpha = cheekAlpha),
                topLeft = Offset(cx - w * 0.195f, cheekY - h * 0.024f),
                size = Size(w * 0.082f, h * 0.048f)
            )
            drawOval(
                color = MascotCheekPink.copy(alpha = cheekAlpha),
                topLeft = Offset(cx + w * 0.113f, cheekY - h * 0.024f),
                size = Size(w * 0.082f, h * 0.048f)
            )

            drawNovaExpression(
                mood = mood,
                cx = cx,
                cy = bodyCenterY + h * 0.015f,
                w = w,
                h = h,
                floatPhase = anim.floatPhase,
                isBlinking = anim.isBlinking
            )
        }
    }
}

private fun DrawScope.drawNovaExpression(
    mood: CompanionMood,
    cx: Float,
    cy: Float,
    w: Float,
    h: Float,
    floatPhase: Float,
    isBlinking: Boolean
) {
    val strokeW = w * 0.024f
    val eyeDx = w * 0.095f
    val eyeY = cy - h * 0.016f
    val mouthY = cy + h * 0.056f

    if (isBlinking) {
        listOf(-eyeDx, eyeDx).forEach { dx ->
            drawLine(
                color = MascotFeatureInk,
                start = Offset(cx + dx - w * 0.028f, eyeY),
                end = Offset(cx + dx + w * 0.028f, eyeY),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }
        val gentleSmile = Path().apply {
            moveTo(cx - w * 0.04f, mouthY)
            quadraticTo(cx, mouthY + h * 0.03f, cx + w * 0.04f, mouthY)
        }
        drawPath(gentleSmile, color = MascotFeatureInk, style = Stroke(strokeW, cap = StrokeCap.Round))
        return
    }

    when (mood) {
        CompanionMood.IDLE -> {
            drawGlossyEyes(cx, eyeDx, eyeY, w * 0.028f)
            val smile = Path().apply {
                moveTo(cx - w * 0.045f, mouthY)
                quadraticTo(cx, mouthY + h * 0.038f, cx + w * 0.045f, mouthY)
            }
            drawPath(smile, color = MascotFeatureInk, style = Stroke(strokeW, cap = StrokeCap.Round))
        }

        CompanionMood.HAPPY -> {
            listOf(-eyeDx, eyeDx).forEach { dx ->
                val arch = Path().apply {
                    moveTo(cx + dx - w * 0.032f, eyeY + h * 0.01f)
                    quadraticTo(cx + dx, eyeY - h * 0.03f, cx + dx + w * 0.032f, eyeY + h * 0.01f)
                }
                drawPath(arch, color = MascotFeatureInk, style = Stroke(strokeW, cap = StrokeCap.Round))
            }
            val openSmile = Path().apply {
                moveTo(cx - w * 0.052f, mouthY - h * 0.005f)
                quadraticTo(cx, mouthY + h * 0.055f, cx + w * 0.052f, mouthY - h * 0.005f)
                close()
            }
            drawPath(openSmile, color = MascotFeatureInk)
        }

        CompanionMood.FOCUSED -> {
            // Crisp focus headband / visor band across forehead
            drawRoundRect(
                color = MascotLeafDark.copy(alpha = 0.85f),
                topLeft = Offset(cx - w * 0.16f, eyeY - h * 0.068f),
                size = Size(w * 0.32f, h * 0.028f),
                cornerRadius = CornerRadius(w * 0.014f, w * 0.014f)
            )
            // Determined glossy eyes
            drawGlossyEyes(cx, eyeDx, eyeY + h * 0.004f, w * 0.026f)
            // Determined straight confident mouth
            drawLine(
                color = MascotFeatureInk,
                start = Offset(cx - w * 0.036f, mouthY + h * 0.006f),
                end = Offset(cx + w * 0.036f, mouthY + h * 0.002f),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
            // Tiny focus badge dot on band
            drawCircle(
                color = MascotSparkle,
                radius = w * 0.014f,
                center = Offset(cx, eyeY - h * 0.054f)
            )
        }

        CompanionMood.THINKING -> {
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
            drawCircle(
                color = MascotFeatureInk,
                radius = w * 0.018f,
                center = Offset(cx + w * 0.012f, mouthY + h * 0.01f),
                style = Stroke(strokeW)
            )
            val drift = floatPhase * h * 0.02f
            drawCircle(MascotLeafDark.copy(alpha = 0.55f), radius = w * 0.016f, center = Offset(cx + w * 0.25f, cy - h * 0.20f - drift))
            drawCircle(MascotLeafDark.copy(alpha = 0.7f), radius = w * 0.022f, center = Offset(cx + w * 0.31f, cy - h * 0.27f - drift))
            drawCircle(MascotLeafDark.copy(alpha = 0.85f), radius = w * 0.028f, center = Offset(cx + w * 0.37f, cy - h * 0.35f - drift))
        }

        CompanionMood.DISAPPOINTED -> {
            drawCircle(MascotFeatureInk, radius = w * 0.022f, center = Offset(cx - eyeDx, eyeY + h * 0.008f))
            drawCircle(MascotFeatureInk, radius = w * 0.022f, center = Offset(cx + eyeDx, eyeY + h * 0.008f))
            drawLine(
                color = MascotFeatureInk,
                start = Offset(cx - eyeDx - w * 0.03f, eyeY - h * 0.026f),
                end = Offset(cx - eyeDx + w * 0.025f, eyeY - h * 0.012f),
                strokeWidth = strokeW * 0.85f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = MascotFeatureInk,
                start = Offset(cx + eyeDx - w * 0.025f, eyeY - h * 0.012f),
                end = Offset(cx + eyeDx + w * 0.03f, eyeY - h * 0.026f),
                strokeWidth = strokeW * 0.85f,
                cap = StrokeCap.Round
            )
            val frown = Path().apply {
                moveTo(cx - w * 0.04f, mouthY + h * 0.022f)
                quadraticTo(cx, mouthY - h * 0.01f, cx + w * 0.04f, mouthY + h * 0.022f)
            }
            drawPath(frown, color = MascotFeatureInk, style = Stroke(strokeW, cap = StrokeCap.Round))
        }

        CompanionMood.WORRIED -> {
            // Wide slightly concerned eyes
            drawCircle(MascotFeatureInk, radius = w * 0.026f, center = Offset(cx - eyeDx, eyeY + h * 0.004f))
            drawCircle(MascotFeatureInk, radius = w * 0.026f, center = Offset(cx + eyeDx, eyeY + h * 0.004f))
            drawCircle(Color.White, radius = w * 0.009f, center = Offset(cx - eyeDx - w * 0.007f, eyeY - h * 0.003f))
            drawCircle(Color.White, radius = w * 0.009f, center = Offset(cx + eyeDx - w * 0.007f, eyeY - h * 0.003f))
            // Raised inner worried brows
            drawLine(
                color = MascotFeatureInk,
                start = Offset(cx - eyeDx - w * 0.03f, eyeY - h * 0.014f),
                end = Offset(cx - eyeDx + w * 0.025f, eyeY - h * 0.032f),
                strokeWidth = strokeW * 0.85f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = MascotFeatureInk,
                start = Offset(cx + eyeDx - w * 0.025f, eyeY - h * 0.032f),
                end = Offset(cx + eyeDx + w * 0.03f, eyeY - h * 0.014f),
                strokeWidth = strokeW * 0.85f,
                cap = StrokeCap.Round
            )
            // Wavy concerned mouth
            val wavy = Path().apply {
                moveTo(cx - w * 0.044f, mouthY + h * 0.01f)
                quadraticTo(cx - w * 0.015f, mouthY - h * 0.012f, cx, mouthY + h * 0.01f)
                quadraticTo(cx + w * 0.015f, mouthY + h * 0.028f, cx + w * 0.044f, mouthY + h * 0.01f)
            }
            drawPath(wavy, color = MascotFeatureInk, style = Stroke(strokeW * 0.9f, cap = StrokeCap.Round))
            // Small blue-teal worry droplet
            val dropY = cy - h * 0.14f + floatPhase * h * 0.025f
            val drop = Path().apply {
                moveTo(cx + w * 0.21f, dropY - h * 0.03f)
                quadraticTo(cx + w * 0.245f, dropY + h * 0.015f, cx + w * 0.21f, dropY + h * 0.025f)
                quadraticTo(cx + w * 0.175f, dropY + h * 0.015f, cx + w * 0.21f, dropY - h * 0.03f)
                close()
            }
            drawPath(drop, color = Color(0xFF42A5F5))
        }

        CompanionMood.SLEEPING -> {
            listOf(-eyeDx, eyeDx).forEach { dx ->
                val sleepEye = Path().apply {
                    moveTo(cx + dx - w * 0.03f, eyeY)
                    quadraticTo(cx + dx, eyeY + h * 0.028f, cx + dx + w * 0.03f, eyeY)
                }
                drawPath(sleepEye, color = MascotFeatureInk, style = Stroke(strokeW, cap = StrokeCap.Round))
            }
            drawOval(
                color = MascotFeatureInk,
                topLeft = Offset(cx - w * 0.016f, mouthY),
                size = Size(w * 0.032f, h * 0.022f),
                style = Stroke(strokeW * 0.8f)
            )
            val zDrift = floatPhase * h * 0.03f
            drawMiniZ(Offset(cx + w * 0.25f, cy - h * 0.20f - zDrift), w * 0.045f, strokeW * 0.7f)
            drawMiniZ(Offset(cx + w * 0.34f, cy - h * 0.30f - zDrift), w * 0.06f, strokeW * 0.8f)
        }

        CompanionMood.CELEBRATING -> {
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

            val pulse = 0.75f + floatPhase * 0.35f
            drawSparkle(Offset(cx - w * 0.34f, cy - h * 0.25f), w * 0.042f * pulse, MascotSparkle)
            drawSparkle(Offset(cx + w * 0.35f, cy - h * 0.22f), w * 0.048f * pulse, MascotSparkle)
            drawSparkle(Offset(cx + w * 0.26f, cy - h * 0.39f), w * 0.03f * pulse, MascotLeafLight)
        }

        CompanionMood.MOTIVATING -> {
            // Left eye open & bright, right eye playful wink
            drawCircle(MascotFeatureInk, radius = w * 0.027f, center = Offset(cx - eyeDx, eyeY))
            drawCircle(Color.White, radius = w * 0.009f, center = Offset(cx - eyeDx - w * 0.008f, eyeY - w * 0.008f))
            val wink = Path().apply {
                moveTo(cx + eyeDx - w * 0.03f, eyeY + h * 0.006f)
                quadraticTo(cx + eyeDx, eyeY - h * 0.024f, cx + eyeDx + w * 0.03f, eyeY + h * 0.006f)
            }
            drawPath(wink, color = MascotFeatureInk, style = Stroke(strokeW, cap = StrokeCap.Round))
            val grin = Path().apply {
                moveTo(cx - w * 0.052f, mouthY - h * 0.002f)
                quadraticTo(cx, mouthY + h * 0.052f, cx + w * 0.052f, mouthY - h * 0.002f)
            }
            drawPath(grin, color = MascotFeatureInk, style = Stroke(strokeW, cap = StrokeCap.Round))
            // Encouraging spark on side
            val pulse = 0.8f + floatPhase * 0.3f
            drawSparkle(Offset(cx + w * 0.34f, cy - h * 0.24f), w * 0.040f * pulse, MascotSparkle)
        }
    }
}

private fun DrawScope.drawGlossyEyes(
    cx: Float,
    eyeDx: Float,
    eyeY: Float,
    radius: Float
) {
    drawCircle(MascotFeatureInk, radius = radius, center = Offset(cx - eyeDx, eyeY))
    drawCircle(MascotFeatureInk, radius = radius, center = Offset(cx + eyeDx, eyeY))
    drawCircle(Color.White, radius = radius * 0.34f, center = Offset(cx - eyeDx - radius * 0.28f, eyeY - radius * 0.28f))
    drawCircle(Color.White, radius = radius * 0.34f, center = Offset(cx + eyeDx - radius * 0.28f, eyeY - radius * 0.28f))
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
