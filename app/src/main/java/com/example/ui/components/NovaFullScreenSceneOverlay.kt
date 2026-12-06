package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NovaCoral
import com.example.ui.theme.NovaCoralShadow
import com.example.ui.theme.NovaGold
import com.example.ui.theme.NovaGreen
import com.example.ui.theme.NovaGreenShadow
import com.example.ui.theme.NovaPurple
import com.example.ui.theme.NovaPurpleShadow
import com.example.ui.theme.NovaSky
import com.example.ui.theme.NovaSkyShadow

enum class NovaSceneType(
    val animState: NovaAnimState,
    val badgeIcon: ImageVector
) {
    WELCOME(NovaAnimState.WELCOME_BACK, Icons.Rounded.AutoAwesome),
    ACHIEVEMENT(NovaAnimState.VICTORY, Icons.Rounded.EmojiEvents),
    DISAPPOINTMENT(NovaAnimState.CRYING, Icons.Rounded.WarningAmber),
    MOTIVATION(NovaAnimState.MOTIVATING, Icons.Rounded.Bolt),
    WEEKLY_REVIEW(NovaAnimState.WEEKLY_REVIEW, Icons.Rounded.CalendarMonth),
    FRIDAY_EXAM(NovaAnimState.SARCASTIC, Icons.Rounded.Quiz)
}

data class NovaFullScreenScene(
    val type: NovaSceneType,
    val title: String,
    val shortCaption: String,
    val primaryActionLabel: String,
    val secondaryActionLabel: String = "Skip"
)

/**
 * Level C Full-Screen Immersive NOVA Scene Overlay.
 * Features dramatic animated stage backdrop, 220dp interactive NOVA hero, concise punchy copy,
 * accessible skip/dismiss control, BackHandler support, and reducedMotion safety.
 */
@Composable
fun NovaFullScreenSceneOverlay(
    scene: NovaFullScreenScene?,
    companionName: String,
    reducedMotion: Boolean,
    onPrimaryAction: (NovaSceneType) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = scene != null, onBack = onDismiss)

    AnimatedVisibility(
        visible = scene != null,
        enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.94f, animationSpec = tween(240)),
        exit = fadeOut(tween(180))
    ) {
        if (scene == null) return@AnimatedVisibility

        val stageColors = when (scene.type) {
            NovaSceneType.WELCOME -> listOf(Color(0xFF102A43), Color(0xFF1D4E89))
            NovaSceneType.ACHIEVEMENT -> listOf(Color(0xFF183A1D), Color(0xFF2B6E14))
            NovaSceneType.DISAPPOINTMENT -> listOf(Color(0xFF3B1320), Color(0xFF6B1E2E))
            NovaSceneType.MOTIVATION -> listOf(Color(0xFF0E294B), Color(0xFF155E9E))
            NovaSceneType.WEEKLY_REVIEW -> listOf(Color(0xFF28194B), Color(0xFF4C2B91))
            NovaSceneType.FRIDAY_EXAM -> listOf(Color(0xFF3A2400), Color(0xFF704200))
        }
        val accentBtn = when (scene.type) {
            NovaSceneType.DISAPPOINTMENT -> com.example.ui.theme.NovaCoralAction to NovaCoralShadow
            NovaSceneType.WEEKLY_REVIEW -> com.example.ui.theme.NovaPurpleAction to NovaPurpleShadow
            NovaSceneType.MOTIVATION -> com.example.ui.theme.NovaSkyAction to NovaSkyShadow
            else -> com.example.ui.theme.NovaGreenAction to NovaGreenShadow
        }

        var localState by remember(scene) { mutableStateOf(scene.type.animState) }
        var reactionKey by remember(scene) { mutableLongStateOf(1L) }

        val pulseTransition = rememberInfiniteTransition(label = "stage_glow")
        val glowShift by pulseTransition.animateFloat(
            initialValue = 0.88f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(2400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "stage_glow_radius"
        )

        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(stageColors))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("nova_fullscreen_scene")
        ) {
            // Subtle celebratory / dramatic radial light waves behind character
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radiusScale = if (reducedMotion) 1f else glowShift
                val center = Offset(size.width * 0.5f, size.height * 0.36f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                        center = center,
                        radius = size.minDimension * 0.48f * radiusScale
                    ),
                    radius = size.minDimension * 0.48f * radiusScale,
                    center = center
                )
            }

            // Dismiss icon top-right
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .testTag("nova_scene_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Skip scene",
                    tint = Color.White
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF172838),
                    border = BorderStroke(1.dp, Color(0xFF476985))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = scene.type.badgeIcon,
                            contentDescription = null,
                            tint = NovaGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "$companionName • ${localState.displayLabel}",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }

                NovaCharacter(
                    state = localState,
                    size = 216.dp,
                    reducedMotion = reducedMotion,
                    companionName = companionName,
                    reactionKey = reactionKey,
                    onTap = {
                        localState = when (localState) {
                            NovaAnimState.WELCOME_BACK -> NovaAnimState.DANCING
                            NovaAnimState.VICTORY -> NovaAnimState.CELEBRATING
                            NovaAnimState.CRYING -> NovaAnimState.MOTIVATING
                            NovaAnimState.MOTIVATING -> NovaAnimState.PROUD
                            NovaAnimState.WEEKLY_REVIEW -> NovaAnimState.THINKING
                            else -> NovaAnimState.GREETING
                        }
                        reactionKey++
                    },
                    modifier = Modifier.testTag("nova_scene_character")
                )

                Text(
                    text = scene.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = scene.shortCaption,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.88f),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                DuoTactileButton(
                    onClick = { onPrimaryAction(scene.type) },
                    containerColor = accentBtn.first,
                    shadowColor = accentBtn.second,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("nova_scene_primary_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text("  ${scene.primaryActionLabel}", style = MaterialTheme.typography.titleMedium)
                }

                DuoTactileButton(
                    onClick = onDismiss,
                    containerColor = Color(0xFF1A2B38),
                    shadowColor = Color(0xFF0B141C),
                    contentColor = Color.White,
                    borderColor = Color(0xFF5D7B93),
                    height = 46.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("nova_scene_skip_button")
                ) {
                    Text(scene.secondaryActionLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
