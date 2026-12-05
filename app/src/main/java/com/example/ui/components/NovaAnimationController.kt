package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.TrendDirection
import com.example.model.CompanionMood
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full 22-state expressive animation vocabulary for NOVA.
 * Each state produces a distinct pose geometry signature, animation curve, and visual overlay.
 */
enum class NovaAnimState(val displayLabel: String) {
    IDLE("Ready"),
    BLINK("Blinking"),
    LOOKING_AROUND("Scanning"),
    GREETING("Greeting"),
    THINKING("Thinking"),
    STUDYING("Studying"),
    HAPPY("Happy"),
    PROUD("Proud"),
    DISAPPOINTED("Disappointed"),
    CRYING("Crying"),
    FRUSTRATED("Frustrated"),
    SUSPICIOUS("Suspicious"),
    SIDE_EYE("Side-Eye"),
    SARCASTIC("Sarcastic"),
    MOTIVATING("Motivating"),
    DANCING("Dancing"),
    CELEBRATING("Celebrating"),
    SLEEPING("Sleeping"),
    WELCOME_BACK("Welcome Back"),
    VICTORY("Victory"),
    ACADEMIC_SETBACK("Setback"),
    WEEKLY_REVIEW("Weekly Review")
}

fun CompanionMood.toNovaAnimState(): NovaAnimState = when (this) {
    CompanionMood.IDLE -> NovaAnimState.IDLE
    CompanionMood.HAPPY -> NovaAnimState.HAPPY
    CompanionMood.THINKING -> NovaAnimState.THINKING
    CompanionMood.FOCUSED -> NovaAnimState.STUDYING
    CompanionMood.DISAPPOINTED -> NovaAnimState.DISAPPOINTED
    CompanionMood.SLEEPING -> NovaAnimState.SLEEPING
    CompanionMood.CELEBRATING -> NovaAnimState.CELEBRATING
    CompanionMood.WORRIED -> NovaAnimState.SUSPICIOUS
    CompanionMood.MOTIVATING -> NovaAnimState.MOTIVATING
}

fun NovaAnimState.toCompanionMood(): CompanionMood = when (this) {
    NovaAnimState.IDLE, NovaAnimState.BLINK, NovaAnimState.LOOKING_AROUND -> CompanionMood.IDLE
    NovaAnimState.GREETING, NovaAnimState.HAPPY, NovaAnimState.PROUD, NovaAnimState.WELCOME_BACK -> CompanionMood.HAPPY
    NovaAnimState.THINKING, NovaAnimState.WEEKLY_REVIEW -> CompanionMood.THINKING
    NovaAnimState.STUDYING -> CompanionMood.FOCUSED
    NovaAnimState.DISAPPOINTED, NovaAnimState.CRYING, NovaAnimState.ACADEMIC_SETBACK -> CompanionMood.DISAPPOINTED
    NovaAnimState.FRUSTRATED, NovaAnimState.SUSPICIOUS, NovaAnimState.SIDE_EYE, NovaAnimState.SARCASTIC -> CompanionMood.WORRIED
    NovaAnimState.MOTIVATING -> CompanionMood.MOTIVATING
    NovaAnimState.DANCING, NovaAnimState.CELEBRATING, NovaAnimState.VICTORY -> CompanionMood.CELEBRATING
    NovaAnimState.SLEEPING -> CompanionMood.SLEEPING
}

enum class NovaAppEvent {
    APP_OPENED,
    SIGNED_IN,
    WEEKLY_PLAN_SAVED,
    TOPIC_COMPLETED,
    FOCUS_STARTED,
    FOCUS_PAUSED,
    FOCUS_ABANDONED,
    FOCUS_COMPLETED,
    DAILY_TARGET_MET,
    MISSED_TARGET,
    RETURNED_AFTER_INACTIVITY,
    AI_MESSAGE_SENT,
    AI_REPLY_RECEIVED,
    WEEKLY_IMPROVED,
    WEEKLY_DECLINED,
    SHIELD_BLOCKED
}

@Stable
data class NovaReactionState(
    val activeState: NovaAnimState = NovaAnimState.IDLE,
    val baselineState: NovaAnimState = NovaAnimState.IDLE,
    val caption: String = "Ready when you are.",
    val reactionKey: Long = 0L,
    val isTransient: Boolean = false,
    val abandonedFocusCountToday: Int = 0,
    val tapCount: Int = 0
)

data class NovaTransientOutcome(
    val state: NovaAnimState,
    val caption: String,
    val durationMs: Long
)

object NovaReactionResolver {

    fun resolveBaselineState(
        isFocusRunning: Boolean,
        isFocusActive: Boolean,
        focusDistractionMinutes: Int,
        todayStudiedMinutes: Int,
        todayTargetMinutes: Int,
        todaySetbackOnly: Boolean,
        consecutiveMissedTargetDays: Int,
        recoveryCountAfterSetbacks: Int,
        trendDirection: TrendDirection,
        currentHourOfDay: Int,
        currentStreakDays: Int
    ): NovaAnimState {
        return when {
            isFocusActive && isFocusRunning && focusDistractionMinutes >= 5 -> NovaAnimState.FRUSTRATED
            isFocusActive && isFocusRunning && focusDistractionMinutes >= 2 -> NovaAnimState.SIDE_EYE
            isFocusActive && isFocusRunning -> NovaAnimState.STUDYING
            isFocusActive && !isFocusRunning -> NovaAnimState.THINKING
            todayStudiedMinutes >= todayTargetMinutes && todayTargetMinutes > 0 -> NovaAnimState.CELEBRATING
            todaySetbackOnly -> NovaAnimState.ACADEMIC_SETBACK
            consecutiveMissedTargetDays >= 2 -> NovaAnimState.DISAPPOINTED
            currentHourOfDay >= 22 || currentHourOfDay < 5 -> NovaAnimState.SLEEPING
            recoveryCountAfterSetbacks > 0 && todayStudiedMinutes > 0 -> NovaAnimState.PROUD
            trendDirection == TrendDirection.IMPROVING && todayStudiedMinutes > 0 -> NovaAnimState.MOTIVATING
            todayStudiedMinutes > 0 || currentStreakDays > 0 -> NovaAnimState.HAPPY
            else -> NovaAnimState.IDLE
        }
    }

    fun resolveBaselineCaption(
        state: NovaAnimState,
        companionName: String,
        todayStudiedMinutes: Int,
        todayTargetMinutes: Int,
        trendDirection: TrendDirection
    ): String {
        val remaining = (todayTargetMinutes - todayStudiedMinutes).coerceAtLeast(0)
        return when (state) {
            NovaAnimState.STUDYING -> "$companionName is locked in beside you."
            NovaAnimState.CELEBRATING, NovaAnimState.VICTORY -> "Daily ${todayTargetMinutes}m goal crushed!"
            NovaAnimState.PROUD -> "Strong comeback. Keep stacking sprints."
            NovaAnimState.DISAPPOINTED, NovaAnimState.ACADEMIC_SETBACK -> "Missed targets hurt—reset with 15m now."
            NovaAnimState.CRYING -> "Ouch... don't let the streak slip away!"
            NovaAnimState.FRUSTRATED -> "Too many distractions! Eyes back on the desk."
            NovaAnimState.SUSPICIOUS -> "Wait—did you actually read that page?"
            NovaAnimState.SIDE_EYE -> "Still distracted? Timer is watching."
            NovaAnimState.SARCASTIC -> "Oh sure, scrolling counts as Physics revision."
            NovaAnimState.SLEEPING -> "Late night. Wrap up and rest well."
            NovaAnimState.MOTIVATING -> if (remaining > 0) "${remaining}m left to hit today's goal!" else "Momentum unlocked!"
            NovaAnimState.DANCING -> "Pure focus groove! Keep rolling."
            NovaAnimState.HAPPY -> if (remaining > 0) "${todayStudiedMinutes}m down • ${remaining}m to go" else "On fire today!"
            NovaAnimState.THINKING -> "Paused—resume when ready."
            NovaAnimState.GREETING, NovaAnimState.WELCOME_BACK -> "Welcome back! Ready to grind?"
            NovaAnimState.WEEKLY_REVIEW -> "Weekly report ready."
            NovaAnimState.BLINK, NovaAnimState.LOOKING_AROUND, NovaAnimState.IDLE -> when (trendDirection) {
                TrendDirection.NO_DATA -> "Pick a subject & start 25m focus."
                else -> "Today's goal: ${todayTargetMinutes}m."
            }
        }
    }

    fun resolveEventReaction(
        event: NovaAppEvent,
        abandonedCountToday: Int = 0,
        isTargetMet: Boolean = false,
        streakDays: Int = 0,
        trendDirection: TrendDirection = TrendDirection.STEADY
    ): NovaTransientOutcome = when (event) {
        NovaAppEvent.APP_OPENED -> NovaTransientOutcome(
            state = NovaAnimState.GREETING,
            caption = "Hey! Ready for deep focus?",
            durationMs = 2800L
        )
        NovaAppEvent.SIGNED_IN -> NovaTransientOutcome(
            state = NovaAnimState.WELCOME_BACK,
            caption = "Synced! Let's crush today.",
            durationMs = 3000L
        )
        NovaAppEvent.RETURNED_AFTER_INACTIVITY -> NovaTransientOutcome(
            state = NovaAnimState.SUSPICIOUS,
            caption = "Back finally? Prove it with 15m focus.",
            durationMs = 3600L
        )
        NovaAppEvent.WEEKLY_PLAN_SAVED -> NovaTransientOutcome(
            state = NovaAnimState.PROUD,
            caption = "Plan locked! Zero excuses now.",
            durationMs = 2800L
        )
        NovaAppEvent.TOPIC_COMPLETED -> NovaTransientOutcome(
            state = NovaAnimState.DANCING,
            caption = "Topic cleared! Nice momentum!",
            durationMs = 2800L
        )
        NovaAppEvent.FOCUS_STARTED -> NovaTransientOutcome(
            state = NovaAnimState.STUDYING,
            caption = "Focus mode ON. Distractions out.",
            durationMs = 2600L
        )
        NovaAppEvent.FOCUS_PAUSED -> NovaTransientOutcome(
            state = NovaAnimState.THINKING,
            caption = "Paused. Don't lose your rhythm.",
            durationMs = 2500L
        )
        NovaAppEvent.FOCUS_ABANDONED -> {
            when {
                abandonedCountToday >= 3 -> NovaTransientOutcome(
                    state = NovaAnimState.CRYING,
                    caption = "Quitting again?! Try a tiny 10m sprint instead.",
                    durationMs = 4200L
                )
                abandonedCountToday == 2 -> NovaTransientOutcome(
                    state = NovaAnimState.SARCASTIC,
                    caption = "Bold quitting strategy... how about 10m real focus?",
                    durationMs = 4000L
                )
                else -> NovaTransientOutcome(
                    state = NovaAnimState.DISAPPOINTED,
                    caption = "Session dropped. Reset with a shorter block.",
                    durationMs = 3200L
                )
            }
        }
        NovaAppEvent.FOCUS_COMPLETED -> NovaTransientOutcome(
            state = if (isTargetMet) NovaAnimState.VICTORY else NovaAnimState.CELEBRATING,
            caption = if (isTargetMet) "Daily target smashed!" else "Focus sprint banked!",
            durationMs = 3800L
        )
        NovaAppEvent.DAILY_TARGET_MET -> NovaTransientOutcome(
            state = NovaAnimState.VICTORY,
            caption = if (streakDays > 1) "${streakDays}-day streak secured!" else "Target hit!",
            durationMs = 4000L
        )
        NovaAppEvent.MISSED_TARGET -> NovaTransientOutcome(
            state = NovaAnimState.ACADEMIC_SETBACK,
            caption = "Goal slipped. Recover right now.",
            durationMs = 3400L
        )
        NovaAppEvent.AI_MESSAGE_SENT -> NovaTransientOutcome(
            state = NovaAnimState.THINKING,
            caption = "Scanning your logs & targets...",
            durationMs = 10000L
        )
        NovaAppEvent.AI_REPLY_RECEIVED -> {
            val replyMood = when {
                trendDirection == TrendDirection.IMPROVING && streakDays >= 2 -> NovaAnimState.PROUD
                trendDirection == TrendDirection.SLIPPING -> NovaAnimState.MOTIVATING
                abandonedCountToday >= 2 -> NovaAnimState.SIDE_EYE
                else -> NovaAnimState.HAPPY
            }
            NovaTransientOutcome(state = replyMood, caption = "Ready.", durationMs = 2600L)
        }
        NovaAppEvent.WEEKLY_IMPROVED -> NovaTransientOutcome(
            state = NovaAnimState.DANCING,
            caption = "Consistency up this week!",
            durationMs = 3500L
        )
        NovaAppEvent.WEEKLY_DECLINED -> NovaTransientOutcome(
            state = NovaAnimState.FRUSTRATED,
            caption = "Pace dipped—reclaim it today.",
            durationMs = 3500L
        )
        NovaAppEvent.SHIELD_BLOCKED -> NovaTransientOutcome(
            state = NovaAnimState.SIDE_EYE,
            caption = "Caught trying to sneak out! Back to work.",
            durationMs = 3600L
        )
    }

    private val tapSequence = listOf(
        NovaAnimState.GREETING,
        NovaAnimState.PROUD,
        NovaAnimState.SARCASTIC,
        NovaAnimState.DANCING,
        NovaAnimState.SUSPICIOUS,
        NovaAnimState.MOTIVATING,
        NovaAnimState.SIDE_EYE,
        NovaAnimState.CELEBRATING
    )

    fun resolveTapReaction(
        tapCount: Int,
        currentState: NovaAnimState,
        abandonedCountToday: Int,
        trendDirection: TrendDirection
    ): NovaTransientOutcome {
        val baseIndex = tapCount.coerceAtLeast(0) % tapSequence.size
        var chosen = tapSequence[baseIndex]
        if (chosen == currentState) {
            chosen = tapSequence[(baseIndex + 1) % tapSequence.size]
        }
        val caption = when (chosen) {
            NovaAnimState.GREETING -> "Hey! Books open yet?"
            NovaAnimState.PROUD -> "Keep stacking those study blocks."
            NovaAnimState.SARCASTIC -> if (abandonedCountToday > 0) "Tapping me won't finish your syllabus!" else "Less poking, more solving!"
            NovaAnimState.DANCING -> "Study groove activated!"
            NovaAnimState.SUSPICIOUS -> if (trendDirection == TrendDirection.SLIPPING) "Hmm... watching your numbers closely." else "Are you actually focused right now?"
            NovaAnimState.MOTIVATING -> "25 minutes right now beats 2 hours later."
            NovaAnimState.SIDE_EYE -> "Side-eye activated. Start a sprint."
            NovaAnimState.CELEBRATING -> "Celebrating real effort only!"
            else -> "Locked in and ready."
        }
        return NovaTransientOutcome(state = chosen, caption = caption, durationMs = 2600L)
    }
}

enum class NovaParticleKind {
    NONE,
    SPARKLES,
    THOUGHT_ORBS,
    SLEEP_Z,
    SIDE_GLINT,
    MOTIVATE_PULSE,
    TEAR_DROPS,
    MUSIC_NOTES,
    ANGER_STEAM,
    CROWN_CONFETTI
}

@Stable
data class NovaPose(
    val state: NovaAnimState,
    val bodyOffsetY: Float,
    val bodyOffsetX: Float,
    val squashX: Float,
    val squashY: Float,
    val headTiltDeg: Float,
    val leanAngleDeg: Float,
    val leftTuftDeg: Float,
    val rightTuftDeg: Float,
    val eyeLookX: Float,
    val eyeLookY: Float,
    val eyeOpenLeft: Float,
    val eyeOpenRight: Float,
    val eyeArchLeft: Float,
    val eyeArchRight: Float,
    val mouthCurve: Float,
    val mouthOpen: Float,
    val mouthSmirk: Float,
    val leftBrowLift: Float,
    val leftBrowTiltDeg: Float,
    val rightBrowLift: Float,
    val rightBrowTiltDeg: Float,
    val leftWingAngleDeg: Float,
    val leftWingLift: Float,
    val rightWingAngleDeg: Float,
    val rightWingLift: Float,
    val bookPropAlpha: Float,
    val auraAlpha: Float,
    val blushAlpha: Float,
    val crownGlow: Float,
    val particleKind: NovaParticleKind,
    val particlePhase: Float
)

/**
 * Deterministic pose geometry table covering all 22 NOVA animation states.
 * Guarantees each state has distinct silhouette posture, ear tufts, wing placement, eye gaze, brows, mouth, and particles.
 */
object NovaPoseTargets {

    data class StatePreset(
        val baseOffsetY: Float,
        val baseOffsetX: Float,
        val bobAmpY: Float,
        val swayAmpX: Float,
        val squashX: Float,
        val squashY: Float,
        val headTiltDeg: Float,
        val leanAngleDeg: Float,
        val tuftSpreadDeg: Float,
        val eyeLookX: Float,
        val eyeLookY: Float,
        val eyeOpenLeft: Float,
        val eyeOpenRight: Float,
        val eyeArchLeft: Float,
        val eyeArchRight: Float,
        val mouthCurve: Float,
        val mouthOpen: Float,
        val mouthSmirk: Float,
        val leftBrowLift: Float,
        val leftBrowTiltDeg: Float,
        val rightBrowLift: Float,
        val rightBrowTiltDeg: Float,
        val leftWingAngleDeg: Float,
        val leftWingLift: Float,
        val rightWingAngleDeg: Float,
        val rightWingLift: Float,
        val bookPropAlpha: Float,
        val auraAlpha: Float,
        val blushAlpha: Float,
        val crownGlow: Float,
        val particleKind: NovaParticleKind,
        val cycleMs: Int
    )

    fun presetFor(state: NovaAnimState): StatePreset = when (state) {
        NovaAnimState.IDLE -> StatePreset(
            0f, 0f, 0.014f, 0f, 1.0f, 1.0f, 0f, 0f, 0f,
            0f, 0f, 1f, 1f, 0f, 0f, 0.35f, 0f, 0f,
            0.05f, -3f, 0.05f, 3f, 16f, 0f, -16f, 0f,
            0f, 0.10f, 0.35f, 0.45f, NovaParticleKind.NONE, 2400
        )

        NovaAnimState.BLINK -> StatePreset(
            0.004f, 0f, 0.006f, 0f, 1.02f, 0.98f, 0f, 0f, -2f,
            0f, 0.05f, 0.08f, 0.08f, 0f, 0f, 0.28f, 0f, 0f,
            -0.06f, 0f, -0.06f, 0f, 14f, -0.04f, -14f, -0.04f,
            0f, 0.08f, 0.30f, 0.40f, NovaParticleKind.NONE, 1400
        )

        NovaAnimState.LOOKING_AROUND -> StatePreset(
            -0.004f, 0f, 0.010f, 0.015f, 0.99f, 1.01f, 6f, 2f, 6f,
            0.55f, -0.10f, 1.04f, 1.04f, 0f, 0f, 0.15f, 0.15f, 0f,
            0.22f, 4f, 0.35f, -4f, 24f, 0.08f, -24f, 0.08f,
            0f, 0.12f, 0.28f, 0.55f, NovaParticleKind.THOUGHT_ORBS, 2100
        )

        NovaAnimState.GREETING -> StatePreset(
            -0.028f, 0f, 0.025f, 0f, 0.97f, 1.03f, -6f, -3f, 12f,
            0f, -0.06f, 1.06f, 1.06f, 0f, 0f, 0.90f, 0.55f, 0f,
            0.35f, -7f, 0.35f, 7f, 26f, 0.12f, -134f, 0.88f,
            0f, 0.20f, 0.70f, 0.85f, NovaParticleKind.SPARKLES, 950
        )

        NovaAnimState.THINKING -> StatePreset(
            -0.008f, 0f, 0.012f, 0f, 0.99f, 1.01f, 11f, 3.5f, -6f,
            0.44f, -0.46f, 0.96f, 0.96f, 0f, 0f, 0.04f, 0.22f, 0.18f,
            0.12f, 6f, 0.62f, -12f, 20f, 0.05f, -78f, 0.56f,
            0f, 0.14f, 0.25f, 0.65f, NovaParticleKind.THOUGHT_ORBS, 1900
        )

        NovaAnimState.STUDYING -> StatePreset(
            0.012f, 0f, 0.008f, 0f, 1.02f, 0.98f, 4.5f, 5.5f, -3f,
            0f, 0.38f, 0.90f, 0.90f, 0f, 0f, 0.20f, 0f, 0f,
            -0.16f, 10f, -0.16f, -10f, 50f, 0.34f, -50f, 0.34f,
            1f, 0.20f, 0.32f, 0.70f, NovaParticleKind.NONE, 2100
        )

        NovaAnimState.HAPPY -> StatePreset(
            -0.022f, 0f, 0.026f, 0f, 1.02f, 0.99f, -4f, -1.5f, 10f,
            0f, -0.05f, 0.96f, 0.96f, 1f, 1f, 0.95f, 0.70f, 0f,
            0.42f, -6f, 0.42f, 6f, 72f, 0.48f, -72f, 0.48f,
            0f, 0.18f, 0.80f, 0.80f, NovaParticleKind.SPARKLES, 920
        )

        NovaAnimState.PROUD -> StatePreset(
            -0.018f, 0f, 0.016f, 0f, 0.98f, 1.04f, -5f, -4f, 14f,
            0.10f, -0.16f, 0.88f, 0.88f, 0f, 0f, 0.72f, 0.12f, 0.40f,
            0.46f, -9f, 0.46f, 9f, 46f, 0.25f, -112f, 0.72f,
            0f, 0.26f, 0.45f, 0.95f, NovaParticleKind.MOTIVATE_PULSE, 1300
        )

        NovaAnimState.DISAPPOINTED -> StatePreset(
            0.036f, 0f, 0.008f, 0f, 1.04f, 0.94f, -8f, -4.5f, -22f,
            -0.14f, 0.34f, 0.62f, 0.62f, 0f, 0f, -0.74f, 0f, 0f,
            0.26f, -18f, 0.26f, 18f, 8f, -0.16f, -8f, -0.16f,
            0f, 0.02f, 0.12f, 0.15f, NovaParticleKind.NONE, 2600
        )

        NovaAnimState.CRYING -> StatePreset(
            0.044f, 0f, 0.012f, 0.010f, 1.06f, 0.92f, -10f, -5f, -26f,
            0f, 0.42f, 0.34f, 0.34f, 0f, 0f, -0.92f, 0.45f, 0f,
            0.40f, -24f, 0.40f, 24f, 42f, 0.18f, -42f, 0.18f,
            0f, 0.04f, 0.85f, 0.10f, NovaParticleKind.TEAR_DROPS, 900
        )

        NovaAnimState.FRUSTRATED -> StatePreset(
            0.010f, 0f, 0.018f, 0.012f, 1.05f, 0.95f, 4f, 5f, -16f,
            0f, 0.04f, 0.78f, 0.78f, 0f, 0f, -0.78f, 0.32f, 0f,
            -0.34f, 24f, -0.34f, -24f, 64f, 0.32f, -64f, 0.32f,
            0f, 0.18f, 0.62f, 0.30f, NovaParticleKind.ANGER_STEAM, 720
        )

        NovaAnimState.SUSPICIOUS -> StatePreset(
            -0.004f, 0f, 0.008f, 0f, 1.00f, 1.01f, 8f, 3f, 4f,
            0.42f, -0.08f, 0.48f, 0.98f, 0f, 0f, -0.10f, 0f, 0.42f,
            -0.28f, 16f, 0.56f, -12f, 32f, 0.14f, -22f, 0f,
            0f, 0.12f, 0.20f, 0.55f, NovaParticleKind.SIDE_GLINT, 1800
        )

        NovaAnimState.SIDE_EYE -> StatePreset(
            0f, 0f, 0.009f, 0f, 1.01f, 0.99f, -6f, -2f, 2f,
            -0.78f, 0.02f, 0.70f, 0.70f, 0f, 0f, -0.18f, 0f, 0.55f,
            0.08f, 4f, 0.26f, -6f, 20f, 0.05f, -54f, 0.26f,
            0f, 0.10f, 0.18f, 0.50f, NovaParticleKind.SIDE_GLINT, 1700
        )

        NovaAnimState.SARCASTIC -> StatePreset(
            -0.010f, 0f, 0.015f, 0f, 1.01f, 0.99f, 12f, 5f, 7f,
            -0.55f, -0.14f, 0.62f, 0.94f, 0f, 0f, 0.45f, 0.06f, 0.95f,
            -0.24f, 15f, 0.72f, -15f, 58f, 0.24f, -96f, 0.56f,
            0f, 0.16f, 0.38f, 0.75f, NovaParticleKind.SIDE_GLINT, 1350
        )

        NovaAnimState.MOTIVATING -> StatePreset(
            -0.026f, 0f, 0.026f, 0f, 0.98f, 1.03f, -5f, -3f, 13f,
            0f, -0.08f, 1.05f, 0.14f, 0f, 1f, 0.88f, 0.46f, 0.25f,
            0.40f, -8f, 0.22f, 6f, 34f, 0.16f, -132f, 0.84f,
            0f, 0.26f, 0.65f, 0.95f, NovaParticleKind.MOTIVATE_PULSE, 860
        )

        NovaAnimState.DANCING -> StatePreset(
            -0.030f, 0f, 0.036f, 0.032f, 0.96f, 1.05f, 7f, 6f, 15f,
            0.22f, -0.08f, 0.96f, 0.96f, 1f, 0f, 0.96f, 0.76f, 0f,
            0.48f, -10f, 0.48f, 10f, 128f, 0.82f, -128f, 0.82f,
            0f, 0.28f, 0.82f, 1.0f, NovaParticleKind.MUSIC_NOTES, 640
        )

        NovaAnimState.CELEBRATING -> StatePreset(
            -0.052f, 0f, 0.044f, 0f, 0.94f, 1.07f, 0f, 0f, 18f,
            0f, -0.12f, 1f, 1f, 1f, 1f, 1.0f, 0.90f, 0f,
            0.60f, -10f, 0.60f, 10f, 145f, 0.95f, -145f, 0.95f,
            0f, 0.30f, 0.90f, 1.0f, NovaParticleKind.SPARKLES, 680
        )

        NovaAnimState.SLEEPING -> StatePreset(
            0.028f, 0f, 0.011f, 0f, 1.03f, 0.96f, 9f, 4f, -12f,
            0f, 0.20f, 0f, 0f, 0f, 0f, 0.08f, 0.28f, 0f,
            -0.08f, -4f, -0.08f, 4f, 12f, -0.10f, -12f, -0.10f,
            0f, 0.06f, 0.45f, 0.20f, NovaParticleKind.SLEEP_Z, 2800
        )

        NovaAnimState.WELCOME_BACK -> StatePreset(
            -0.036f, 0f, 0.030f, 0.012f, 0.95f, 1.05f, -8f, -4f, 14f,
            -0.12f, -0.06f, 1.08f, 1.08f, 0f, 0f, 0.96f, 0.64f, 0f,
            0.52f, -9f, 0.52f, 9f, 138f, 0.90f, -138f, 0.90f,
            0f, 0.28f, 0.78f, 1.0f, NovaParticleKind.SPARKLES, 820
        )

        NovaAnimState.VICTORY -> StatePreset(
            -0.060f, 0f, 0.048f, 0f, 0.93f, 1.08f, -3f, 0f, 22f,
            0f, -0.18f, 1.05f, 1.05f, 1f, 1f, 1.0f, 0.96f, 0f,
            0.68f, -12f, 0.68f, 12f, 155f, 1.0f, -155f, 1.0f,
            0f, 0.36f, 0.92f, 1.0f, NovaParticleKind.CROWN_CONFETTI, 620
        )

        NovaAnimState.ACADEMIC_SETBACK -> StatePreset(
            0.040f, 0f, 0.007f, 0f, 1.05f, 0.93f, -11f, -6f, -20f,
            0.22f, 0.38f, 0.56f, 0.56f, 0f, 0f, -0.82f, 0.14f, 0f,
            0.18f, -20f, 0.18f, 20f, 10f, -0.14f, -38f, 0.10f,
            0f, 0.04f, 0.20f, 0.18f, NovaParticleKind.NONE, 2400
        )

        NovaAnimState.WEEKLY_REVIEW -> StatePreset(
            -0.012f, 0f, 0.014f, 0f, 0.99f, 1.01f, 6f, 2f, 5f,
            0.28f, 0.18f, 0.94f, 0.94f, 0f, 0f, 0.32f, 0.08f, 0.12f,
            0.20f, -4f, 0.34f, -8f, 44f, 0.28f, -92f, 0.52f,
            0.85f, 0.20f, 0.36f, 0.85f, NovaParticleKind.THOUGHT_ORBS, 1700
        )
    }

    /**
     * Returns unique geometric fingerprint per [NovaAnimState] for automated regression tests.
     */
    fun signatureTuple(state: NovaAnimState): List<Any> {
        val p = presetFor(state)
        return listOf(
            p.baseOffsetY,
            p.headTiltDeg,
            p.tuftSpreadDeg,
            p.eyeLookX,
            p.eyeLookY,
            p.eyeOpenLeft,
            p.eyeOpenRight,
            p.eyeArchLeft,
            p.eyeArchRight,
            p.mouthCurve,
            p.mouthOpen,
            p.mouthSmirk,
            p.leftBrowTiltDeg,
            p.rightBrowLift,
            p.leftWingAngleDeg,
            p.rightWingAngleDeg,
            p.bookPropAlpha,
            p.particleKind
        )
    }
}

@Composable
fun rememberNovaCharacterPose(
    state: NovaAnimState,
    reducedMotion: Boolean,
    reactionKey: Long = 0L
): NovaPose = rememberNovaPoseProvider(
    state = state,
    reducedMotion = reducedMotion,
    reactionKey = reactionKey
).invoke()

/**
 * Returns a lambda that computes the current [NovaPose] on demand.
 * Invoke inside `Canvas { ... }` so per-frame phase and spring ticks trigger Draw-phase
 * invalidation only, avoiding 60fps Compose recomposition and layout passes.
 */
@Composable
fun rememberNovaPoseProvider(
    state: NovaAnimState,
    reducedMotion: Boolean,
    reactionKey: Long = 0L
): () -> NovaPose {
    val preset = remember(state) { NovaPoseTargets.presetFor(state) }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleActive by remember {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isLifecycleActive = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val phaseState = remember { mutableFloatStateOf(0f) }
    val idleGlanceXState = remember { mutableFloatStateOf(0f) }
    val idleGlanceYState = remember { mutableFloatStateOf(0f) }
    val blinkAnim = remember { Animatable(0f) }
    val burstHop = remember { Animatable(0f) }
    val burstSquash = remember { Animatable(0f) }
    val waveSwing = remember { Animatable(0f) }

    // Continuous motion clock (auto-pauses cleanly in background or reducedMotion)
    LaunchedEffect(state, reducedMotion, isLifecycleActive) {
        if (reducedMotion || !isLifecycleActive) {
            phaseState.floatValue = 0f
            return@LaunchedEffect
        }
        var lastTime = System.nanoTime()
        val cycleSec = preset.cycleMs / 1000f
        while (true) {
            androidx.compose.runtime.withFrameNanos { frameNanos ->
                val dt = ((frameNanos - lastTime).coerceIn(0L, 64_000_000L)) / 1_000_000_000f
                lastTime = frameNanos
                phaseState.floatValue = (phaseState.floatValue + dt / cycleSec) % 1f
            }
        }
    }

    // Natural blinking and idle eye scan
    LaunchedEffect(state, reducedMotion, isLifecycleActive) {
        if (reducedMotion || !isLifecycleActive) {
            blinkAnim.snapTo(0f)
            idleGlanceXState.floatValue = 0f
            idleGlanceYState.floatValue = 0f
            return@LaunchedEffect
        }
        var cycleIdx = 0
        val glancePattern = listOf(0f, 0.42f, 0f, -0.40f, 0f, 0.24f)
        while (true) {
            val waitMs = if (state == NovaAnimState.LOOKING_AROUND) 1300L else 3000L + (cycleIdx % 3) * 420L
            kotlinx.coroutines.delay(waitMs)
            if (state == NovaAnimState.IDLE || state == NovaAnimState.LOOKING_AROUND) {
                cycleIdx++
                idleGlanceXState.floatValue = glancePattern[cycleIdx % glancePattern.size]
                idleGlanceYState.floatValue = if (cycleIdx % 3 == 1) -0.16f else 0.04f
            } else {
                idleGlanceXState.floatValue = 0f
                idleGlanceYState.floatValue = 0f
            }
            if (state != NovaAnimState.SLEEPING &&
                state != NovaAnimState.HAPPY &&
                state != NovaAnimState.CELEBRATING &&
                state != NovaAnimState.VICTORY
            ) {
                blinkAnim.animateTo(1f, tween(durationMillis = 60, easing = FastOutSlowInEasing))
                blinkAnim.animateTo(0f, tween(durationMillis = 95, easing = FastOutSlowInEasing))
            }
        }
    }

    // Distinct entrance choreography on state transition or tap
    LaunchedEffect(state, reactionKey, reducedMotion, isLifecycleActive) {
        if (reducedMotion || !isLifecycleActive) {
            burstHop.snapTo(0f)
            burstSquash.snapTo(0f)
            waveSwing.snapTo(0f)
            return@LaunchedEffect
        }
        when (state) {
            NovaAnimState.GREETING, NovaAnimState.WELCOME_BACK -> {
                burstSquash.animateTo(-0.12f, tween(85))
                burstHop.animateTo(-0.08f, tween(160, easing = FastOutSlowInEasing))
                burstSquash.animateTo(0.08f, tween(120))
                burstHop.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
                burstSquash.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
                repeat(2) {
                    waveSwing.animateTo(1f, tween(165, easing = FastOutSlowInEasing))
                    waveSwing.animateTo(-0.85f, tween(165, easing = FastOutSlowInEasing))
                }
                waveSwing.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
            }

            NovaAnimState.CELEBRATING, NovaAnimState.VICTORY -> {
                burstSquash.animateTo(-0.16f, tween(80))
                burstHop.animateTo(-0.11f, tween(175, easing = FastOutSlowInEasing))
                burstSquash.animateTo(0.12f, tween(130))
                burstHop.animateTo(0f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow))
                burstSquash.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
            }

            NovaAnimState.DANCING -> {
                repeat(3) {
                    waveSwing.animateTo(1f, tween(180))
                    waveSwing.animateTo(-1f, tween(180))
                }
                waveSwing.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
            }

            NovaAnimState.SARCASTIC, NovaAnimState.SIDE_EYE, NovaAnimState.SUSPICIOUS -> {
                waveSwing.animateTo(0.8f, tween(140))
                waveSwing.animateTo(-0.35f, tween(160))
                waveSwing.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
            }

            NovaAnimState.FRUSTRATED -> {
                repeat(3) {
                    waveSwing.animateTo(0.65f, tween(65))
                    waveSwing.animateTo(-0.65f, tween(65))
                }
                waveSwing.animateTo(0f, tween(90))
            }

            NovaAnimState.MOTIVATING, NovaAnimState.PROUD, NovaAnimState.HAPPY -> {
                burstSquash.animateTo(-0.08f, tween(75))
                burstHop.animateTo(-0.05f, tween(135))
                burstHop.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
                burstSquash.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
            }

            else -> {
                burstHop.animateTo(0f, spring())
                burstSquash.animateTo(0f, spring())
                waveSwing.animateTo(0f, spring())
            }
        }
    }

    val springSpec = remember { spring<Float>(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow) }
    val smoothHeadTiltState = animateFloatAsState(preset.headTiltDeg, springSpec, label = "head_tilt")
    val smoothLeanState = animateFloatAsState(preset.leanAngleDeg, springSpec, label = "lean")
    val smoothTuftSpreadState = animateFloatAsState(preset.tuftSpreadDeg, springSpec, label = "tufts")
    val smoothMouthCurveState = animateFloatAsState(preset.mouthCurve, springSpec, label = "mouth_curve")
    val smoothMouthOpenState = animateFloatAsState(preset.mouthOpen, springSpec, label = "mouth_open")
    val smoothMouthSmirkState = animateFloatAsState(preset.mouthSmirk, springSpec, label = "mouth_smirk")
    val smoothLeftWingState = animateFloatAsState(preset.leftWingAngleDeg, springSpec, label = "left_wing")
    val smoothRightWingState = animateFloatAsState(preset.rightWingAngleDeg, springSpec, label = "right_wing")
    val smoothLeftWingLiftState = animateFloatAsState(preset.leftWingLift, springSpec, label = "left_lift")
    val smoothRightWingLiftState = animateFloatAsState(preset.rightWingLift, springSpec, label = "right_lift")
    val smoothBookAlphaState = animateFloatAsState(preset.bookPropAlpha, tween(260), label = "book_alpha")
    val smoothAuraAlphaState = animateFloatAsState(preset.auraAlpha, tween(300), label = "aura_alpha")
    val smoothBlushAlphaState = animateFloatAsState(preset.blushAlpha, tween(260), label = "blush_alpha")
    val smoothCrownGlowState = animateFloatAsState(preset.crownGlow, tween(280), label = "crown_glow")
    val smoothLookXState = animateFloatAsState(
        targetValue = if (state == NovaAnimState.IDLE || state == NovaAnimState.LOOKING_AROUND) idleGlanceXState.floatValue else preset.eyeLookX,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "look_x"
    )
    val smoothLookYState = animateFloatAsState(
        targetValue = if (state == NovaAnimState.IDLE || state == NovaAnimState.LOOKING_AROUND) idleGlanceYState.floatValue else preset.eyeLookY,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "look_y"
    )
    val smoothEyeOpenLeftState = animateFloatAsState(preset.eyeOpenLeft, tween(170), label = "eye_open_l")
    val smoothEyeOpenRightState = animateFloatAsState(preset.eyeOpenRight, tween(170), label = "eye_open_r")
    val smoothArchLeftState = animateFloatAsState(preset.eyeArchLeft, tween(190), label = "eye_arch_l")
    val smoothArchRightState = animateFloatAsState(preset.eyeArchRight, tween(190), label = "eye_arch_r")
    val smoothBrowLiftLState = animateFloatAsState(preset.leftBrowLift, springSpec, label = "brow_lift_l")
    val smoothBrowTiltLState = animateFloatAsState(preset.leftBrowTiltDeg, springSpec, label = "brow_tilt_l")
    val smoothBrowLiftRState = animateFloatAsState(preset.rightBrowLift, springSpec, label = "brow_lift_r")
    val smoothBrowTiltRState = animateFloatAsState(preset.rightBrowTiltDeg, springSpec, label = "brow_tilt_r")

    return remember(state, reducedMotion, preset) {
        {
            computeNovaPose(
                state = state,
                reducedMotion = reducedMotion,
                preset = preset,
                phase = phaseState.floatValue,
                blinkFraction = blinkAnim.value,
                burstHopVal = burstHop.value,
                burstSquashVal = burstSquash.value,
                waveSwingVal = waveSwing.value,
                smoothHeadTilt = smoothHeadTiltState.value,
                smoothLean = smoothLeanState.value,
                smoothTuftSpread = smoothTuftSpreadState.value,
                smoothMouthCurve = smoothMouthCurveState.value,
                smoothMouthOpen = smoothMouthOpenState.value,
                smoothMouthSmirk = smoothMouthSmirkState.value,
                smoothLeftWing = smoothLeftWingState.value,
                smoothRightWing = smoothRightWingState.value,
                smoothLeftWingLift = smoothLeftWingLiftState.value,
                smoothRightWingLift = smoothRightWingLiftState.value,
                smoothBookAlpha = smoothBookAlphaState.value,
                smoothAuraAlpha = smoothAuraAlphaState.value,
                smoothBlushAlpha = smoothBlushAlphaState.value,
                smoothCrownGlow = smoothCrownGlowState.value,
                smoothLookX = smoothLookXState.value,
                smoothLookY = smoothLookYState.value,
                smoothEyeOpenLeft = smoothEyeOpenLeftState.value,
                smoothEyeOpenRight = smoothEyeOpenRightState.value,
                smoothArchLeft = smoothArchLeftState.value,
                smoothArchRight = smoothArchRightState.value,
                smoothBrowLiftL = smoothBrowLiftLState.value,
                smoothBrowTiltL = smoothBrowTiltLState.value,
                smoothBrowLiftR = smoothBrowLiftRState.value,
                smoothBrowTiltR = smoothBrowTiltRState.value
            )
        }
    }
}

private fun computeNovaPose(
    state: NovaAnimState,
    reducedMotion: Boolean,
    preset: NovaPoseTargets.StatePreset,
    phase: Float,
    blinkFraction: Float,
    burstHopVal: Float,
    burstSquashVal: Float,
    waveSwingVal: Float,
    smoothHeadTilt: Float,
    smoothLean: Float,
    smoothTuftSpread: Float,
    smoothMouthCurve: Float,
    smoothMouthOpen: Float,
    smoothMouthSmirk: Float,
    smoothLeftWing: Float,
    smoothRightWing: Float,
    smoothLeftWingLift: Float,
    smoothRightWingLift: Float,
    smoothBookAlpha: Float,
    smoothAuraAlpha: Float,
    smoothBlushAlpha: Float,
    smoothCrownGlow: Float,
    smoothLookX: Float,
    smoothLookY: Float,
    smoothEyeOpenLeft: Float,
    smoothEyeOpenRight: Float,
    smoothArchLeft: Float,
    smoothArchRight: Float,
    smoothBrowLiftL: Float,
    smoothBrowTiltL: Float,
    smoothBrowLiftR: Float,
    smoothBrowTiltR: Float
): NovaPose {
    val waveSin = if (reducedMotion) 0f else sin(phase * 2f * PI.toFloat())
    val waveCos = if (reducedMotion) 1f else cos(phase * 2f * PI.toFloat())

    val dynamicLookX = when {
        reducedMotion -> preset.eyeLookX
        state == NovaAnimState.STUDYING -> smoothLookX + waveSin * 0.32f
        state == NovaAnimState.THINKING -> smoothLookX + waveSin * 0.14f
        state == NovaAnimState.LOOKING_AROUND -> smoothLookX + waveSin * 0.25f
        else -> smoothLookX
    }

    val breatheY = if (reducedMotion) 0f else waveSin * preset.bobAmpY
    val swayX = if (reducedMotion) 0f else preset.baseOffsetX + waveSin * preset.swayAmpX
    val breatheSquash = if (reducedMotion) 0f else waveCos * (if (state == NovaAnimState.SLEEPING) 0.03f else 0.015f)
    val tuftFlutter = if (reducedMotion) 0f else waveSin * when (state) {
        NovaAnimState.CELEBRATING, NovaAnimState.VICTORY, NovaAnimState.DANCING -> 11f
        NovaAnimState.GREETING, NovaAnimState.WELCOME_BACK -> 8f
        NovaAnimState.FRUSTRATED -> waveSwingVal * 7f
        else -> 3.5f
    }

    val rightWingWave = when (state) {
        NovaAnimState.GREETING, NovaAnimState.WELCOME_BACK -> waveSwingVal * 20f + waveSin * 14f
        NovaAnimState.DANCING -> waveSin * 28f
        NovaAnimState.CELEBRATING, NovaAnimState.VICTORY -> waveSin * 16f
        NovaAnimState.MOTIVATING, NovaAnimState.PROUD -> waveSin * 10f
        NovaAnimState.SARCASTIC, NovaAnimState.SIDE_EYE -> waveSwingVal * 10f + waveSin * 5f
        else -> waveSin * 3f
    }
    val leftWingWave = when (state) {
        NovaAnimState.DANCING -> -waveSin * 28f
        NovaAnimState.CELEBRATING, NovaAnimState.VICTORY -> -waveSin * 16f
        NovaAnimState.HAPPY -> -waveSin * 10f
        NovaAnimState.FRUSTRATED -> waveSwingVal * 12f
        else -> -waveSin * 2.5f
    }

    val trembleTilt = if (reducedMotion || state != NovaAnimState.CRYING) 0f else waveSin * 3.2f

    return NovaPose(
        state = state,
        bodyOffsetY = preset.baseOffsetY + breatheY + burstHopVal,
        bodyOffsetX = swayX,
        squashX = preset.squashX - burstSquashVal * 0.65f + breatheSquash,
        squashY = preset.squashY + burstSquashVal - breatheSquash * 0.8f,
        headTiltDeg = smoothHeadTilt + trembleTilt + if (reducedMotion) 0f else waveSin * when (state) {
            NovaAnimState.DANCING -> 9f
            NovaAnimState.HAPPY, NovaAnimState.CELEBRATING, NovaAnimState.VICTORY -> 4.5f
            NovaAnimState.SARCASTIC -> 4f + waveSwingVal * 5f
            NovaAnimState.SLEEPING -> 2.2f
            else -> 1.8f
        },
        leanAngleDeg = smoothLean + if (reducedMotion) 0f else when (state) {
            NovaAnimState.DANCING -> waveSin * 7f
            NovaAnimState.FRUSTRATED -> waveSwingVal * 4f
            else -> 0f
        },
        leftTuftDeg = -28f - smoothTuftSpread + tuftFlutter,
        rightTuftDeg = 28f + smoothTuftSpread - tuftFlutter,
        eyeLookX = dynamicLookX.coerceIn(-0.85f, 0.85f),
        eyeLookY = smoothLookY.coerceIn(-0.85f, 0.85f),
        eyeOpenLeft = (smoothEyeOpenLeft * (1f - blinkFraction)).coerceIn(0f, 1.15f),
        eyeOpenRight = (smoothEyeOpenRight * (1f - blinkFraction)).coerceIn(0f, 1.15f),
        eyeArchLeft = smoothArchLeft,
        eyeArchRight = smoothArchRight,
        mouthCurve = smoothMouthCurve,
        mouthOpen = smoothMouthOpen,
        mouthSmirk = smoothMouthSmirk,
        leftBrowLift = smoothBrowLiftL,
        leftBrowTiltDeg = smoothBrowTiltL,
        rightBrowLift = smoothBrowLiftR,
        rightBrowTiltDeg = smoothBrowTiltR,
        leftWingAngleDeg = smoothLeftWing + leftWingWave,
        leftWingLift = smoothLeftWingLift,
        rightWingAngleDeg = smoothRightWing + rightWingWave,
        rightWingLift = smoothRightWingLift,
        bookPropAlpha = smoothBookAlpha,
        auraAlpha = smoothAuraAlpha,
        blushAlpha = smoothBlushAlpha,
        crownGlow = smoothCrownGlow,
        particleKind = if (reducedMotion) NovaParticleKind.NONE else preset.particleKind,
        particlePhase = phase
    )
}
