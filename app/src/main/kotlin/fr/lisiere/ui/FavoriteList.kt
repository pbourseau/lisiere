package fr.lisiere.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** L'ordre des lignes pendant qu'on en déplace une. */
private class Reordering(private val scope: CoroutineScope) {
    var order by mutableStateOf<List<String>?>(null)
    var dragged by mutableStateOf<String?>(null)
    var offset by mutableFloatStateOf(0f)
    val heights = mutableMapOf<String, Int>()

    /** Le décalage des voisines, qui glissent vers leur nouvelle place. */
    val shifts = mutableStateMapOf<String, Animatable<Float, *>>()

    fun rowAt(y: Float, ids: List<String>): String? {
        var bottom = 0
        return ids.firstOrNull { id ->
            bottom += heights[id] ?: 0
            y < bottom
        }
    }

    /** Suit le doigt ; `true` quand la ligne change de place. */
    fun move(amount: Float): Boolean {
        val id = dragged ?: return false
        val current = order ?: return false
        offset += amount
        val index = current.indexOf(id)
        val step = if (offset > 0) 1 else -1
        val neighbour = current.getOrNull(index + step) ?: return false
        val height = heights[neighbour] ?: return false
        if (offset * step < height / 2f) return false
        order = current.toMutableList().apply { add(index + step, removeAt(index)) }
        offset -= step * height
        val shift = Animatable(step * (heights[id] ?: height).toFloat())
        shifts[neighbour] = shift
        scope.launch { shift.animateTo(0f) }
        return true
    }

    fun stop() {
        dragged = null
        order = null
        offset = 0f
        shifts.clear()
    }
}

/**
 * Une liste qu'on réordonne en gardant le doigt appuyé sur une ligne puis en glissant. L'appui long, lui, reste à la
 * ligne : [onDragStart] referme ce qu'il a ouvert.
 */
@Composable
fun FavoriteList(ids: List<String>, onDragStart: () -> Unit, onReorder: (List<String>) -> Unit, row: @Composable (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val state = remember { Reordering(scope) }
    val view = LocalView.current
    val currentIds by rememberUpdatedState(ids)
    val currentStart by rememberUpdatedState(onDragStart)
    val currentReorder by rememberUpdatedState(onReorder)

    Column(
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val held = try {
                    withTimeout(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                        }
                    }
                    false
                } catch (_: PointerEventTimeoutCancellationException) {
                    true
                }
                if (!held) return@awaitEachGesture
                try {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (state.dragged == null) {
                            if ((change.position - down.position).getDistance() < viewConfiguration.touchSlop * 1.5f) continue
                            val id = state.rowAt(down.position.y, currentIds) ?: break
                            state.order = currentIds
                            state.dragged = id
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            currentStart()
                        }
                        val amount = change.positionChange().y
                        change.consume()
                        if (state.move(amount)) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    state.order?.let { if (it != currentIds) currentReorder(it) }
                } finally {
                    state.stop()
                }
            }
        },
    ) {
        (state.order ?: ids).forEach { id ->
            key(id) {
                val dragged = id == state.dragged
                Box(
                    Modifier
                        .zIndex(if (dragged) 1f else 0f)
                        .onSizeChanged { state.heights[id] = it.height }
                        .graphicsLayer {
                            translationY = if (dragged) state.offset else state.shifts[id]?.value ?: 0f
                            val scale = if (dragged) 1.04f else 1f
                            scaleX = scale
                            scaleY = scale
                        },
                ) { row(id) }
            }
        }
    }
}
