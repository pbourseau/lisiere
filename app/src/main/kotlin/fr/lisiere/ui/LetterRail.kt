package fr.lisiere.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.lisiere.R
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * L'alphabet le long du bord : les lettres s'écartent en vague sous le doigt. La première case, un point,
 * est l'accueil, où ramène aussi un glissement vers l'intérieur. [selected] est l'indice dans cette liste ainsi complétée.
 */
@Composable
fun LetterRail(letters: List<Char>, selected: Int, onLeft: Boolean, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val labels = remember(letters) { listOf("•") + letters.map(Char::toString) }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val fingerY = remember { mutableFloatStateOf(0f) }
    val height = remember { mutableIntStateOf(1) }
    val strength = remember { Animatable(0f) }
    val description = stringResource(R.string.alphabet)
    val home = stringResource(R.string.home)

    Column(
        modifier
            // Sans cela, glisser depuis le bord déclencherait le geste retour.
            .systemGestureExclusion()
            .onSizeChanged { height.intValue = it.height.coerceAtLeast(1) }
            .pointerInput(labels, onLeft) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var last = currentSelected
                    fun follow(y: Float) {
                        fingerY.floatValue = y.coerceIn(0f, size.height.toFloat())
                        val index = (y / size.height * labels.size).toInt().coerceIn(labels.indices)
                        if (index == last) return
                        last = index
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        currentOnSelect(index)
                    }
                    fun start(y: Float) {
                        follow(y)
                        scope.launch { strength.animateTo(1f, tween(90)) }
                    }
                    down.consume()
                    // Sur l'accueil, l'alphabet répond dès le toucher. Dans une lettre, on attend de savoir si le doigt
                    // longe le bord ou s'en écarte, comme pour le geste retour.
                    var following = currentSelected == 0
                    var leaving = false
                    if (following) start(down.position.y)
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            val move = change.position - down.position
                            val inward = if (onLeft) move.x else -move.x
                            if (!following && !leaving) {
                                val moved = move.getDistance() > viewConfiguration.touchSlop
                                if (moved && inward > abs(move.y) * 1.5f) {
                                    leaving = true
                                } else if (moved || !change.pressed) {
                                    following = true
                                    start(change.position.y)
                                }
                            }
                            if (leaving && inward > 48.dp.toPx() && currentSelected != 0) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                currentOnSelect(0)
                            }
                            if (!change.pressed) break
                            if (following) follow(change.position.y)
                        }
                    } finally {
                        scope.launch { strength.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) }
                    }
                }
            }
            .clearAndSetSemantics {
                contentDescription = description
                stateDescription = if (selected == 0) home else labels.getOrElse(selected) { home }
                progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..letters.size.toFloat(), (letters.size - 1).coerceAtLeast(0))
                setProgress {
                    onSelect(it.roundToInt().coerceIn(labels.indices))
                    true
                }
            },
    ) {
        val direction = if (onLeft) 1 else -1
        labels.forEachIndexed { index, label ->
            Box(
                Modifier.weight(1f).fillMaxWidth().graphicsLayer {
                    val distance = ((index + 0.5f) * height.intValue / labels.size - fingerY.floatValue) / 46.dp.toPx()
                    val pull = exp(-distance * distance) * strength.value
                    translationX = direction * pull * 52.dp.toPx()
                    scaleX = 1 + pull * 0.9f
                    scaleY = scaleX
                },
                contentAlignment = Alignment.Center,
            ) {
                val on = index == selected
                Text(label, color = if (on) Accent else Color.White, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}
