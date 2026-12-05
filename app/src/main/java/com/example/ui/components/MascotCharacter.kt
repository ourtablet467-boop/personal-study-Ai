package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.CompanionMood
import com.example.ui.theme.NovaBeakDark
import com.example.ui.theme.NovaBeakGold
import com.example.ui.theme.NovaBlushCoral
import com.example.ui.theme.NovaBodyCobalt
import com.example.ui.theme.NovaBodyHighlight
import com.example.ui.theme.NovaBodyMidnight
import com.example.ui.theme.NovaBodyRoyal
import com.example.ui.theme.NovaCoral
import com.example.ui.theme.NovaCrestGold
import com.example.ui.theme.NovaCrestGoldBright
import com.example.ui.theme.NovaEmeraldCore
import com.example.ui.theme.NovaEmeraldGlow
import com.example.ui.theme.NovaEyeIrisAmber
import com.example.ui.theme.NovaEyePupil
import com.example.ui.theme.NovaGold
import com.example.ui.theme.NovaGreen
import com.example.ui.theme.NovaOutlineInk
import com.example.ui.theme.NovaPurple
import com.example.ui.theme.NovaSky
import com.example.ui.theme.NovaTearBlue
import com.example.ui.theme.NovaVisorTint
import com.example.ui.theme.NovaVisorWhite
import kotlin.math.PI
import kotlin.math.sin

/**
 * Primary NOVA character composable — 100% original Celestial Cyber-Owl Scholar design.
 * Replaces the legacy Sprout cream-pear plant mascot completely with sharp silhouettes,
 * feather ear-tufts, luminous crescent crown jewel, articulated cobalt-emerald wings,
 * expressive iris/eyelid/brow/beak rig, crying tears, dance sparkles, and tablet prop.
 */
@Composable
fun NovaCharacter(
    state: NovaAnimState,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    reducedMotion: Boolean = false,
    companionName: String = "NOVA",
    reactionKey: Long = 0L,
    onTap: (() -> Unit)? = null,
    contentDesc: String = "$companionName study companion in ${state.displayLabel.lowercase()} state"
) {
    val poseProvider = rememberNovaPoseProvider(
        state = state,
        reducedMotion = reducedMotion,
        reactionKey = reactionKey
    )
    val scratch = remember { NovaDrawScratch() }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScaleState = animateFloatAsState(
        targetValue = if (isPressed && onTap != null) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "nova_press_scale"
    )

    val interactiveMod = if (onTap != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = false),
                role = Role.Button,
                onClickLabel = "Interact with $companionName",
                onClick = onTap
            )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(interactiveMod)
            .size(size)
            .graphicsLayer {
                val scale = pressScaleState.value
                scaleX = scale
                scaleY = scale
            }
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawNovaCyberOwl(pose = poseProvider(), scratch = scratch)
        }
    }
}

private class NovaDrawScratch {
    val torsoPath = Path()
    val chestV = Path()
    val visorPath = Path()
    val earPath = Path()
    val goldTip = Path()
    val crownPath = Path()
    val gemPath = Path()
    val wingPath = Path()
    val beakPath = Path()
    val mouthPath = Path()
    val eyeArcPath = Path()
    val eyeClipPath = Path()
    val browPath = Path()
    val tearPath = Path()
    val miniZPath = Path()
    val sparklePath = Path()
}

@Composable
fun SproutMascot(
    mood: CompanionMood,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    reducedMotion: Boolean = false,
    companionName: String = "NOVA",
    reactionKey: Long = 0L,
    onTap: (() -> Unit)? = null,
    contentDesc: String = "$companionName study companion feeling ${mood.name.lowercase()}"
) {
    NovaCharacter(
        state = mood.toNovaAnimState(),
        modifier = modifier,
        size = size,
        reducedMotion = reducedMotion,
        companionName = companionName,
        reactionKey = reactionKey,
        onTap = onTap,
        contentDesc = contentDesc
    )
}

private fun DrawScope.drawNovaCyberOwl(pose: NovaPose, scratch: NovaDrawScratch) {
    val w = size.width
    val h = size.height
    val cx = w * (0.5f + pose.bodyOffsetX)
    val bodyCenterY = h * (0.56f + pose.bodyOffsetY)
    val shadowScale = (1f + pose.bodyOffsetY * 2.1f).coerceIn(0.65f, 1.16f)

    // 1. Dynamic Emotion Aura
    if (pose.auraAlpha > 0.01f) {
        val auraColor = when (pose.state) {
            NovaAnimState.VICTORY, NovaAnimState.CELEBRATING -> NovaGold
            NovaAnimState.MOTIVATING, NovaAnimState.PROUD -> NovaEmeraldCore
            NovaAnimState.DANCING -> NovaPurple
            NovaAnimState.FRUSTRATED, NovaAnimState.ACADEMIC_SETBACK -> NovaCoral
            NovaAnimState.CRYING -> NovaTearBlue
            NovaAnimState.SARCASTIC, NovaAnimState.SIDE_EYE -> NovaBeakGold
            else -> NovaSky
        }
        val pulseR = w * (0.43f + sin(pose.particlePhase * 2f * PI.toFloat()) * 0.03f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(auraColor.copy(alpha = pose.auraAlpha), auraColor.copy(alpha = 0f)),
                center = Offset(cx, bodyCenterY),
                radius = pulseR
            ),
            radius = pulseR,
            center = Offset(cx, bodyCenterY)
        )
    }

    // 2. Ground Shadow Ellipse
    val shadowW = w * 0.48f * shadowScale
    val shadowH = h * 0.068f * shadowScale
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x38121C36), Color(0x00121C36)),
            center = Offset(cx, h * 0.90f),
            radius = shadowW * 0.6f
        ),
        topLeft = Offset(cx - shadowW * 0.5f, h * 0.90f - shadowH * 0.5f),
        size = Size(shadowW, shadowH)
    )

    // 3. Coordinated Owl Body + Squash/Stretch + Lean
    rotate(degrees = pose.leanAngleDeg, pivot = Offset(cx, h * 0.85f)) {
        scale(
            scaleX = pose.squashX,
            scaleY = pose.squashY,
            pivot = Offset(cx, bodyCenterY + h * 0.24f)
        ) {
            val bodyW = w * 0.54f
            val bodyH = h * 0.52f
            val topY = bodyCenterY - bodyH * 0.50f
            val bottomY = bodyCenterY + bodyH * 0.48f

            // Articulated Feather Wings (left & right)
            drawNovaWing(
                shoulder = Offset(cx - bodyW * 0.45f, bodyCenterY - bodyH * 0.04f - pose.leftWingLift * h * 0.05f),
                angleDeg = pose.leftWingAngleDeg,
                wingLength = w * 0.21f,
                wingWidth = w * 0.115f,
                isLeft = true,
                scratch = scratch
            )
            drawNovaWing(
                shoulder = Offset(cx + bodyW * 0.45f, bodyCenterY - bodyH * 0.04f - pose.rightWingLift * h * 0.05f),
                angleDeg = pose.rightWingAngleDeg,
                wingLength = w * 0.21f,
                wingWidth = w * 0.115f,
                isLeft = false,
                scratch = scratch
            )

            // Twin Golden Talons perched at bottom
            drawNovaTalons(cx = cx, footY = bottomY - h * 0.015f, w = w)

            // Geometric-Organic Cobalt/Emerald Owl Torso Silhouette
            val torsoPath = scratch.torsoPath.apply {
                reset()
                moveTo(cx, topY + bodyH * 0.03f)
                cubicTo(
                    cx + bodyW * 0.34f, topY + bodyH * 0.02f,
                    cx + bodyW * 0.52f, bodyCenterY - bodyH * 0.16f,
                    cx + bodyW * 0.46f, bodyCenterY + bodyH * 0.24f
                )
                cubicTo(
                    cx + bodyW * 0.40f, bottomY,
                    cx + bodyW * 0.18f, bottomY,
                    cx, bottomY
                )
                cubicTo(
                    cx - bodyW * 0.18f, bottomY,
                    cx - bodyW * 0.40f, bottomY,
                    cx - bodyW * 0.46f, bodyCenterY + bodyH * 0.24f
                )
                cubicTo(
                    cx - bodyW * 0.52f, bodyCenterY - bodyH * 0.16f,
                    cx - bodyW * 0.34f, topY + bodyH * 0.02f,
                    cx, topY + bodyH * 0.03f
                )
                close()
            }
            drawPath(
                path = torsoPath,
                brush = Brush.linearGradient(
                    colors = listOf(NovaBodyCobalt, NovaBodyRoyal, NovaBodyMidnight),
                    start = Offset(cx - bodyW * 0.25f, topY),
                    end = Offset(cx + bodyW * 0.30f, bottomY)
                )
            )
            drawPath(
                path = torsoPath,
                color = NovaOutlineInk,
                style = Stroke(width = w * 0.018f, join = StrokeJoin.Round)
            )

            // Glowing Emerald V-Chest Emblem (identifiable signature chest armor)
            val chestV = scratch.chestV.apply {
                reset()
                moveTo(cx - bodyW * 0.22f, bodyCenterY + bodyH * 0.14f)
                lineTo(cx, bodyCenterY + bodyH * 0.37f)
                lineTo(cx + bodyW * 0.22f, bodyCenterY + bodyH * 0.14f)
                lineTo(cx + bodyW * 0.12f, bodyCenterY + bodyH * 0.10f)
                lineTo(cx, bodyCenterY + bodyH * 0.24f)
                lineTo(cx - bodyW * 0.12f, bodyCenterY + bodyH * 0.10f)
                close()
            }
            drawPath(
                path = chestV,
                brush = Brush.linearGradient(
                    colors = listOf(NovaEmeraldGlow, NovaEmeraldCore),
                    start = Offset(cx, bodyCenterY + bodyH * 0.10f),
                    end = Offset(cx, bodyCenterY + bodyH * 0.37f)
                )
            )

            // Tilted Head Assembly: Ear Tufts + Crescent Crown Jewel + White Owl Mask + Eyes + Beak
            rotate(degrees = pose.headTiltDeg, pivot = Offset(cx, bodyCenterY - bodyH * 0.08f)) {
                val headCy = bodyCenterY - bodyH * 0.14f

                // Sharp Feather Ear-Tufts (Expressive owl ears)
                drawOwlEarTuft(
                    base = Offset(cx - bodyW * 0.26f, topY + bodyH * 0.12f),
                    angleDeg = pose.leftTuftDeg,
                    length = h * 0.17f,
                    width = w * 0.10f,
                    flip = -1f,
                    scratch = scratch
                )
                drawOwlEarTuft(
                    base = Offset(cx + bodyW * 0.26f, topY + bodyH * 0.12f),
                    angleDeg = pose.rightTuftDeg,
                    length = h * 0.17f,
                    width = w * 0.10f,
                    flip = 1f,
                    scratch = scratch
                )

                // Signature Crescent Gold Crown Crest
                drawCrescentCrown(
                    center = Offset(cx, topY - h * 0.045f),
                    radius = w * 0.095f,
                    glow = pose.crownGlow,
                    strokeW = w * 0.015f,
                    scratch = scratch
                )

                // Twin-lobed crisp white Owl Facial Visor Mask
                val maskW = bodyW * 0.86f
                val maskH = bodyH * 0.56f
                val maskTop = headCy - maskH * 0.44f
                val maskBottom = headCy + maskH * 0.50f
                val visorPath = scratch.visorPath.apply {
                    reset()
                    moveTo(cx, headCy - maskH * 0.24f)
                    // Right upper arch
                    cubicTo(
                        cx + maskW * 0.18f, maskTop - maskH * 0.12f,
                        cx + maskW * 0.52f, maskTop,
                        cx + maskW * 0.48f, headCy + maskH * 0.12f
                    )
                    cubicTo(
                        cx + maskW * 0.44f, maskBottom,
                        cx + maskW * 0.14f, maskBottom,
                        cx, maskBottom - maskH * 0.04f
                    )
                    // Left lower chin to upper arch
                    cubicTo(
                        cx - maskW * 0.14f, maskBottom,
                        cx - maskW * 0.44f, maskBottom,
                        cx - maskW * 0.48f, headCy + maskH * 0.12f
                    )
                    cubicTo(
                        cx - maskW * 0.52f, maskTop,
                        cx - maskW * 0.18f, maskTop - maskH * 0.12f,
                        cx, headCy - maskH * 0.24f
                    )
                    close()
                }
                drawPath(
                    path = visorPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(NovaVisorWhite, NovaVisorTint),
                        startY = maskTop,
                        endY = maskBottom
                    )
                )
                drawPath(
                    path = visorPath,
                    color = NovaOutlineInk,
                    style = Stroke(width = w * 0.014f, join = StrokeJoin.Round)
                )

                // Expressive cheeks
                if (pose.blushAlpha > 0.02f) {
                    val cheekY = headCy + maskH * 0.20f
                    val cheekW = maskW * 0.16f
                    val cheekH = maskH * 0.11f
                    drawOval(
                        color = NovaBlushCoral.copy(alpha = pose.blushAlpha * 0.65f),
                        topLeft = Offset(cx - maskW * 0.35f, cheekY),
                        size = Size(cheekW, cheekH)
                    )
                    drawOval(
                        color = NovaBlushCoral.copy(alpha = pose.blushAlpha * 0.65f),
                        topLeft = Offset(cx + maskW * 0.35f - cheekW, cheekY),
                        size = Size(cheekW, cheekH)
                    )
                }

                // Eyes, Brows, Tear Overlay, and Beak/Mouth Rig
                drawOwlFacialRig(
                    pose = pose,
                    cx = cx,
                    headCy = headCy,
                    maskW = maskW,
                    maskH = maskH,
                    canvasW = w,
                    scratch = scratch
                )
            }

            // Open glowing Study Book / Tablet prop during STUDYING & WEEKLY_REVIEW
            if (pose.bookPropAlpha > 0.02f) {
                drawStudyTabletProp(
                    cx = cx,
                    topY = bodyCenterY + bodyH * 0.22f,
                    w = w,
                    h = h,
                    alpha = pose.bookPropAlpha,
                    phase = pose.particlePhase
                )
            }
        }
    }

    // 4. Expressive State Particles (tears, musical notes, confetti, steam, sparkles, Zzz)
    drawNovaParticles(pose = pose, cx = cx, bodyCenterY = bodyCenterY, w = w, h = h, scratch = scratch)
}

private fun DrawScope.drawOwlEarTuft(
    base: Offset,
    angleDeg: Float,
    length: Float,
    width: Float,
    flip: Float,
    scratch: NovaDrawScratch
) {
    rotate(degrees = angleDeg, pivot = base) {
        val path = scratch.earPath.apply {
            reset()
            moveTo(base.x, base.y)
            lineTo(base.x + flip * width * 0.95f, base.y - length * 0.95f)
            lineTo(base.x - flip * width * 0.18f, base.y - length * 0.40f)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(NovaBodyHighlight, NovaBodyCobalt),
                start = Offset(base.x + flip * width * 0.9f, base.y - length),
                end = base
            )
        )
        // Gold inner tip accent
        val goldTip = scratch.goldTip.apply {
            reset()
            moveTo(base.x + flip * width * 0.45f, base.y - length * 0.55f)
            lineTo(base.x + flip * width * 0.90f, base.y - length * 0.92f)
            lineTo(base.x + flip * width * 0.12f, base.y - length * 0.48f)
            close()
        }
        drawPath(goldTip, color = NovaCrestGold)
        drawPath(
            path = path,
            color = NovaOutlineInk,
            style = Stroke(width = width * 0.12f, join = StrokeJoin.Round)
        )
    }
}

private fun DrawScope.drawCrescentCrown(
    center: Offset,
    radius: Float,
    glow: Float,
    strokeW: Float,
    scratch: NovaDrawScratch
) {
    val crownPath = scratch.crownPath.apply {
        reset()
        moveTo(center.x - radius, center.y - radius * 0.55f)
        quadraticTo(center.x - radius * 0.55f, center.y + radius * 0.25f, center.x, center.y - radius * 0.72f)
        quadraticTo(center.x + radius * 0.55f, center.y + radius * 0.25f, center.x + radius, center.y - radius * 0.55f)
        quadraticTo(center.x + radius * 0.65f, center.y + radius * 0.72f, center.x, center.y + radius * 0.52f)
        quadraticTo(center.x - radius * 0.65f, center.y + radius * 0.72f, center.x - radius, center.y - radius * 0.55f)
        close()
    }
    drawPath(
        path = crownPath,
        brush = Brush.linearGradient(
            colors = listOf(NovaCrestGoldBright, NovaCrestGold),
            start = Offset(center.x, center.y - radius),
            end = Offset(center.x, center.y + radius)
        )
    )
    drawPath(
        path = crownPath,
        color = NovaOutlineInk,
        style = Stroke(width = strokeW, join = StrokeJoin.Round)
    )
    // Center emerald crown jewel
    val gemR = radius * 0.28f * (0.85f + glow * 0.25f)
    val gem = scratch.gemPath.apply {
        reset()
        moveTo(center.x, center.y - gemR)
        lineTo(center.x + gemR * 0.75f, center.y)
        lineTo(center.x, center.y + gemR)
        lineTo(center.x - gemR * 0.75f, center.y)
        close()
    }
    drawPath(gem, color = if (glow > 0.7f) NovaEmeraldGlow else NovaEmeraldCore)
}

private fun DrawScope.drawNovaWing(
    shoulder: Offset,
    angleDeg: Float,
    wingLength: Float,
    wingWidth: Float,
    isLeft: Boolean,
    scratch: NovaDrawScratch
) {
    rotate(degrees = angleDeg, pivot = shoulder) {
        val dir = if (isLeft) -1f else 1f
        val wingPath = scratch.wingPath.apply {
            reset()
            moveTo(shoulder.x, shoulder.y - wingWidth * 0.35f)
            cubicTo(
                shoulder.x + dir * wingWidth * 1.15f, shoulder.y + wingLength * 0.15f,
                shoulder.x + dir * wingWidth * 0.95f, shoulder.y + wingLength * 0.85f,
                shoulder.x + dir * wingWidth * 0.20f, shoulder.y + wingLength
            )
            cubicTo(
                shoulder.x - dir * wingWidth * 0.15f, shoulder.y + wingLength * 0.60f,
                shoulder.x - dir * wingWidth * 0.10f, shoulder.y + wingLength * 0.20f,
                shoulder.x, shoulder.y - wingWidth * 0.35f
            )
            close()
        }
        drawPath(
            path = wingPath,
            brush = Brush.linearGradient(
                colors = listOf(NovaBodyCobalt, NovaBodyMidnight),
                start = shoulder,
                end = Offset(shoulder.x, shoulder.y + wingLength)
            )
        )
        // Emerald cyber-feather tip stripe
        drawLine(
            color = NovaEmeraldCore,
            start = Offset(shoulder.x + dir * wingWidth * 0.55f, shoulder.y + wingLength * 0.42f),
            end = Offset(shoulder.x + dir * wingWidth * 0.32f, shoulder.y + wingLength * 0.84f),
            strokeWidth = wingWidth * 0.20f,
            cap = StrokeCap.Round
        )
        drawPath(
            path = wingPath,
            color = NovaOutlineInk,
            style = Stroke(width = wingWidth * 0.14f, join = StrokeJoin.Round)
        )
    }
}

private fun DrawScope.drawNovaTalons(cx: Float, footY: Float, w: Float) {
    val dx = w * 0.11f
    val toeSpread = w * 0.024f
    listOf(-dx, dx).forEach { offsetX ->
        val base = Offset(cx + offsetX, footY)
        listOf(-toeSpread, 0f, toeSpread).forEach { toeDx ->
            drawLine(
                color = NovaBeakGold,
                start = base,
                end = Offset(base.x + toeDx, base.y + w * 0.042f),
                strokeWidth = w * 0.022f,
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawOwlFacialRig(
    pose: NovaPose,
    cx: Float,
    headCy: Float,
    maskW: Float,
    maskH: Float,
    canvasW: Float,
    scratch: NovaDrawScratch
) {
    val eyeDx = maskW * 0.24f
    val eyeY = headCy - maskH * 0.02f
    val eyeRadiusX = maskW * 0.145f
    val eyeRadiusY = maskH * 0.21f
    val strokeW = canvasW * 0.022f

    drawOwlEye(
        center = Offset(cx - eyeDx, eyeY),
        rx = eyeRadiusX,
        ry = eyeRadiusY,
        lookX = pose.eyeLookX,
        lookY = pose.eyeLookY,
        openFraction = pose.eyeOpenLeft,
        archFraction = pose.eyeArchLeft,
        strokeW = strokeW,
        isSleeping = pose.state == NovaAnimState.SLEEPING,
        isCrying = pose.state == NovaAnimState.CRYING,
        scratch = scratch
    )
    drawOwlEye(
        center = Offset(cx + eyeDx, eyeY),
        rx = eyeRadiusX,
        ry = eyeRadiusY,
        lookX = pose.eyeLookX,
        lookY = pose.eyeLookY,
        openFraction = pose.eyeOpenRight,
        archFraction = pose.eyeArchRight,
        strokeW = strokeW,
        isSleeping = pose.state == NovaAnimState.SLEEPING,
        isCrying = pose.state == NovaAnimState.CRYING,
        scratch = scratch
    )

    // Bold expressive Eyebrow Ridges
    drawOwlEyebrow(
        center = Offset(cx - eyeDx, eyeY - eyeRadiusY * 1.25f - pose.leftBrowLift * maskH * 0.12f),
        halfWidth = eyeRadiusX * 0.96f,
        tiltDeg = pose.leftBrowTiltDeg,
        strokeW = strokeW * 1.05f,
        scratch = scratch
    )
    drawOwlEyebrow(
        center = Offset(cx + eyeDx, eyeY - eyeRadiusY * 1.25f - pose.rightBrowLift * maskH * 0.12f),
        halfWidth = eyeRadiusX * 0.96f,
        tiltDeg = pose.rightBrowTiltDeg,
        strokeW = strokeW * 1.05f,
        scratch = scratch
    )

    // Golden Owl Beak + Expressive Mouth below beak
    val beakCenter = Offset(cx, headCy + maskH * 0.15f)
    val beakW = maskW * 0.13f
    val beakH = maskH * 0.16f
    val beakPath = scratch.beakPath.apply {
        reset()
        moveTo(beakCenter.x - beakW * 0.55f, beakCenter.y - beakH * 0.3f)
        lineTo(beakCenter.x + beakW * 0.55f, beakCenter.y - beakH * 0.3f)
        lineTo(beakCenter.x, beakCenter.y + beakH * 0.72f)
        close()
    }
    drawPath(
        path = beakPath,
        brush = Brush.verticalGradient(listOf(NovaBeakGold, NovaBeakDark), beakCenter.y - beakH, beakCenter.y + beakH)
    )
    drawPath(
        path = beakPath,
        color = NovaOutlineInk,
        style = Stroke(width = strokeW * 0.55f, join = StrokeJoin.Round)
    )

    // Dynamic reaction mouth line / open smile / smirk just under beak tip
    val mouthCenter = Offset(cx, beakCenter.y + beakH * 0.85f)
    val mHalfW = maskW * 0.15f
    val mHeight = maskH * 0.16f
    if (pose.mouthSmirk > 0.50f) {
        val smirkPath = scratch.mouthPath.apply {
            reset()
            moveTo(mouthCenter.x - mHalfW * 0.65f, mouthCenter.y + mHeight * 0.1f)
            quadraticTo(mouthCenter.x + mHalfW * 0.18f, mouthCenter.y + mHeight * 0.38f, mouthCenter.x + mHalfW * 0.85f, mouthCenter.y - mHeight * 0.32f)
        }
        drawPath(smirkPath, color = NovaOutlineInk, style = Stroke(width = strokeW * 0.85f, cap = StrokeCap.Round))
    } else if (pose.mouthOpen >= 0.42f && pose.mouthCurve > 0.35f) {
        val mPath = scratch.mouthPath.apply {
            reset()
            moveTo(mouthCenter.x - mHalfW * 0.75f, mouthCenter.y - mHeight * 0.1f)
            quadraticTo(mouthCenter.x, mouthCenter.y + mHeight * (0.75f + pose.mouthOpen * 0.5f), mouthCenter.x + mHalfW * 0.75f, mouthCenter.y - mHeight * 0.1f)
            close()
        }
        drawPath(mPath, color = Color(0xFF7B2430))
        drawPath(mPath, color = NovaOutlineInk, style = Stroke(width = strokeW * 0.65f, join = StrokeJoin.Round))
    } else if (pose.mouthOpen >= 0.35f && pose.mouthCurve < -0.35f) {
        // Quivering open sad mouth (CRYING / SETBACK)
        drawOval(
            color = Color(0xFF5D2129),
            topLeft = Offset(mouthCenter.x - mHalfW * 0.38f, mouthCenter.y - mHeight * 0.1f),
            size = Size(mHalfW * 0.76f, mHeight * 0.65f)
        )
    } else {
        val path = scratch.mouthPath.apply {
            reset()
            moveTo(mouthCenter.x - mHalfW * 0.68f, mouthCenter.y)
            quadraticTo(mouthCenter.x, mouthCenter.y + pose.mouthCurve * mHeight * 0.85f, mouthCenter.x + mHalfW * 0.68f, mouthCenter.y)
        }
        drawPath(path, color = NovaOutlineInk, style = Stroke(width = strokeW * 0.82f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawOwlEye(
    center: Offset,
    rx: Float,
    ry: Float,
    lookX: Float,
    lookY: Float,
    openFraction: Float,
    archFraction: Float,
    strokeW: Float,
    isSleeping: Boolean,
    isCrying: Boolean,
    scratch: NovaDrawScratch
) {
    if (isSleeping) {
        val arc = scratch.eyeArcPath.apply {
            reset()
            moveTo(center.x - rx * 0.88f, center.y)
            quadraticTo(center.x, center.y + ry * 0.52f, center.x + rx * 0.88f, center.y)
        }
        drawPath(arc, color = NovaOutlineInk, style = Stroke(width = strokeW, cap = StrokeCap.Round))
        return
    }
    if (archFraction > 0.6f) {
        val arch = scratch.eyeArcPath.apply {
            reset()
            moveTo(center.x - rx * 0.90f, center.y + ry * 0.16f)
            quadraticTo(center.x, center.y - ry * 0.70f, center.x + rx * 0.90f, center.y + ry * 0.16f)
        }
        drawPath(arch, color = NovaOutlineInk, style = Stroke(width = strokeW * 1.05f, cap = StrokeCap.Round))
        return
    }
    if (openFraction <= 0.18f) {
        val blink = scratch.eyeArcPath.apply {
            reset()
            moveTo(center.x - rx * 0.85f, center.y + ry * 0.06f)
            quadraticTo(center.x, center.y - ry * 0.22f, center.x + rx * 0.85f, center.y + ry * 0.06f)
        }
        drawPath(blink, color = NovaOutlineInk, style = Stroke(width = strokeW, cap = StrokeCap.Round))
        return
    }

    val effectiveRy = (ry * openFraction).coerceAtLeast(ry * 0.30f)
    val eyeRect = Rect(center.x - rx, center.y - effectiveRy, center.x + rx, center.y + effectiveRy)
    val eyeClip = scratch.eyeClipPath.apply {
        reset()
        addOval(eyeRect)
    }

    // Crisp white sclera + dark frame
    drawOval(color = Color.White, topLeft = eyeRect.topLeft, size = eyeRect.size)

    clipPath(eyeClip) {
        val maxShiftX = rx * 0.38f
        val maxShiftY = effectiveRy * 0.34f
        val pCenter = Offset(center.x + lookX * maxShiftX, center.y + lookY * maxShiftY)

        // Bright Amber Gold Iris Ring
        drawOval(
            color = NovaEyeIrisAmber,
            topLeft = Offset(pCenter.x - rx * 0.72f, pCenter.y - effectiveRy * 0.78f),
            size = Size(rx * 1.44f, effectiveRy * 1.56f)
        )
        // Sharp Midnight Pupil
        drawOval(
            color = NovaEyePupil,
            topLeft = Offset(pCenter.x - rx * 0.50f, pCenter.y - effectiveRy * 0.54f),
            size = Size(rx * 1.00f, effectiveRy * 1.08f)
        )
        // Glossy specular highlights
        drawCircle(
            color = Color.White,
            radius = rx * 0.26f,
            center = Offset(pCenter.x - rx * 0.22f, pCenter.y - effectiveRy * 0.24f)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.8f),
            radius = rx * 0.12f,
            center = Offset(pCenter.x + rx * 0.24f, pCenter.y + effectiveRy * 0.22f)
        )
        if (isCrying) {
            // Watery tear shine across lower lid
            drawRect(
                color = NovaTearBlue.copy(alpha = 0.55f),
                topLeft = Offset(eyeRect.left, center.y + effectiveRy * 0.35f),
                size = Size(eyeRect.width, effectiveRy * 0.65f)
            )
        }
    }
    drawOval(
        color = NovaOutlineInk,
        topLeft = eyeRect.topLeft,
        size = eyeRect.size,
        style = Stroke(width = strokeW * 0.65f)
    )
}

private fun DrawScope.drawOwlEyebrow(
    center: Offset,
    halfWidth: Float,
    tiltDeg: Float,
    strokeW: Float,
    scratch: NovaDrawScratch
) {
    rotate(degrees = tiltDeg, pivot = center) {
        val browPath = scratch.browPath.apply {
            reset()
            moveTo(center.x - halfWidth, center.y + halfWidth * 0.12f)
            quadraticTo(center.x, center.y - halfWidth * 0.24f, center.x + halfWidth, center.y + halfWidth * 0.12f)
        }
        drawPath(browPath, color = NovaBodyMidnight, style = Stroke(width = strokeW, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawStudyTabletProp(
    cx: Float,
    topY: Float,
    w: Float,
    h: Float,
    alpha: Float,
    phase: Float
) {
    val bookW = w * 0.38f
    val bookH = h * 0.14f
    val pageLift = sin(phase * 2f * PI.toFloat()) * h * 0.005f

    drawRoundRect(
        color = NovaBodyMidnight.copy(alpha = alpha),
        topLeft = Offset(cx - bookW * 0.54f, topY + bookH * 0.08f),
        size = Size(bookW * 1.08f, bookH * 0.96f),
        cornerRadius = CornerRadius(w * 0.025f, w * 0.025f)
    )
    drawRoundRect(
        color = Color.White.copy(alpha = alpha),
        topLeft = Offset(cx - bookW * 0.48f, topY + bookH * 0.14f + pageLift),
        size = Size(bookW * 0.44f, bookH * 0.78f),
        cornerRadius = CornerRadius(w * 0.015f, w * 0.015f)
    )
    drawRoundRect(
        color = Color.White.copy(alpha = alpha),
        topLeft = Offset(cx + bookW * 0.04f, topY + bookH * 0.14f - pageLift),
        size = Size(bookW * 0.44f, bookH * 0.78f),
        cornerRadius = CornerRadius(w * 0.015f, w * 0.015f)
    )
    drawLine(
        color = NovaEmeraldCore.copy(alpha = alpha),
        start = Offset(cx - bookW * 0.36f, topY + bookH * 0.42f),
        end = Offset(cx - bookW * 0.14f, topY + bookH * 0.42f),
        strokeWidth = w * 0.012f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = NovaSky.copy(alpha = alpha),
        start = Offset(cx + bookW * 0.14f, topY + bookH * 0.56f),
        end = Offset(cx + bookW * 0.36f, topY + bookH * 0.56f),
        strokeWidth = w * 0.012f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawNovaParticles(
    pose: NovaPose,
    cx: Float,
    bodyCenterY: Float,
    w: Float,
    h: Float,
    scratch: NovaDrawScratch
) {
    val p = pose.particlePhase
    val wave = sin(p * 2f * PI.toFloat())
    when (pose.particleKind) {
        NovaParticleKind.NONE -> Unit

        NovaParticleKind.SPARKLES -> {
            val s = 0.82f + (wave + 1f) * 0.18f
            drawFourPointSparkle(Offset(cx - w * 0.35f, bodyCenterY - h * 0.26f + wave * h * 0.02f), w * 0.044f * s, NovaGold, scratch)
            drawFourPointSparkle(Offset(cx + w * 0.36f, bodyCenterY - h * 0.22f - wave * h * 0.02f), w * 0.048f * s, NovaEmeraldGlow, scratch)
            drawFourPointSparkle(Offset(cx + w * 0.25f, bodyCenterY - h * 0.40f), w * 0.030f * s, NovaSky, scratch)
        }

        NovaParticleKind.THOUGHT_ORBS -> {
            val drift = (wave + 1f) * 0.5f * h * 0.028f
            drawCircle(NovaSky.copy(alpha = 0.45f), w * 0.018f, Offset(cx + w * 0.28f, bodyCenterY - h * 0.22f - drift * 0.4f))
            drawCircle(NovaSky.copy(alpha = 0.65f), w * 0.026f, Offset(cx + w * 0.34f, bodyCenterY - h * 0.30f - drift * 0.7f))
            drawCircle(NovaPurple.copy(alpha = 0.85f), w * 0.034f, Offset(cx + w * 0.40f, bodyCenterY - h * 0.38f - drift))
        }

        NovaParticleKind.SLEEP_Z -> {
            val drift = p * h * 0.05f
            val alpha = (1f - p).coerceIn(0.25f, 0.90f)
            drawMiniZ(Offset(cx + w * 0.24f, bodyCenterY - h * 0.22f - drift), w * 0.042f, w * 0.014f, alpha, scratch)
            drawMiniZ(Offset(cx + w * 0.34f, bodyCenterY - h * 0.33f - drift * 1.15f), w * 0.056f, w * 0.017f, alpha * 0.9f, scratch)
        }

        NovaParticleKind.SIDE_GLINT -> {
            val pulse = 0.75f + (wave + 1f) * 0.18f
            drawFourPointSparkle(Offset(cx + w * 0.32f, bodyCenterY - h * 0.24f), w * 0.040f * pulse, NovaBeakGold, scratch)
        }

        NovaParticleKind.MOTIVATE_PULSE -> {
            val pulse = 0.85f + (wave + 1f) * 0.16f
            drawFourPointSparkle(Offset(cx + w * 0.35f, bodyCenterY - h * 0.26f - wave * h * 0.02f), w * 0.044f * pulse, NovaEmeraldGlow, scratch)
            drawFourPointSparkle(Offset(cx - w * 0.34f, bodyCenterY - h * 0.20f + wave * h * 0.02f), w * 0.030f * pulse, NovaGold, scratch)
        }

        NovaParticleKind.TEAR_DROPS -> {
            val fall = p * h * 0.22f
            val alpha = (1f - p * 0.65f).coerceIn(0.3f, 0.95f)
            drawTeardrop(Offset(cx - w * 0.14f, bodyCenterY - h * 0.04f + fall), w * 0.030f, alpha, scratch)
            drawTeardrop(Offset(cx + w * 0.14f, bodyCenterY - h * 0.02f + ((p + 0.5f) % 1f) * h * 0.22f), w * 0.030f, alpha, scratch)
        }

        NovaParticleKind.MUSIC_NOTES -> {
            val lift = wave * h * 0.035f
            drawCircle(NovaPurple, w * 0.026f, Offset(cx - w * 0.34f, bodyCenterY - h * 0.24f + lift))
            drawLine(NovaPurple, Offset(cx - w * 0.32f, bodyCenterY - h * 0.24f + lift), Offset(cx - w * 0.32f, bodyCenterY - h * 0.33f + lift), w * 0.015f, StrokeCap.Round)
            drawCircle(NovaSky, w * 0.028f, Offset(cx + w * 0.34f, bodyCenterY - h * 0.28f - lift))
            drawLine(NovaSky, Offset(cx + w * 0.36f, bodyCenterY - h * 0.28f - lift), Offset(cx + w * 0.36f, bodyCenterY - h * 0.37f - lift), w * 0.015f, StrokeCap.Round)
        }

        NovaParticleKind.ANGER_STEAM -> {
            val s = 0.8f + (wave + 1f) * 0.22f
            val p1 = Offset(cx + w * 0.31f, bodyCenterY - h * 0.28f)
            drawLine(NovaCoral, Offset(p1.x - w * 0.03f * s, p1.y), Offset(p1.x + w * 0.03f * s, p1.y), w * 0.016f, StrokeCap.Round)
            drawLine(NovaCoral, Offset(p1.x, p1.y - w * 0.03f * s), Offset(p1.x, p1.y + w * 0.03f * s), w * 0.016f, StrokeCap.Round)
        }

        NovaParticleKind.CROWN_CONFETTI -> {
            val fall = p * h * 0.12f
            drawCircle(NovaGold, w * 0.026f, Offset(cx - w * 0.34f, bodyCenterY - h * 0.32f + fall))
            drawCircle(NovaEmeraldGlow, w * 0.026f, Offset(cx + w * 0.34f, bodyCenterY - h * 0.34f + fall * 0.8f))
            drawCircle(NovaSky, w * 0.022f, Offset(cx - w * 0.20f, bodyCenterY - h * 0.42f + fall * 0.6f))
            drawCircle(NovaCoral, w * 0.022f, Offset(cx + w * 0.22f, bodyCenterY - h * 0.40f + fall * 0.9f))
        }
    }
}

private fun DrawScope.drawTeardrop(top: Offset, r: Float, alpha: Float, scratch: NovaDrawScratch) {
    val tear = scratch.tearPath.apply {
        reset()
        moveTo(top.x, top.y - r)
        cubicTo(top.x + r * 0.9f, top.y + r * 0.3f, top.x + r * 0.8f, top.y + r * 1.2f, top.x, top.y + r * 1.2f)
        cubicTo(top.x - r * 0.8f, top.y + r * 1.2f, top.x - r * 0.9f, top.y + r * 0.3f, top.x, top.y - r)
        close()
    }
    drawPath(tear, color = NovaTearBlue.copy(alpha = alpha))
}

private fun DrawScope.drawMiniZ(origin: Offset, size: Float, strokeWidth: Float, alpha: Float, scratch: NovaDrawScratch) {
    val path = scratch.miniZPath.apply {
        reset()
        moveTo(origin.x, origin.y)
        lineTo(origin.x + size, origin.y)
        lineTo(origin.x, origin.y + size)
        lineTo(origin.x + size, origin.y + size)
    }
    drawPath(path, color = NovaSky.copy(alpha = alpha), style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawFourPointSparkle(center: Offset, radius: Float, color: Color, scratch: NovaDrawScratch) {
    val path = scratch.sparklePath.apply {
        reset()
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color = color)
}
