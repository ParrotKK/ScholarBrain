package com.scholarbrain.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.scholarbrain.app.ui.theme.ScholarColors
import com.scholarbrain.app.ui.theme.ScholarRadius
import com.scholarbrain.app.ui.theme.ScholarType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class MascotMood {
    IDLE,
    THINKING,
    HAPPY,
    CURIOUS
}

/**
 * Luminous Swirling AI Ribbon Orb (inspired by the Periwinkle AI Assistant hero centerpiece)
 * softly framing our original minimalist 「糯米 (Mochi)」 inside a radiant translucent aura.
 */
@Composable
fun LuminousAiHeroOrb(
    mood: MascotMood = MascotMood.IDLE,
    researchMode: Boolean = false,
    size: Dp = 152.dp,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "luminous_orb")
    val spinA by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            tween(durationMillis = if (mood == MascotMood.THINKING) 3600 else 11000, easing = LinearEasing)
        ),
        label = "spin_a"
    )
    val spinB by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            tween(durationMillis = if (mood == MascotMood.THINKING) 4800 else 14000, easing = LinearEasing)
        ),
        label = "spin_b"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "pulse"
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val cx = this.size.width * 0.5f
            val cy = this.size.height * 0.5f
            val baseR = this.size.minDimension * 0.36f
            val breath = 1f + sin(pulse) * 0.045f

            // Soft translucent luminous halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.55f),
                        Color.White.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = baseR * 1.48f * breath
                ),
                radius = baseR * 1.48f * breath,
                center = Offset(cx, cy)
            )

            // 3 Layered translucent swirling luminous white ribbons (Ref 2 AI orb aesthetic)
            val ribbons = listOf(
                Triple(spinA, 1.02f, 0.85f),
                Triple(spinB + 55f, 0.94f, 0.72f),
                Triple(spinA * 0.7f + 120f, 1.08f, 0.50f)
            )
            ribbons.forEachIndexed { idx, (angle, rxFactor, alpha) ->
                rotate(degrees = angle, pivot = Offset(cx, cy)) {
                    val rx = baseR * rxFactor * breath
                    val ry = baseR * (0.76f + idx * 0.06f) * breath
                    val ringStroke = (this.size.minDimension * (0.042f - idx * 0.008f)).coerceAtLeast(2.5f)
                    drawOval(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.White.copy(alpha = alpha),
                                Color.White.copy(alpha = alpha * 0.18f),
                                Color(0xFFE8F1FF).copy(alpha = alpha * 0.88f),
                                Color.White.copy(alpha = alpha * 0.12f),
                                Color.White.copy(alpha = alpha)
                            ),
                            center = Offset(cx, cy)
                        ),
                        topLeft = Offset(cx - rx, cy - ry),
                        size = Size(rx * 2f, ry * 2f),
                        style = Stroke(width = ringStroke, cap = StrokeCap.Round)
                    )
                }
            }

            // Tiny crisp orbiting light motes
            val moteCount = 5
            for (i in 0 until moteCount) {
                val rad = (spinA * 0.8f + i * (360f / moteCount)) * (PI / 180.0)
                val dist = baseR * (1.16f + 0.12f * sin(pulse + i))
                val mx = cx + (cos(rad) * dist).toFloat()
                val my = cy + (sin(rad) * dist * 0.88f).toFloat()
                val dotAlpha = 0.45f + 0.45f * ((sin(pulse + i * 1.3f) + 1f) / 2f)
                if (i % 2 == 0) {
                    drawFourPointStar(Offset(mx, my), baseR * 0.10f, Color.White.copy(alpha = dotAlpha))
                } else {
                    drawCircle(
                        color = Color.White.copy(alpha = dotAlpha),
                        radius = baseR * 0.045f,
                        center = Offset(mx, my)
                    )
                }
            }
        }

        // Minimalist soft 「糯米」 floating cleanly at the luminous center
        ScholarMascot(
            mood = mood,
            size = size * 0.56f,
            showParticles = false,
            researchMode = researchMode
        )
    }
}

/**
 * 100% Original Mascot 「糯米 (Mochi)」 — refined editorial illustration stroke weight.
 * Squishy snow-white mochi dumpling with swaying green sprout, bean eyes, rosy cheeks,
 * and purple/obsidian scholar glasses in Research mode.
 */
@Composable
fun ScholarMascot(
    mood: MascotMood = MascotMood.IDLE,
    size: Dp = 68.dp,
    showParticles: Boolean = true,
    researchMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "mochi_anim")

    val breathPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (mood == MascotMood.HAPPY) 950 else 2400,
                easing = LinearEasing
            )
        ),
        label = "breath"
    )

    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (mood == MascotMood.THINKING) 2600 else 7200,
                easing = LinearEasing
            )
        ),
        label = "orbit"
    )

    val blinkCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3900, easing = LinearEasing)
        ),
        label = "blink"
    )

    val leafSway by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (mood == MascotMood.HAPPY) 480 else 1600,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "leaf_sway"
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val sinB = sin(breathPhase)

        val bounceAmp = if (mood == MascotMood.HAPPY) h * 0.045f else h * 0.022f
        val dy = sinB * bounceAmp
        val squishX = 1f - sinB * (if (mood == MascotMood.HAPPY) 0.045f else 0.025f)
        val squishY = 1f + sinB * (if (mood == MascotMood.HAPPY) 0.045f else 0.025f)

        val cy = h * 0.58f + dy
        val r = w * 0.35f
        val strokeW = (w * 0.022f).coerceAtLeast(1.4f)
        val outlineInk = Color(0xFF151922)

        if (showParticles) {
            drawSubtleParticles(
                cx = cx,
                cy = h * 0.54f,
                baseRadius = r,
                mood = mood,
                orbitAngle = orbitAngle
            )
        }

        // Soft ambient shadow
        val shadowScale = 1f - (dy / (h * 0.16f)).coerceIn(-0.15f, 0.15f)
        drawOval(
            color = outlineInk.copy(alpha = 0.08f),
            topLeft = Offset(cx - r * 0.78f * shadowScale, h * 0.85f),
            size = Size(r * 1.56f * shadowScale, h * 0.08f)
        )

        // Plump mochi silhouette
        val rx = r * 1.05f * squishX
        val ry = r * 0.85f * squishY
        val bodyPath = Path().apply {
            moveTo(cx, cy - ry * 0.96f)
            cubicTo(
                cx + rx * 0.72f, cy - ry * 0.96f,
                cx + rx * 1.08f, cy - ry * 0.20f,
                cx + rx * 0.98f, cy + ry * 0.48f
            )
            cubicTo(
                cx + rx * 0.88f, cy + ry * 0.96f,
                cx + rx * 0.42f, cy + ry * 0.98f,
                cx, cy + ry * 0.98f
            )
            cubicTo(
                cx - rx * 0.42f, cy + ry * 0.98f,
                cx - rx * 0.88f, cy + ry * 0.96f,
                cx - rx * 0.98f, cy + ry * 0.48f
            )
            cubicTo(
                cx - rx * 1.08f, cy - ry * 0.20f,
                cx - rx * 0.72f, cy - ry * 0.96f,
                cx, cy - ry * 0.96f
            )
            close()
        }

        drawPath(
            path = bodyPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFEFF4FB)),
                startY = cy - ry,
                endY = cy + ry
            )
        )
        drawPath(
            path = bodyPath,
            color = outlineInk,
            style = Stroke(width = strokeW, join = StrokeJoin.Round)
        )

        // Tiny paws
        val pawLift = if (mood == MascotMood.HAPPY) -ry * 0.12f else 0f
        drawArc(
            color = outlineInk,
            startAngle = 20f,
            sweepAngle = 205f,
            useCenter = false,
            topLeft = Offset(cx - rx * 0.60f, cy + ry * 0.34f + pawLift),
            size = Size(rx * 0.22f, ry * 0.20f),
            style = Stroke(width = strokeW * 0.85f, cap = StrokeCap.Round)
        )
        drawArc(
            color = outlineInk,
            startAngle = -45f,
            sweepAngle = 205f,
            useCenter = false,
            topLeft = Offset(cx + rx * 0.38f, cy + ry * 0.34f + pawLift),
            size = Size(rx * 0.22f, ry * 0.20f),
            style = Stroke(width = strokeW * 0.85f, cap = StrokeCap.Round)
        )

        // Twin sprout on head (harmonized mint & fresh leaf)
        val sproutBase = Offset(cx, cy - ry * 0.94f)
        val swayDeg = leafSway * (if (mood == MascotMood.HAPPY) 13f else 6f)
        rotate(degrees = swayDeg, pivot = sproutBase) {
            val stemTop = Offset(cx, sproutBase.y - r * 0.32f)
            drawLine(
                color = outlineInk,
                start = sproutBase,
                end = stemTop,
                strokeWidth = strokeW * 0.9f,
                cap = StrokeCap.Round
            )
            val leftLeaf = Path().apply {
                moveTo(stemTop.x, stemTop.y + r * 0.04f)
                cubicTo(
                    stemTop.x - r * 0.35f, stemTop.y - r * 0.32f,
                    stemTop.x - r * 0.54f, stemTop.y + r * 0.04f,
                    stemTop.x - r * 0.02f, stemTop.y + r * 0.10f
                )
                close()
            }
            drawPath(leftLeaf, color = Color(0xFF7CB496))
            drawPath(leftLeaf, color = outlineInk, style = Stroke(width = strokeW * 0.78f, join = StrokeJoin.Round))

            val rightLeaf = Path().apply {
                moveTo(stemTop.x, stemTop.y + r * 0.06f)
                cubicTo(
                    stemTop.x + r * 0.30f, stemTop.y - r * 0.24f,
                    stemTop.x + r * 0.44f, stemTop.y + r * 0.06f,
                    stemTop.x + r * 0.02f, stemTop.y + r * 0.11f
                )
                close()
            }
            drawPath(rightLeaf, color = Color(0xFFABD6BE))
            drawPath(rightLeaf, color = outlineInk, style = Stroke(width = strokeW * 0.78f, join = StrokeJoin.Round))
        }

        // Soft orchid-pink rosy cheeks
        val faceY = cy + ry * 0.02f
        val cheekR = r * 0.15f
        drawOval(
            color = Color(0xFFE4A9C4).copy(alpha = 0.50f),
            topLeft = Offset(cx - rx * 0.62f - cheekR, faceY + ry * 0.08f),
            size = Size(cheekR * 2.0f, cheekR * 1.1f)
        )
        drawOval(
            color = Color(0xFFE4A9C4).copy(alpha = 0.50f),
            topLeft = Offset(cx + rx * 0.62f - cheekR, faceY + ry * 0.08f),
            size = Size(cheekR * 2.0f, cheekR * 1.1f)
        )

        // Widely-spaced derpy bean eyes
        val eyeSpan = rx * 0.38f
        val eyeY = faceY - ry * 0.06f
        val leftEye = Offset(cx - eyeSpan, eyeY)
        val rightEye = Offset(cx + eyeSpan, eyeY)
        val beanR = r * 0.11f
        val isBlinking = mood != MascotMood.HAPPY && blinkCycle > 0.94f

        when {
            mood == MascotMood.HAPPY -> {
                val arcStyle = Stroke(width = strokeW * 1.0f, cap = StrokeCap.Round)
                drawArc(
                    color = outlineInk,
                    startAngle = 195f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(leftEye.x - beanR * 1.15f, leftEye.y - beanR * 0.75f),
                    size = Size(beanR * 2.3f, beanR * 1.9f),
                    style = arcStyle
                )
                drawArc(
                    color = outlineInk,
                    startAngle = 195f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(rightEye.x - beanR * 1.15f, rightEye.y - beanR * 0.75f),
                    size = Size(beanR * 2.3f, beanR * 1.9f),
                    style = arcStyle
                )
            }
            isBlinking -> {
                drawLine(outlineInk, Offset(leftEye.x - beanR, leftEye.y), Offset(leftEye.x + beanR, leftEye.y), strokeW, StrokeCap.Round)
                drawLine(outlineInk, Offset(rightEye.x - beanR, rightEye.y), Offset(rightEye.x + beanR, rightEye.y), strokeW, StrokeCap.Round)
            }
            else -> {
                val lookX = if (mood == MascotMood.THINKING) sin(breathPhase * 1.3f) * beanR * 0.42f else 0f
                val lookY = if (mood == MascotMood.THINKING) -beanR * 0.30f else 0f
                val lp = Offset(leftEye.x + lookX, leftEye.y + lookY)
                val rp = Offset(rightEye.x + lookX, rightEye.y + lookY)
                drawCircle(color = outlineInk, radius = beanR, center = lp)
                drawCircle(color = outlineInk, radius = beanR, center = rp)
                drawCircle(color = Color.White, radius = beanR * 0.35f, center = Offset(lp.x - beanR * 0.3f, lp.y - beanR * 0.3f))
                drawCircle(color = Color.White, radius = beanR * 0.35f, center = Offset(rp.x - beanR * 0.3f, rp.y - beanR * 0.3f))
            }
        }

        // Cute ω mouth
        val mouthY = faceY + ry * 0.08f
        if (mood == MascotMood.THINKING || mood == MascotMood.CURIOUS) {
            drawCircle(
                color = outlineInk,
                radius = r * 0.06f,
                center = Offset(cx, mouthY + r * 0.04f),
                style = Stroke(width = strokeW * 0.85f)
            )
        } else {
            val mw = r * 0.125f
            val mh = r * 0.095f
            val mouthStroke = Stroke(width = strokeW * 0.85f, cap = StrokeCap.Round)
            drawArc(outlineInk, 10f, 160f, false, Offset(cx - mw, mouthY - mh * 0.25f), Size(mw, mh), style = mouthStroke)
            drawArc(outlineInk, 10f, 160f, false, Offset(cx, mouthY - mh * 0.25f), Size(mw, mh), style = mouthStroke)
        }

        // Research Mode round scholar glasses (sleek deep indigo/obsidian frame)
        if (researchMode) {
            val glassR = r * 0.235f
            val glassColor = ScholarColors.PeriwinkleDeep
            val glassStroke = Stroke(width = strokeW * 0.82f)
            drawCircle(color = ScholarColors.PeriwinkleTint.copy(alpha = 0.45f), radius = glassR, center = leftEye)
            drawCircle(color = ScholarColors.PeriwinkleTint.copy(alpha = 0.45f), radius = glassR, center = rightEye)
            drawCircle(color = glassColor, radius = glassR, center = leftEye, style = glassStroke)
            drawCircle(color = glassColor, radius = glassR, center = rightEye, style = glassStroke)
            drawLine(
                color = glassColor,
                start = Offset(leftEye.x + glassR, leftEye.y),
                end = Offset(rightEye.x - glassR, rightEye.y),
                strokeWidth = strokeW * 0.82f
            )
        }
    }
}

private fun DrawScope.drawSubtleParticles(
    cx: Float,
    cy: Float,
    baseRadius: Float,
    mood: MascotMood,
    orbitAngle: Float
) {
    val palette = listOf(
        ScholarColors.Periwinkle,
        ScholarColors.Orchid,
        ScholarColors.Tangerine,
        ScholarColors.Mint
    )
    val count = if (mood == MascotMood.THINKING) 6 else 4
    for (i in 0 until count) {
        val angleRad = (orbitAngle * 0.65f + i * (360f / count)) * (PI / 180.0)
        val dist = baseRadius * 1.24f
        val px = cx + (cos(angleRad) * dist).toFloat()
        val py = cy + (sin(angleRad) * dist * 0.82f).toFloat()
        val pColor = palette[i % palette.size].copy(alpha = 0.72f)
        val dotR = baseRadius * 0.065f
        if (i % 2 == 0) {
            drawFourPointStar(Offset(px, py), dotR * 1.55f, pColor)
        } else {
            drawCircle(color = pColor, radius = dotR, center = Offset(px, py))
        }
    }
}

private fun DrawScope.drawFourPointStar(center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.34f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path, color = color)
}

/**
 * Editorial Periwinkle Gradient Thinking Banner with luminous particles.
 */
@Composable
fun AiThinkingParticleBanner(
    stageTitle: String,
    stageDetail: String,
    researchMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "thinking_banner")
    val wave by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing)),
        label = "wave"
    )
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "drift"
    )

    val gradient = if (researchMode) {
        Brush.linearGradient(listOf(Color(0xFF93A6E8), Color(0xFFC8BFF0)))
    } else {
        Brush.linearGradient(listOf(ScholarColors.Periwinkle, ScholarColors.PeriwinkleLight))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ScholarRadius.Lg))
            .background(gradient)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            for (i in 0 until 10) {
                val p = (drift + i * 0.13f) % 1f
                val x = size.width * ((i * 0.11f + p * 0.22f) % 1f)
                val y = size.height * (0.85f - p * 0.7f)
                val a = sin(p * PI).toFloat().coerceIn(0f, 1f) * 0.42f
                drawCircle(
                    color = Color.White.copy(alpha = a),
                    radius = (3 + i % 3).dp.toPx(),
                    center = Offset(x, y)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.28f)),
                contentAlignment = Alignment.Center
            ) {
                ScholarMascot(
                    mood = MascotMood.THINKING,
                    size = 44.dp,
                    showParticles = false,
                    researchMode = researchMode
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stageTitle,
                        style = ScholarType.CaptionBold,
                        color = ScholarColors.Obsidian,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (i in 0..2) {
                            val s = ((sin(wave - i * 0.9f) + 1f) / 2f)
                            Box(
                                modifier = Modifier
                                    .size((5 + s * 2.2f).dp)
                                    .clip(CircleShape)
                                    .background(ScholarColors.Obsidian.copy(alpha = 0.35f + s * 0.55f))
                            )
                        }
                    }
                }
                if (stageDetail.isNotBlank()) {
                    Text(
                        text = stageDetail,
                        style = ScholarType.FinePrint,
                        color = ScholarColors.Obsidian.copy(alpha = 0.72f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
