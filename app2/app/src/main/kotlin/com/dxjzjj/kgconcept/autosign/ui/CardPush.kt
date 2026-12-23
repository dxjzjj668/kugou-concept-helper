package com.dxjzjj.kgconcept.autosign.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Corner radius of the card while it is still a card; it fades to 0 as it fills the screen. */
private val CARD_CORNER = 28.dp

/** Shadow the card throws while it floats on top of the page. */
private val CARD_LIFT = 24.dp

/** How far the page underneath slides left at full overlap, as a fraction of its width. */
private const val PARALLAX = 0.20f

/** Black scrim the page underneath carries at full overlap. */
private const val SCRIM = 0.24f

/** Release speed (progress per second) above which direction alone decides. */
private const val FLICK = 1.6f

/** Below this much of the card still on screen, a slow release closes instead of snapping back. */
private const val CLOSE_BELOW = 0.62f

/**
 * Fraction of the card's width, measured from its left edge, where a swipe can
 * start a back gesture.
 *
 * The gesture is not accepted across the whole card: inside it are Miuix
 * switches and the colour picker's sliders, which are horizontal drags of their
 * own. Gating on the starting position keeps them working, while still leaving
 * a target far wider than the platform's own edge gesture (which the system
 * claims for itself in roughly the outermost 20 dp).
 */
private const val BACK_START_FRACTION = 0.24f

/**
 * Drives the push-in percentage of one sub-page.
 *
 * Both the drag and the animation write [value] directly, so a finger landing
 * mid-animation simply takes over rather than the two fighting. A cancelled
 * animation leaves [value] where it stopped, which is exactly where the new
 * drag has to continue from.
 */
@Stable
internal class CardProgress(private val scope: CoroutineScope) {

    var value by mutableFloatStateOf(0f)
        private set

    private var job: Job? = null

    /** The drag owns progress from here on. */
    fun grab() {
        job?.cancel()
        job = null
    }

    /**
     * Applies one drag frame.
     *
     * Relative, not absolute: clamping happens here, so pulling the card past
     * the screen edge and back does not build up a deficit the user has to undo
     * before the card starts moving again.
     */
    fun dragBy(delta: Float) {
        value = (value + delta).coerceIn(0f, 1f)
    }

    /**
     * Springs to [target]. [onEnd] runs only when this animation is the one that
     * finished, so a drag that interrupted a close cannot fire a stale callback.
     */
    fun animateTo(target: Float, onEnd: (() -> Unit)? = null) {
        job?.cancel()
        val goal = target.coerceIn(0f, 1f)
        job = scope.launch {
            animate(
                initialValue = value,
                targetValue = goal,
                animationSpec = spring(
                    dampingRatio = 0.9f,
                    stiffness = if (goal > value) 420f else 380f,
                    visibilityThreshold = 0.001f,
                ),
            ) { current, _ -> value = current }
            onEnd?.invoke()
        }
    }

    /** Jumps without animating, for a page opened while it is still off-screen. */
    fun snapTo(progress: Float) {
        grab()
        value = progress.coerceIn(0f, 1f)
    }
}

@Composable
internal fun rememberCardProgress(): CardProgress {
    val scope = rememberCoroutineScope()
    return remember(scope) { CardProgress(scope) }
}

/**
 * Puts the page underneath a pushing card into its receded state.
 *
 * [progress] 0 leaves it untouched, 1 is the fully covered look. Sliding left
 * instead of shrinking in place is what keeps its left edge flush with the
 * screen — the sliver visible beside the card is the same page, just moved.
 */
internal fun Modifier.cardBehind(progress: () -> Float): Modifier = this
    .graphicsLayer {
        translationX = -progress().coerceIn(0f, 1f) * size.width * PARALLAX
    }
    .drawWithContent {
        drawContent()
        val p = progress().coerceIn(0f, 1f)
        if (p > 0f) drawRect(Color.Black.copy(alpha = p * SCRIM))
    }

/**
 * A sub-page drawn as a card sliding in from the right.
 *
 * 0 = fully off-screen, 1 = covering the app. Only the leading corners are
 * rounded, and the radius collapses as the card reaches full width — a
 * full-screen page with rounded corners would show the page underneath through
 * its own corners.
 *
 * Both the offset and the corner radius are read inside the layer block, so a
 * drag repaints one layer per frame instead of recomposing the page and the
 * glass bar sitting above it.
 */
@Composable
internal fun PushCard(
    progress: () -> Float,
    onGrab: () -> Unit,
    onDragBy: (Float) -> Unit,
    onRelease: (Float) -> Unit,
    content: @Composable () -> Unit,
) {
    val surface = MiuixTheme.colorScheme.surface

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val edgePx = with(androidx.compose.ui.platform.LocalDensity.current) {
            maxWidth.toPx() * BACK_START_FRACTION
        }
        val widthNow = constraints.maxWidth.toFloat().coerceAtLeast(1f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = progress().coerceIn(0f, 1f)
                    translationX = (1f - p) * size.width
                    val radius = CARD_CORNER.toPx() * (1f - p)
                    shape = RoundedCornerShape(
                        topStart = radius.toDp(),
                        topEnd = 0.dp,
                        bottomEnd = 0.dp,
                        bottomStart = radius.toDp())
                    clip = true
                    shadowElevation = CARD_LIFT.toPx() * (1f - p)
                    ambientShadowColor = Color.Black
                    spotShadowColor = Color.Black
                }
                .background(surface)
                // Lives on the card itself, not on an overlay: an overlay would
                // sit on top of the back arrow and the first column of controls
                // and swallow their taps.
                .backSwipe(
                    edgePx = edgePx,
                    widthPx = widthNow,
                    onStart = onGrab,
                    onDrag = onDragBy,
                    onEnd = onRelease,
                ),
        ) {
            content()
        }
    }
}

/**
 * Drags the card closed when the gesture starts near its left edge.
 *
 * Slop is awaited first and consumption is checked, so a slider or switch under
 * the finger keeps the gesture: those consume their own horizontal drags and
 * this detector then gives up instead of stealing them.
 */
private fun Modifier.backSwipe(
    edgePx: Float,
    widthPx: Float,
    onStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onEnd: (Float) -> Unit,
): Modifier = this.pointerInput(edgePx, widthPx) {
    detectBackSwipe(edgePx, widthPx, onStart, onDrag, onEnd)
}

private suspend fun PointerInputScope.detectBackSwipe(
    edgePx: Float,
    widthPx: Float,
    onStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onEnd: (Float) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        // Outside the strip: leave the gesture entirely to the content.
        if (down.position.x > edgePx) return@awaitEachGesture

        var passed = 0f
        val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
            change.consume()
            passed = over
        } ?: return@awaitEachGesture

        // The card owns the gesture from this point, so a running open/close
        // animation must stop before progress starts following the finger.
        onStart()

        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        tracker.addPosition(slop.uptimeMillis, slop.position)
        onDrag(-passed / widthPx)

        horizontalDrag(slop.id) { change ->
            tracker.addPosition(change.uptimeMillis, change.position)
            val dx = change.position.x - change.previousPosition.x
            onDrag(-dx / widthPx)
            change.consume()
        }

        // The drag deltas above are negated (progress falls when the finger
        // moves right), so the velocity handed to onRelease has to be negated
        // the same way. Without this, flicking right — the closing direction —
        // reported a positive speed and the card sprang back open instead of
        // finishing the gesture.
        onEnd(-tracker.calculateVelocity().x / widthPx)
    }
}

/**
 * Whether a released card keeps closing or springs back open.
 *
 * A flick beats the position: nobody should have to drag most of the way across
 * before the app believes they meant it.
 */
internal fun shouldCloseCard(progress: Float, velocity: Float): Boolean = when {
    velocity >= FLICK -> false
    velocity <= -FLICK -> true
    else -> progress < CLOSE_BELOW
}
