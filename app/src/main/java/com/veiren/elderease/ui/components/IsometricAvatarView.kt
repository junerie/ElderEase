package com.veiren.elderease.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.abs
import kotlin.math.sin

enum class AvatarMode {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    EMERGENCY
}

/**
 * Custom Compose Canvas isometric 3D companion character with animated blinking eyes (mata),
 * voice-reactive / TTS-synchronized mouth (bibig), floating bob, and mode-reactive aura.
 */
@Composable
fun IsometricAvatarView(
    mode: AvatarMode,
    audioRmsLevel: Float = 0f,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "isometric_avatar")

    val bobPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bob"
    )

    val blinkCycle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blink"
    )

    val talkPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "talk"
    )

    val wavePulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse"
    )

    val smoothRms by animateFloatAsState(
        targetValue = audioRmsLevel.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 90),
        label = "rms"
    )

    // Blink happens briefly around 0.92..0.98 of each 3.4s cycle
    val eyeOpenRatio = when {
        blinkCycle in 0.92f..0.95f -> 1f - ((blinkCycle - 0.92f) / 0.03f)
        blinkCycle in 0.95f..0.98f -> (blinkCycle - 0.95f) / 0.03f
        else -> 1f
    }.coerceIn(0.08f, 1f)

    val accentColor = when (mode) {
        AvatarMode.IDLE -> Color(0xFF1F6E66)
        AvatarMode.LISTENING -> Color(0xFF2B8A7E)
        AvatarMode.THINKING -> Color(0xFFA65A17)
        AvatarMode.SPEAKING -> Color(0xFF2C6E49)
        AvatarMode.EMERGENCY -> Color(0xFFC0392B)
    }

    val topFaceColor = when (mode) {
        AvatarMode.EMERGENCY -> Color(0xFFFDECEA)
        AvatarMode.LISTENING -> Color(0xFFE3F1EE)
        AvatarMode.THINKING -> Color(0xFFFDF2E4)
        AvatarMode.SPEAKING -> Color(0xFFE6F3EB)
        AvatarMode.IDLE -> Color(0xFFD7ECE7)
    }
    val leftFaceColor = when (mode) {
        AvatarMode.EMERGENCY -> Color(0xFFE57368)
        AvatarMode.LISTENING -> Color(0xFF56B0A4)
        AvatarMode.THINKING -> Color(0xFFE3A15D)
        AvatarMode.SPEAKING -> Color(0xFF5EAA7D)
        AvatarMode.IDLE -> Color(0xFF479D93)
    }
    val rightFaceColor = when (mode) {
        AvatarMode.EMERGENCY -> Color(0xFFC0392B)
        AvatarMode.LISTENING -> Color(0xFF1F6E66)
        AvatarMode.THINKING -> Color(0xFFA65A17)
        AvatarMode.SPEAKING -> Color(0xFF2C6E49)
        AvatarMode.IDLE -> Color(0xFF17554F)
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val unit = minOf(w, h)

        val bobOffset = sin(bobPhase) * unit * 0.025f
        val cx = w * 0.5f
        val cy = h * 0.50f + bobOffset

        // Listening / Speaking / Emergency concentric sound ripples
        if (mode == AvatarMode.LISTENING || mode == AvatarMode.SPEAKING || mode == AvatarMode.EMERGENCY) {
            val rippleBoost = if (mode == AvatarMode.LISTENING) smoothRms * 0.14f else 0.06f
            for (ring in 0..1) {
                val p = (wavePulse + ring * 0.5f) % 1f
                val radius = unit * (0.28f + p * 0.20f + rippleBoost)
                drawCircle(
                    color = accentColor.copy(alpha = (1f - p) * 0.35f),
                    radius = radius,
                    center = Offset(cx, cy),
                    style = Stroke(width = unit * 0.014f)
                )
            }
        }

        // Ground shadow (scales slightly with bob height)
        val shadowScale = 1f - (bobOffset / (unit * 0.15f))
        drawOval(
            color = Color.Black.copy(alpha = 0.16f),
            topLeft = Offset(cx - unit * 0.25f * shadowScale, h * 0.84f),
            size = Size(unit * 0.50f * shadowScale, unit * 0.09f * shadowScale)
        )

        // Isometric Cube Geometry (2:1 isometric projection)
        val dx = unit * 0.25f
        val dy = unit * 0.135f
        val depth = unit * 0.28f

        val topCenter = Offset(cx, cy - depth * 0.58f)
        val topRight = Offset(cx + dx, topCenter.y + dy)
        val topBottom = Offset(cx, topCenter.y + dy * 2f)
        val topLeft = Offset(cx - dx, topCenter.y + dy)

        val bottomLeft = Offset(topLeft.x, topLeft.y + depth)
        val bottomCenter = Offset(topBottom.x, topBottom.y + depth)
        val bottomRight = Offset(topRight.x, topRight.y + depth)

        // Top face
        val topPath = Path().apply {
            moveTo(topCenter.x, topCenter.y)
            lineTo(topRight.x, topRight.y)
            lineTo(topBottom.x, topBottom.y)
            lineTo(topLeft.x, topLeft.y)
            close()
        }
        drawPath(topPath, color = topFaceColor)

        // Left face (Main face with eyes & mouth facing the user slightly from the left-front)
        val leftPath = Path().apply {
            moveTo(topLeft.x, topLeft.y)
            lineTo(topBottom.x, topBottom.y)
            lineTo(bottomCenter.x, bottomCenter.y)
            lineTo(bottomLeft.x, bottomLeft.y)
            close()
        }
        drawPath(leftPath, color = leftFaceColor)

        // Right face (Side depth plane)
        val rightPath = Path().apply {
            moveTo(topBottom.x, topBottom.y)
            lineTo(topRight.x, topRight.y)
            lineTo(bottomRight.x, bottomRight.y)
            lineTo(bottomCenter.x, bottomCenter.y)
            close()
        }
        drawPath(rightPath, color = rightFaceColor)

        // Crisp isometric edge outlines
        val strokeWidth = unit * 0.012f
        val outlineColor = Color.White.copy(alpha = 0.65f)
        drawPath(topPath, color = outlineColor, style = Stroke(width = strokeWidth, join = StrokeJoin.Round))
        drawPath(leftPath, color = outlineColor, style = Stroke(width = strokeWidth, join = StrokeJoin.Round))
        drawPath(rightPath, color = outlineColor, style = Stroke(width = strokeWidth, join = StrokeJoin.Round))

        // Cute Antenna Stem + Glowing Orb on top face
        val antennaBase = Offset(cx, topCenter.y + dy)
        val antennaTip = Offset(cx, antennaBase.y - unit * 0.12f)
        drawLine(
            color = rightFaceColor,
            start = antennaBase,
            end = antennaTip,
            strokeWidth = unit * 0.022f,
            cap = StrokeCap.Round
        )
        val orbRadius = unit * (0.042f + if (mode == AvatarMode.LISTENING) smoothRms * 0.018f else 0f)
        drawCircle(
            color = accentColor.copy(alpha = 0.30f),
            radius = orbRadius * 1.6f,
            center = antennaTip
        )
        drawCircle(
            color = accentColor,
            radius = orbRadius,
            center = antennaTip
        )

        // Helper to map (u, v) in [0..1]x[0..1] onto the Left Isometric Face!
        // u goes left->right across face (topLeft -> topBottom), v goes top->bottom.
        fun facePoint(u: Float, v: Float): Offset {
            val x = topLeft.x + (topBottom.x - topLeft.x) * u
            val topY = topLeft.y + (topBottom.y - topLeft.y) * u
            val y = topY + depth * v
            return Offset(x, y)
        }

        // Friendly inner visor screen on the Left Isometric Face
        val visorPath = Path().apply {
            val p1 = facePoint(0.11f, 0.14f)
            val p2 = facePoint(0.89f, 0.14f)
            val p3 = facePoint(0.89f, 0.86f)
            val p4 = facePoint(0.11f, 0.86f)
            moveTo(p1.x, p1.y)
            lineTo(p2.x, p2.y)
            lineTo(p3.x, p3.y)
            lineTo(p4.x, p4.y)
            close()
        }
        drawPath(visorPath, color = Color(0xFF132226))

        // Eyes (Mata) on the Isometric Visor
        val pupilShiftU = when (mode) {
            AvatarMode.THINKING -> sin(bobPhase * 1.5f) * 0.03f
            else -> 0f
        }
        val eyeLiftV = if (mode == AvatarMode.LISTENING) -smoothRms * 0.03f else 0f
        val leftEyeCenter = facePoint(0.35f + pupilShiftU, 0.40f + eyeLiftV)
        val rightEyeCenter = facePoint(0.67f + pupilShiftU, 0.40f + eyeLiftV)

        val eyeWidth = unit * 0.046f
        val eyeHeight = unit * 0.062f * eyeOpenRatio
        val eyeColor = if (mode == AvatarMode.EMERGENCY) Color(0xFFFFCDD2) else Color(0xFFE0F2FE)

        for (eyeCenter in listOf(leftEyeCenter, rightEyeCenter)) {
            drawOval(
                color = eyeColor,
                topLeft = Offset(eyeCenter.x - eyeWidth * 0.5f, eyeCenter.y - eyeHeight * 0.5f),
                size = Size(eyeWidth, eyeHeight)
            )
            if (eyeOpenRatio > 0.35f) {
                // Friendly eye sparkle highlight
                drawCircle(
                    color = Color.White,
                    radius = unit * 0.010f,
                    center = Offset(eyeCenter.x - eyeWidth * 0.14f, eyeCenter.y - eyeHeight * 0.22f)
                )
            }
        }

        // Concerned eyebrows during EMERGENCY
        if (mode == AvatarMode.EMERGENCY) {
            drawLine(
                color = Color(0xFFFF8A80),
                start = facePoint(0.26f, 0.26f),
                end = facePoint(0.42f, 0.31f),
                strokeWidth = unit * 0.014f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color(0xFFFF8A80),
                start = facePoint(0.58f, 0.31f),
                end = facePoint(0.75f, 0.26f),
                strokeWidth = unit * 0.014f,
                cap = StrokeCap.Round
            )
        }

        // Rosy cheeks when IDLE or SPEAKING
        if (mode == AvatarMode.IDLE || mode == AvatarMode.SPEAKING) {
            drawCircle(
                color = Color(0xFFF472B6).copy(alpha = 0.35f),
                radius = unit * 0.022f,
                center = facePoint(0.24f, 0.58f)
            )
            drawCircle(
                color = Color(0xFFF472B6).copy(alpha = 0.35f),
                radius = unit * 0.022f,
                center = facePoint(0.76f, 0.58f)
            )
        }

        // Animated Mouth (Bibig) on the Isometric Visor
        val mouthLeft = facePoint(0.36f, 0.68f)
        val mouthMid = facePoint(0.51f, 0.68f)
        val mouthRight = facePoint(0.66f, 0.68f)

        when (mode) {
            AvatarMode.IDLE -> {
                val smilePath = Path().apply {
                    moveTo(mouthLeft.x, mouthLeft.y)
                    quadraticTo(mouthMid.x, mouthMid.y + unit * 0.045f, mouthRight.x, mouthRight.y)
                }
                drawPath(
                    path = smilePath,
                    color = Color(0xFF93C5FD),
                    style = Stroke(width = unit * 0.018f, cap = StrokeCap.Round)
                )
            }
            AvatarMode.LISTENING -> {
                // Live microphone RMS drives mouth openness
                val openAmount = 0.20f + smoothRms * 0.80f
                val mouthW = unit * (0.075f + smoothRms * 0.025f)
                val mouthH = unit * (0.022f + openAmount * 0.055f)
                drawOval(
                    color = Color(0xFF5EEAD4),
                    topLeft = Offset(mouthMid.x - mouthW * 0.5f, mouthMid.y - mouthH * 0.5f),
                    size = Size(mouthW, mouthH)
                )
            }
            AvatarMode.THINKING -> {
                val pulseW = unit * (0.050f + 0.015f * sin(bobPhase * 2f))
                val pulseH = unit * 0.026f
                drawOval(
                    color = Color(0xFFFCD34D),
                    topLeft = Offset(mouthMid.x - pulseW * 0.5f, mouthMid.y - pulseH * 0.5f),
                    size = Size(pulseW, pulseH)
                )
            }
            AvatarMode.SPEAKING -> {
                // Multi-harmonic talking animation synchronized while TTS speaks
                val speechWave = abs(sin(talkPhase) * 0.7f + sin(talkPhase * 2.1f) * 0.3f).coerceIn(0.15f, 1f)
                val mouthW = unit * 0.090f
                val mouthH = unit * (0.024f + speechWave * 0.062f)
                drawOval(
                    color = Color(0xFF6EE7B7),
                    topLeft = Offset(mouthMid.x - mouthW * 0.5f, mouthMid.y - mouthH * 0.45f),
                    size = Size(mouthW, mouthH)
                )
            }
            AvatarMode.EMERGENCY -> {
                val mouthW = unit * 0.085f
                val mouthH = unit * 0.055f
                drawOval(
                    color = Color(0xFFFF8A80),
                    topLeft = Offset(mouthMid.x - mouthW * 0.5f, mouthMid.y - mouthH * 0.5f),
                    size = Size(mouthW, mouthH)
                )
            }
        }

        // Side Face Speaker Grill Dots (adds nice tactile 3D robot/companion detail)
        for (row in 0..2) {
            val yFrac = 0.35f + row * 0.14f
            val dotCenter = Offset(
                x = topBottom.x + (topRight.x - topBottom.x) * 0.50f,
                y = topBottom.y + (topRight.y - topBottom.y) * 0.50f + depth * yFrac
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.45f),
                radius = unit * 0.012f,
                center = dotCenter
            )
        }
    }
}
