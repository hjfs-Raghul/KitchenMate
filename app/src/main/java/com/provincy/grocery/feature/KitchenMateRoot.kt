package com.provincy.grocery.feature

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.core.navigation.Routes
import com.provincy.grocery.core.ui.KitchenMateTheme
import com.provincy.grocery.core.ui.isLightBackground
import com.provincy.grocery.data.local.StockSource
import com.provincy.grocery.data.repository.PurchaseDraft
import com.provincy.grocery.data.repository.ThemeMode
import com.provincy.grocery.feature.cooking.CookDoneScreen
import com.provincy.grocery.feature.cooking.CookScreen
import com.provincy.grocery.feature.cooking.CookSessionScreen
import com.provincy.grocery.feature.dashboard.HomeScreen
import com.provincy.grocery.feature.family.FamilyScreen
import com.provincy.grocery.feature.family.MemberEditScreen
import com.provincy.grocery.feature.history.CookingHistoryScreen
import com.provincy.grocery.feature.history.ShoppingHistoryScreen
import com.provincy.grocery.feature.history.StockHistoryScreen
import com.provincy.grocery.feature.inventory.ItemDetailScreen
import com.provincy.grocery.feature.inventory.ItemEditScreen
import com.provincy.grocery.feature.inventory.PantryScreen
import com.provincy.grocery.feature.onboarding.OnboardingScreen
import com.provincy.grocery.feature.recipes.RecipeDetailScreen
import com.provincy.grocery.feature.recipes.RecipeEditScreen
import com.provincy.grocery.feature.settings.LockScreen
import com.provincy.grocery.feature.settings.SettingsScreen
import com.provincy.grocery.feature.shopping.PurchaseReviewScreen
import com.provincy.grocery.feature.shopping.ReceiptScanScreen
import com.provincy.grocery.feature.shopping.ShoppingScreen

@Composable
fun KitchenMateRoot(container: AppContainer, activity: FragmentActivity) {
    // Null until DataStore has loaded, so the wrong theme or the onboarding screen never flashes.
    val settings by container.settings.settings.collectAsStateWithLifecycle(null)
    val s = settings
    if (s == null) {
        Box(Modifier.fillMaxSize().background(Color(0xFFFAF5E9)))
        return
    }
    val locked by container.lock.locked.collectAsStateWithLifecycle()

    KitchenMateTheme(s.theme) {
        SystemBars(s.theme)
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if (!s.onboardingDone) OnboardingScreen(container) {}
            else AppNavigation(container)
            if (s.onboardingDone && s.lockEnabled && locked) LockScreen(container, s, activity)
        }
    }
}

@Composable
private fun SystemBars(theme: ThemeMode) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = theme.isLightBackground()
        controller.isAppearanceLightNavigationBars = theme.isLightBackground()
    }
}

private data class TabSpec(val route: String, val labelRes: Int, val icon: ImageVector)

private val tabSpecs = listOf(
    TabSpec(Routes.HOME, R.string.tab_home, Icons.Filled.Home),
    TabSpec(Routes.PANTRY, R.string.tab_pantry, Icons.Filled.Kitchen),
    TabSpec(Routes.COOK, R.string.tab_cook, Icons.Filled.Restaurant),
    TabSpec(Routes.SHOPPING, R.string.tab_shopping, Icons.Filled.ShoppingCart)
)

private fun NavHostController.navigateTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

private fun NavHostController.backTo(tab: String) {
    if (!popBackStack(tab, false)) navigateTab(tab)
}

private val LongArg = { name: String -> navArgument(name) { type = NavType.LongType } }

@Composable
private fun AppNavigation(container: AppContainer) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    val showBar = current in Routes.tabs

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBar) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                tabSpecs.forEach { t ->
                    NavigationBarItem(
                        selected = current == t.route, onClick = { nav.navigateTab(t.route) },
                        icon = { Icon(t.icon, contentDescription = null) }, label = { Text(stringResource(t.labelRes)) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer)
                    )
                }
            }
        }
    ) { inner ->
        NavHost(nav, startDestination = Routes.HOME, modifier = Modifier.padding(inner).consumeWindowInsets(inner)) {
            composable(Routes.HOME) {
                HomeScreen(
                    container, onOpenItem = { nav.navigate(Routes.item(it)) }, onOpenRecipe = { nav.navigate(Routes.recipe(it)) },
                    onTab = { nav.navigateTab(it) }, onRoute = { nav.navigate(it) },
                    onAddItem = { nav.navigate(Routes.itemEdit(0)) }, onSettings = { nav.navigate(Routes.SETTINGS) }
                )
            }
            composable(Routes.PANTRY) {
                PantryScreen(container, onOpenItem = { nav.navigate(Routes.item(it)) }, onAddItem = { nav.navigate(Routes.itemEdit(0)) })
            }
            composable(Routes.COOK) {
                CookScreen(container, onOpenRecipe = { nav.navigate(Routes.recipe(it)) }, onCustomDish = { nav.navigate(Routes.cookSession(0)) }, onNewRecipe = { nav.navigate(Routes.recipeEdit(0)) })
            }
            composable(Routes.SHOPPING) {
                ShoppingScreen(container, onReview = { nav.navigate(Routes.PURCHASE_REVIEW) }, onScan = { nav.navigate(Routes.RECEIPT_SCAN) }, onHistory = { nav.navigate(Routes.HISTORY_SHOPPING) })
            }

            composable(Routes.ITEM, arguments = listOf(LongArg("id"))) { e ->
                val id = e.arguments?.getLong("id") ?: 0L
                ItemDetailScreen(container, id, onBack = { nav.popBackStack() }, onEdit = { nav.navigate(Routes.itemEdit(id)) })
            }
            composable(Routes.ITEM_EDIT, arguments = listOf(LongArg("id"))) { e ->
                ItemEditScreen(container, e.arguments?.getLong("id") ?: 0L, onDone = { nav.popBackStack() }, onBack = { nav.popBackStack() })
            }

            composable(Routes.RECIPE, arguments = listOf(LongArg("id"))) { e ->
                RecipeDetailScreen(container, e.arguments?.getLong("id") ?: 0L, onBack = { nav.popBackStack() },
                    onCook = { nav.navigate(Routes.cookSession(it)) }, onEdit = { nav.navigate(Routes.recipeEdit(it)) })
            }
            composable(Routes.RECIPE_EDIT, arguments = listOf(LongArg("id"))) { e ->
                val rid = e.arguments?.getLong("id") ?: 0L
                RecipeEditScreen(container, rid, onBack = { nav.popBackStack() }, onSaved = { saved ->
                    if (rid == 0L) nav.navigate(Routes.recipe(saved)) { popUpTo(Routes.RECIPE_EDIT) { inclusive = true } } else nav.popBackStack()
                })
            }

            composable(Routes.COOK_SESSION, arguments = listOf(LongArg("recipeId"))) { e ->
                CookSessionScreen(container, e.arguments?.getLong("recipeId") ?: 0L, onBack = { nav.popBackStack() }, onSaved = { sid ->
                    nav.navigate(Routes.cookDone(sid)) { popUpTo(Routes.COOK_SESSION) { inclusive = true } }
                })
            }
            composable(Routes.COOK_DONE, arguments = listOf(LongArg("sessionId"))) { e ->
                CookDoneScreen(container, e.arguments?.getLong("sessionId") ?: 0L, onBack = { nav.backTo(Routes.COOK) }, onOpenItem = { nav.navigate(Routes.item(it)) }, justSaved = true)
            }
            composable(Routes.COOK_DETAILS, arguments = listOf(LongArg("sessionId"))) { e ->
                CookDoneScreen(container, e.arguments?.getLong("sessionId") ?: 0L, onBack = { nav.popBackStack() }, onOpenItem = { nav.navigate(Routes.item(it)) }, justSaved = false)
            }

            composable(Routes.RECEIPT_SCAN) {
                ReceiptScanScreen(
                    container, onBack = { nav.popBackStack() },
                    onParsed = { nav.navigate(Routes.PURCHASE_REVIEW) { popUpTo(Routes.RECEIPT_SCAN) { inclusive = true } } },
                    onManual = {
                        container.pendingPurchase.value = PurchaseDraft("", Dates.today(), StockSource.MANUAL, emptyList())
                        nav.navigate(Routes.PURCHASE_REVIEW) { popUpTo(Routes.RECEIPT_SCAN) { inclusive = true } }
                    }
                )
            }
            composable(Routes.PURCHASE_REVIEW) {
                PurchaseReviewScreen(container, onBack = { nav.popBackStack() }, onDone = { nav.backTo(Routes.SHOPPING) })
            }

            composable(Routes.HISTORY_COOKING) { CookingHistoryScreen(container, onBack = { nav.popBackStack() }, onOpen = { nav.navigate(Routes.cookDetails(it)) }) }
            composable(Routes.HISTORY_SHOPPING) { ShoppingHistoryScreen(container, onBack = { nav.popBackStack() }) }
            composable(Routes.HISTORY_STOCK) { StockHistoryScreen(container, onBack = { nav.popBackStack() }) }

            composable(Routes.FAMILY) { FamilyScreen(container, onBack = { nav.popBackStack() }, onEditMember = { nav.navigate(Routes.memberEdit(it)) }) }
            composable(Routes.MEMBER_EDIT, arguments = listOf(LongArg("id"))) { e ->
                MemberEditScreen(container, e.arguments?.getLong("id") ?: 0L, onBack = { nav.popBackStack() })
            }
            composable(Routes.SETTINGS) { SettingsScreen(container, onBack = { nav.popBackStack() }) }
        }
    }
}
