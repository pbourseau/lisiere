package fr.lisiere.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import fr.lisiere.config.Background

private class Scenery(val skyTop: Color, val skyBottom: Color, val sun: Color, val hills: List<Color>)

private val sceneries = mapOf(
    Background.DUSK to Scenery(Color(0xFF214A63), Color(0xFFE98D78), Color(0xFFFFD9B0), listOf(Color(0xFF7D4F66), Color(0xFF4A3A57), Color(0xFF241F38))),
    Background.LAGOON to Scenery(Color(0xFF0F4F63), Color(0xFF3F9AA0), Color(0xFFE9F3D8), listOf(Color(0xFF2B7580), Color(0xFF174F5F), Color(0xFF0B2C3A))),
    Background.NIGHT to Scenery(Color(0xFF0D1322), Color(0xFF26304F), Color(0xFFD9DEF0), listOf(Color(0xFF1D2540), Color(0xFF141A30), Color(0xFF090C18))),
)

// Les trois rangées de collines, dessinées dans un cadre de 348 × 756.
private val hillPaths = listOf(
    "M0 392C60 340 96 350 150 384s110-46 198-14v386H0z",
    "M0 470c70-46 130-26 190 6s110 10 158-22v302H0z",
    "M0 590c50-40 120-50 190-14s120 14 158-8v188H0z",
)

/** Le paysage de Lisière ; rien si l'utilisateur garde le fond de son téléphone. */
@Composable
fun Landscape(background: Background, modifier: Modifier = Modifier) {
    val scenery = sceneries[background] ?: return
    Spacer(
        modifier.drawWithCache {
            val sky = Brush.verticalGradient(listOf(scenery.skyTop, scenery.skyBottom), endY = size.height * 0.62f)
            val stretch = Matrix().apply { scale(size.width / 348f, size.height / 756f) }
            val hills = hillPaths.map { data -> PathParser().parsePathString(data).toPath().apply { transform(stretch) } }
            onDrawBehind {
                drawRect(sky)
                drawCircle(scenery.sun, 44.dp.toPx(), Offset(size.width * 0.68f, size.height * 0.44f))
                hills.forEachIndexed { i, hill -> drawPath(hill, scenery.hills[i]) }
            }
        },
    )
}
