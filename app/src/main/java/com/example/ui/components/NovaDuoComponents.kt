package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NovaBorder
import com.example.ui.theme.NovaDarkBorder
import com.example.ui.theme.NovaGreen
import com.example.ui.theme.NovaGreenBright
import com.example.ui.theme.ensureReadableTextColor
import com.example.ui.theme.novaColors

/**
 * Tactile Duolingo-style 3D card with crisp 2dp border and bottom depth lip.
 */
@Composable
fun DuoCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    bottomLipDp: Dp = 3.dp,
    shape: Shape = RoundedCornerShape(20.dp),
    contentPadding: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val lipHeight = bottomLipDp.coerceAtLeast(0.dp)
    Box(modifier = modifier) {
        if (lipHeight > 0.dp) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(top = lipHeight)
                    .clip(shape)
                    .background(borderColor)
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = lipHeight)
                .then(
                    if (onClick != null) {
                        Modifier
                            .clip(shape)
                            .clickable(onClick = onClick)
                    } else {
                        Modifier
                    }
                ),
            shape = shape,
            color = containerColor,
            border = BorderStroke(2.dp, borderColor)
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

/**
 * Chunky tactile 3D button inspired by Duolingo's signature press-down physical feel.
 */
@Composable
fun DuoTactileButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.novaColors.actionGreenBg,
    shadowColor: Color = MaterialTheme.novaColors.actionGreenShadow,
    contentColor: Color = MaterialTheme.novaColors.actionGreenText,
    borderColor: Color? = null,
    height: Dp = 52.dp,
    cornerRadius: Dp = 16.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp),
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val animatedOffsetY by animateDpAsState(
        targetValue = if (enabled && isPressed) 4.dp else 0.dp,
        animationSpec = tween(durationMillis = 70),
        label = "duo_btn_press"
    )
    val effectiveContainer = if (enabled) containerColor else MaterialTheme.colorScheme.surfaceVariant
    val effectiveShadow = if (enabled) shadowColor else MaterialTheme.colorScheme.outlineVariant
    val effectiveContent = if (enabled) {
        ensureReadableTextColor(preferred = contentColor, background = containerColor, minRatio = 4.5f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(height + 4.dp)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        // Bottom 3D lip
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .align(Alignment.BottomCenter)
                .clip(shape)
                .background(effectiveShadow)
        )
        // Top cap
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .offset(y = animatedOffsetY),
            shape = shape,
            color = effectiveContainer,
            contentColor = effectiveContent,
            border = borderColor?.let { BorderStroke(2.dp, it) }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

/**
 * Chunky pill-shaped Duolingo-style progress bar with bright glossy upper highlight stripe.
 */
@Composable
fun DuoProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    fillColor: Color = NovaGreen,
    highlightColor: Color = NovaGreenBright,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    height: Dp = 16.dp
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animatedRatio by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "duo_progress_fill"
    )
    val shape = RoundedCornerShape(height / 2)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(trackColor)
    ) {
        if (animatedRatio > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedRatio.coerceAtLeast(0.06f))
                    .fillMaxHeight()
                    .clip(shape)
                    .background(fillColor)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                        .height(height * 0.28f)
                        .clip(shape)
                        .background(highlightColor.copy(alpha = 0.55f))
                )
            }
        }
    }
}

/**
 * Compact icon-first visual stat chip used across top bars and cards to keep copy minimal.
 */
@Composable
fun DuoStatPill(
    icon: ImageVector,
    value: String,
    label: String? = null,
    tint: Color,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    modifier: Modifier = Modifier
) {
    val effectiveValueColor = if (containerColor.alpha >= 0.99f) {
        ensureReadableTextColor(MaterialTheme.colorScheme.onSurface, containerColor, minRatio = 4.5f)
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val effectiveLabelColor = if (containerColor.alpha >= 0.99f) {
        ensureReadableTextColor(MaterialTheme.colorScheme.onSurfaceVariant, containerColor, minRatio = 4.5f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val effectiveTint = if (containerColor.alpha >= 0.99f) {
        ensureReadableTextColor(tint, containerColor, minRatio = 3.0f)
    } else {
        tint
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label ?: value,
                tint = effectiveTint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = effectiveValueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!label.isNullOrBlank()) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = effectiveLabelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Circular badge with strong contrast background used beside concise action titles.
 */
@Composable
fun DuoIconBadge(
    icon: ImageVector,
    tint: Color,
    backgroundColor: Color,
    size: Dp = 44.dp,
    iconSize: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}
