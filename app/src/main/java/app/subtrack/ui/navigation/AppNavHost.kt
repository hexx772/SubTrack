package app.subtrack.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import app.subtrack.ui.theme.Motion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.subtrack.R
import app.subtrack.ui.detail.SubscriptionDetailScreen
import app.subtrack.ui.debts.DebtPersonScreen
import app.subtrack.ui.debts.DebtsScreen
import app.subtrack.ui.debts.SplitScreen
import app.subtrack.ui.year.YearRecapScreen
import app.subtrack.ui.detected.DetectedScreen
import app.subtrack.ui.edit.EditSubscriptionScreen
import app.subtrack.ui.home.HomeScreen
import app.subtrack.ui.onboarding.OnboardingScreen
import app.subtrack.domain.model.TxType
import app.subtrack.ui.settings.AmountRulesScreen
import app.subtrack.ui.settings.IgnoredRulesScreen
import app.subtrack.ui.sources.SourcesScreen
import app.subtrack.ui.settings.SettingsScreen
import app.subtrack.ui.spending.AddTransactionScreen
import app.subtrack.ui.spending.SpendingScreen
import app.subtrack.ui.spending.TransactionScreen
import app.subtrack.ui.stats.StatsScreen
import app.subtrack.ui.subscriptions.SubscriptionsScreen
import kotlin.reflect.KClass

private data class TopLevel(
    val route: Any,
    val routeClass: KClass<*>,
    val label: Int,
    val selected: ImageVector,
    val unselected: ImageVector,
)

private val topLevels = listOf(
    TopLevel(HomeRoute, HomeRoute::class, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    TopLevel(SpendingRoute, SpendingRoute::class, R.string.spend_nav, Icons.AutoMirrored.Filled.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong),
    TopLevel(SubscriptionsRoute, SubscriptionsRoute::class, R.string.nav_subscriptions, Icons.Filled.Subscriptions, Icons.Outlined.Subscriptions),
    TopLevel(StatsRoute, StatsRoute::class, R.string.nav_stats, Icons.Filled.PieChart, Icons.Outlined.PieChart),
    TopLevel(SettingsRoute, SettingsRoute::class, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings),
)

private fun NavBackStackEntry.isTopLevel(): Boolean =
    topLevels.any { t -> destination.hierarchy.any { it.hasRoute(t.routeClass) } }

private typealias EnterSpec = AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition
private typealias ExitSpec = AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition

private fun <T> slideTween(ms: Int, easing: Easing) = tween<T>(durationMillis = ms, easing = easing)

// Tab <-> tab: Material "fade through" (old fades out fast, new fades in with a slight scale-up).
private fun fadeThroughIn(): EnterTransition =
    fadeIn(tween(Motion.FadeInMs, delayMillis = Motion.FadeOutMs, easing = LinearOutSlowInEasing)) +
        scaleIn(tween(Motion.FadeInMs, delayMillis = Motion.FadeOutMs, easing = LinearOutSlowInEasing), initialScale = 0.92f)

private fun fadeThroughOut(): ExitTransition = fadeOut(tween(Motion.FadeOutMs, easing = LinearEasing))

// Everything else: Material "shared X axis" (slide ~30dp + fade, emphasized easing).
private fun AnimatedContentTransitionScope<NavBackStackEntry>.sharedAxisIn(forward: Boolean): EnterTransition =
    fadeIn(tween(Motion.FadeInMs, delayMillis = Motion.FadeOutMs, easing = LinearOutSlowInEasing)) +
        slideInHorizontally(slideTween(Motion.SlideMs, Motion.EmphasizedDecelerate)) {
            val d = Motion.slidePx()
            if (forward) d else -d
        }

private fun AnimatedContentTransitionScope<NavBackStackEntry>.sharedAxisOut(forward: Boolean): ExitTransition =
    fadeOut(tween(Motion.FadeOutMs, easing = LinearEasing)) +
        slideOutHorizontally(slideTween(Motion.SlideOutMs, Motion.EmphasizedAccelerate)) {
            val d = Motion.slidePx()
            if (forward) -d else d
        }

private val enter: EnterSpec = {
    if (initialState.isTopLevel() && targetState.isTopLevel()) fadeThroughIn() else sharedAxisIn(forward = true)
}
private val exit: ExitSpec = {
    if (initialState.isTopLevel() && targetState.isTopLevel()) fadeThroughOut() else sharedAxisOut(forward = true)
}
private val popEnter: EnterSpec = {
    if (initialState.isTopLevel() && targetState.isTopLevel()) fadeThroughIn() else sharedAxisIn(forward = false)
}
private val popExit: ExitSpec = {
    if (initialState.isTopLevel() && targetState.isTopLevel()) fadeThroughOut() else sharedAxisOut(forward = false)
}

private fun NavController.navigateTopLevel(route: Any) {
    navigate(route) {
        popUpTo<HomeRoute> { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Single NavHost wrapped by a NavigationSuiteScaffold. On non-top-level destinations the suite's
 * layoutType is [NavigationSuiteType.None], which hides the bar/rail.
 *
 * [pendingRoute] is an extra destination requested from outside (widgets, share intent); it is
 * navigated to once and then [onPendingConsumed] is invoked.
 */
@Composable
fun AppNavHost(
    startOnboarding: Boolean,
    pendingRoute: Any?,
    onPendingConsumed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val showSuite = topLevels.any { t -> destination?.hierarchy?.any { it.hasRoute(t.routeClass) } == true }

    LaunchedEffect(pendingRoute, destination) {
        if (pendingRoute != null && destination != null && !destination.hasRoute(OnboardingRoute::class)) {
            if (pendingRoute is SpendingRoute) navController.navigateTopLevel(pendingRoute)
            else {
                // Same screen already on top (e.g. add form open, widget "+" tapped): replace it so the new args apply.
                if (destination.hasRoute(pendingRoute::class)) navController.popBackStack()
                navController.navigate(pendingRoute) { launchSingleTop = true }
            }
            onPendingConsumed()
        }
    }

    val adaptive = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfo())
    // Compact widths get the floating dock (drawn over the content); wider ones keep the rail.
    val compact = adaptive == NavigationSuiteType.NavigationBar
    val dockHeight = rememberDockTotalHeight()
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dockItems = topLevels.map { t ->
        val selected = destination?.hierarchy?.any { it.hasRoute(t.routeClass) } == true
        DockItem(
            key = t.routeClass,
            label = stringResource(t.label),
            selectedIcon = t.selected,
            unselectedIcon = t.unselected,
            selected = selected,
            onClick = { if (!selected) navController.navigateTopLevel(t.route) },
        )
    }
    NavigationSuiteScaffold(
        modifier = modifier,
        layoutType = if (showSuite && !compact) adaptive else NavigationSuiteType.None,
        navigationSuiteItems = {
            topLevels.forEach { t ->
                val selected = destination?.hierarchy?.any { it.hasRoute(t.routeClass) } == true
                item(
                    selected = selected,
                    onClick = { if (!selected) navController.navigateTopLevel(t.route) },
                    icon = { Icon(if (selected) t.selected else t.unselected, contentDescription = null) },
                    label = { Text(stringResource(t.label), maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall) },
                )
            }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalDockPadding provides if (compact) dockHeight else navInset) {
        NavHost(
            navController = navController,
            startDestination = if (startOnboarding) OnboardingRoute else HomeRoute,
            enterTransition = enter,
            exitTransition = exit,
            popEnterTransition = popEnter,
            popExitTransition = popExit,
        ) {
            // Onboarding -> Home swaps instantly: an animated cross-fade would show the
            // navigation bar (already visible for Home) on top of the fading onboarding screen.
            composable<OnboardingRoute>(
                exitTransition = { fadeOut(tween(0)) },
                popExitTransition = { fadeOut(tween(0)) },
            ) {
                OnboardingScreen(onDone = {
                    navController.navigate(HomeRoute) {
                        popUpTo<OnboardingRoute> { inclusive = true }
                    }
                })
            }
            composable<HomeRoute>(
                enterTransition = {
                    if (initialState.destination.hasRoute(OnboardingRoute::class)) {
                        EnterTransition.None
                    } else {
                        enter()
                    }
                },
            ) {
                HomeScreen(
                    onOpenSubscription = { navController.navigate(DetailRoute(it)) },
                    onAdd = { navController.navigate(EditRoute()) },
                    onOpenDetected = { navController.navigate(DetectedRoute) },
                    onOpenStats = { navController.navigateTopLevel(StatsRoute) },
                    onOpenSpending = { navController.navigateTopLevel(SpendingRoute) },
                    onOpenTransaction = { navController.navigate(TransactionRoute(it)) },
                    onOpenYear = { navController.navigate(YearRoute) },
                )
            }
            composable<SpendingRoute> {
                SpendingScreen(
                    onOpenTransaction = { navController.navigate(TransactionRoute(it)) },
                    onAdd = { navController.navigate(AddTransactionRoute(it.name)) },
                    onOpenDebts = { navController.navigate(DebtsRoute) },
                    onSplit = { navController.navigate(SplitRoute(transactionId = it)) },
                )
            }
            composable<TransactionRoute> { entry ->
                val route = entry.toRoute<TransactionRoute>()
                TransactionScreen(
                    id = route.id,
                    onBack = { navController.popBackStack() },
                    onSplit = { navController.navigate(SplitRoute(transactionId = it)) },
                )
            }
            composable<AddTransactionRoute> { entry ->
                val route = entry.toRoute<AddTransactionRoute>()
                val type = if (route.type == TxType.INCOME.name) TxType.INCOME else TxType.EXPENSE
                AddTransactionScreen(
                    type = type,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                )
            }
            composable<SubscriptionsRoute> {
                SubscriptionsScreen(
                    onOpenSubscription = { navController.navigate(DetailRoute(it)) },
                    onAdd = { navController.navigate(EditRoute()) },
                )
            }
            composable<StatsRoute> {
                StatsScreen(
                    onOpenSubscription = { navController.navigate(DetailRoute(it)) },
                    onOpenYear = { navController.navigate(YearRoute) },
                )
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    onOpenDetected = { navController.navigate(DetectedRoute) },
                    onOpenAmountRules = { navController.navigate(AmountRulesRoute) },
                    onOpenIgnoredRules = { navController.navigate(IgnoredRulesRoute) },
                    onOpenSources = { navController.navigate(SourcesRoute) },
                )
            }
            composable<SourcesRoute> {
                SourcesScreen(onBack = { navController.popBackStack() })
            }
            composable<AmountRulesRoute> {
                AmountRulesScreen(onBack = { navController.popBackStack() })
            }
            composable<IgnoredRulesRoute> {
                IgnoredRulesScreen(onBack = { navController.popBackStack() })
            }
            composable<DetailRoute> { entry ->
                val route = entry.toRoute<DetailRoute>()
                SubscriptionDetailScreen(
                    id = route.id,
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate(EditRoute(id = it)) },
                )
            }
            composable<EditRoute> { entry ->
                val route = entry.toRoute<EditRoute>()
                EditSubscriptionScreen(
                    id = route.id,
                    detectedId = route.detectedId,
                    serviceKey = route.serviceKey,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                )
            }
            composable<YearRoute> {
                YearRecapScreen(
                    onBack = { navController.popBackStack() },
                    onOpenSubscription = { navController.navigate(DetailRoute(it)) },
                )
            }
            composable<DebtsRoute> {
                DebtsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenPerson = { navController.navigate(DebtPersonRoute(it)) },
                    onNewSplit = { navController.navigate(SplitRoute()) },
                )
            }
            composable<DebtPersonRoute> { entry ->
                DebtPersonScreen(
                    personId = entry.toRoute<DebtPersonRoute>().personId,
                    onBack = { navController.popBackStack() },
                    onOpenSplit = { navController.navigate(SplitRoute(splitId = it)) },
                )
            }
            composable<SplitRoute> { entry ->
                val route = entry.toRoute<SplitRoute>()
                SplitScreen(
                    transactionId = route.transactionId,
                    splitId = route.splitId,
                    onBack = { navController.popBackStack() },
                )
            }
            composable<DetectedRoute> {
                DetectedScreen(
                    onBack = { navController.popBackStack() },
                    onAccept = { navController.navigate(EditRoute(detectedId = it)) },
                )
            }
        }
        }
        FloatingDock(
            visible = showSuite && compact,
            items = dockItems,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        }
    }
}
