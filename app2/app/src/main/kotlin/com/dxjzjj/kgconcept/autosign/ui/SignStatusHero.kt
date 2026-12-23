package com.dxjzjj.kgconcept.autosign.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** What the hero card on the sign-in page should say. */
enum class SignState {
    /** The host is installed and auto sign-in is on. */
    Active,

    /** Working, but auto sign-in is switched off. */
    Paused,

    /** Host missing or the wrong version. */
    Unavailable,
}

/**
 * Status hero, modelled on the green banner in KernelSU.
 *
 * Sizing follows the surrounding cards: a subtitle-sized headline, body2 for the
 * supporting lines, and a 44 dp badge so the text is never squeezed. The earlier
 * version used headline2 with a 58 dp badge, which left almost no room for the
 * message on a narrow screen.
 */
@Composable
fun SignStatusHero(
    state: SignState,
    headline: String,
    detail: String,
    lastResult: String,
    modifier: Modifier = Modifier,
) {
    // Green for active, amber for paused, red for unavailable.
    val (tint, onTint) = when (state) {
        SignState.Active -> Color(0xFF34C759) to Color(0xFF0B6B23)
        SignState.Paused -> Color(0xFFFFB300) to Color(0xFF6B4A00)
        SignState.Unavailable -> Color(0xFFFF453A) to Color(0xFF6B1A16)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(tint.copy(alpha = 0.13f))
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    headline,
                    style = MiuixTheme.textStyles.subtitle,
                    color = onTint,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(
                    detail,
                    style = MiuixTheme.textStyles.body2,
                    color = onTint.copy(alpha = 0.78f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis)
                if (lastResult.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        lastResult,
                        style = MiuixTheme.textStyles.footnote1,
                        color = onTint.copy(alpha = 0.60f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(12.dp))
            StatusMark(state = state, tint = tint)
        }
    }
}

/** The badge on the right: a check for active, otherwise a dash or cross. */
@Composable
private fun StatusMark(state: SignState, tint: Color) {
    Canvas(modifier = Modifier.size(44.dp)) {
        val w = size.width
        val strokeWidth = w * 0.13f
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)

        // Ring with a gap at the top-right, like the reference mark.
        drawArc(
            color = tint,
            startAngle = 30f,
            sweepAngle = 305f,
            useCenter = false,
            style = stroke,
        )

        when (state) {
            SignState.Active -> {
                val path = Path().apply {
                    moveTo(w * 0.29f, w * 0.52f)
                    lineTo(w * 0.44f, w * 0.67f)
                    lineTo(w * 0.72f, w * 0.36f)
                }
                drawPath(path, color = tint, style = stroke)
            }
            SignState.Paused -> {
                drawLine(
                    color = tint,
                    start = Offset(w * 0.34f, w * 0.52f),
                    end = Offset(w * 0.66f, w * 0.52f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
            }
            SignState.Unavailable -> {
                drawLine(
                    color = tint,
                    start = Offset(w * 0.35f, w * 0.35f),
                    end = Offset(w * 0.65f, w * 0.65f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.65f, w * 0.35f),
                    end = Offset(w * 0.35f, w * 0.65f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

/** Turns the host-version probe plus the switch into one hero state. */
fun resolveSignState(hostCompatible: Boolean, autoEnabled: Boolean): SignState = when {
    !hostCompatible -> SignState.Unavailable
    autoEnabled -> SignState.Active
    else -> SignState.Paused
}
