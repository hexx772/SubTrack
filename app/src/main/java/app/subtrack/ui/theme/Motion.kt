package app.subtrack.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.subtrack.domain.MoneyFormatter

/** Material 3 motion tokens used across the app. */
object Motion {
    /** Emphasized decelerate: elements entering the screen. */
    val EmphasizedDecelerate = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Emphasized accelerate: elements leaving the screen. */
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    const val FadeOutMs = 90
    const val FadeInMs = 210
    const val SlideMs = 350
    const val SlideOutMs = 300

    /** Distance of the shared-X-axis slide, in dp. */
    const val SlideDistanceDp = 30

    fun slidePx(): Int = (SlideDistanceDp * android.content.res.Resources.getSystem().displayMetrics.density).toInt()

    fun <T> uiSpring() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    fun <T> bouncySpring() = spring<T>(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow)
}

/**
 * Money amount that smoothly counts to a new value when it changes. The animated value is only
 * read inside this composable, so just this [Text] recomposes during the animation.
 */
@Composable
fun AnimatedMoney(
    amount: Double,
    currency: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    fontWeight: FontWeight? = null,
) {
    val animated by animateFloatAsState(
        targetValue = amount.toFloat(),
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "money",
    )
    // Snap to the exact value once settled so rounding of the float never shows.
    val shown = if (animated == amount.toFloat()) amount else animated.toDouble()
    Text(
        text = if (compact) MoneyFormatter.formatCompact(shown, currency) else MoneyFormatter.format(shown, currency),
        style = style,
        fontWeight = fontWeight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}
