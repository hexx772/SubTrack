package app.subtrack.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Height of the floating dock itself. */
val DockHeight = 72.dp

/** Gap between the dock and the bottom system navigation bar. */
val DockBottomMargin = 12.dp

/** Inset between the dock outline and its tab tiles. Tile radius = dock radius - inset (concentric corners). */
private val DockInset = 6.dp

/** Side margin of the dock and its maximum width on large compact screens. */
private val DockSideMargin = 12.dp
private val DockMaxWidth = 440.dp

/** Horizontal breathing room kept around a label inside its tile. */
private val LabelHorizontalPadding = 6.dp

/** Labels never shrink below this fraction of the theme size (at font scale 1); past that they ellipsize. */
private const val MinLabelScale = 0.75f

/**
 * Space at the bottom of top-level screens that is covered by the floating dock
 * (dock height + margin + navigation-bar inset). Zero when there is no dock (rail layouts).
 * Screens add it to their bottom content padding and lift their FAB by it.
 */
val LocalDockPadding = compositionLocalOf { 0.dp }

/** Dock total height measured from the very bottom edge of the screen. */
@Composable
fun rememberDockTotalHeight(): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + DockBottomMargin + DockHeight

internal class DockItem(
    val key: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit,
)

/**
 * Floating pill-shaped bottom navigation.
 *
 * Geometry is selection-independent: the row is split into equal slots, every slot is a
 * stadium-shaped tile of the same size, and one shared indicator (the same tile shape)
 * slides between slots. The press ripple is clipped to that same tile, so the pressed
 * area, the touch target and the selected highlight are always the identical shape.
 */
@Composable
internal fun FloatingDock(
    visible: Boolean,
    items: List<DockItem>,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)) { it } + fadeIn(),
        exit = slideOutVertically(spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)) { it } + fadeOut(),
    ) {
        val colors = MaterialTheme.colorScheme
        val dark = colors.surface.luminance() < 0.5f
        Box(
            Modifier
                .fillMaxWidth()
                .padding(
                    start = DockSideMargin,
                    end = DockSideMargin,
                    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + DockBottomMargin,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = colors.surfaceContainer,
                shadowElevation = 6.dp,
                tonalElevation = 0.dp,
                border = if (dark) BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f)) else null,
                modifier = Modifier.widthIn(max = DockMaxWidth).fillMaxWidth().height(DockHeight),
            ) {
                DockContent(items)
            }
        }
    }
}

@Composable
private fun DockContent(items: List<DockItem>) {
    if (items.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxSize().padding(DockInset)) {
        val slotWidth = maxWidth / items.size
        val labelStyle = rememberFittedLabelStyle(items.map { it.label }, slotWidth - LabelHorizontalPadding * 2)

        // Keep the last real selection so the indicator never jumps to slot 0 on a transient "no tab".
        val lastSelected = remember { mutableIntStateOf(0) }
        val currentIndex = items.indexOfFirst { it.selected }
        if (currentIndex >= 0) lastSelected.intValue = currentIndex

        val position by animateFloatAsState(
            targetValue = lastSelected.intValue.toFloat(),
            animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
            label = "dockIndicator",
        )
        val indicatorAlpha by animateFloatAsState(
            targetValue = if (currentIndex >= 0) 1f else 0f,
            label = "dockIndicatorAlpha",
        )
        val slotPx = with(LocalDensity.current) { slotWidth.toPx() }

        // Shared indicator. Modifier.offset places relative to layout direction, so it mirrors in RTL
        // together with the Row below.
        Box(
            Modifier
                .offset { IntOffset((position * slotPx).roundToInt(), 0) }
                .width(slotWidth)
                .fillMaxHeight()
                .graphicsLayer { alpha = indicatorAlpha }
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
        )

        Row(Modifier.fillMaxSize().selectableGroup()) {
            items.forEach { item ->
                DockSlot(item, labelStyle, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

/**
 * One label style for every tab: the theme's labelMedium, shrunk uniformly (never per tab)
 * just enough for the longest label to fit its slot, down to [MinLabelScale].
 */
@Composable
private fun rememberFittedLabelStyle(labels: List<String>, available: Dp): TextStyle {
    val base = MaterialTheme.typography.labelMedium.copy(
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
        textAlign = TextAlign.Center,
    )
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(labels, available, base, density) {
        val availablePx = with(density) { available.toPx() }
        val widest = labels.maxOfOrNull {
            measurer.measure(it, base, maxLines = 1, softWrap = false).size.width
        } ?: 0
        if (widest <= availablePx || widest == 0) {
            base
        } else {
            // The floor is relative to the unscaled theme size, so with a large system font the
            // labels can give back the extra growth instead of truncating in a narrow slot.
            val floor = (MinLabelScale / density.fontScale).coerceAtMost(1f)
            val k = (availablePx / widest).coerceIn(floor, 1f)
            base.copy(fontSize = base.fontSize * k, lineHeight = base.lineHeight * k)
        }
    }
}

@Composable
private fun DockSlot(item: DockItem, labelStyle: TextStyle, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "dockPress",
    )
    val iconColor by animateColorAsState(
        if (item.selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
        animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow),
        label = "dockIcon",
    )
    val labelColor by animateColorAsState(
        if (item.selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
        animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow),
        label = "dockLabel",
    )
    Column(
        modifier
            // Same stadium as the indicator: ripple, touch target and highlight coincide.
            .clip(CircleShape)
            .selectable(
                selected = item.selected,
                interactionSource = interaction,
                indication = ripple(color = colors.onSurface),
                role = Role.Tab,
                onClick = {
                    if (!item.selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    item.onClick()
                },
            )
            .padding(horizontal = LabelHorizontalPadding),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Crossfade(
            targetState = item.selected,
            animationSpec = tween(durationMillis = 150),
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
            label = "dockIconSwap",
        ) { selected ->
            Icon(
                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                contentDescription = null,
                tint = iconColor,
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = item.label,
            style = labelStyle,
            color = labelColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
