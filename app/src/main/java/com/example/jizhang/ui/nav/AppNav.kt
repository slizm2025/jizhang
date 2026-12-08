package com.example.jizhang.ui.nav

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.time.LocalDate
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.jizhang.di.ServiceLocator
import com.example.jizhang.ui.account.AccountDetailScreen
import com.example.jizhang.ui.account.AccountListScreen
import com.example.jizhang.ui.budget.BudgetScreen
import com.example.jizhang.ui.category.CategoryManageScreen
import com.example.jizhang.ui.common.ApplePageTransitions
import com.example.jizhang.ui.common.LocalReducedMotion
import com.example.jizhang.ui.durable.DurableItemsScreen
import com.example.jizhang.ui.ledger.LedgerManageScreen
import com.example.jizhang.ui.list.RecordListScreen
import com.example.jizhang.ui.profile.ProfileScreen
import com.example.jizhang.ui.record.AddRecordScreen
import com.example.jizhang.ui.recurring.RecurringBillsScreen
import com.example.jizhang.ui.search.SearchScreen
import com.example.jizhang.ui.settings.SettingsScreen
import com.example.jizhang.ui.splash.FluidSplashScreen
import com.example.jizhang.ui.stats.StatsScreen
import com.example.jizhang.ui.sync.WebDavSyncHost
import com.example.jizhang.ui.sync.WebDavSyncScreen
import com.example.jizhang.ui.update.AppUpdateHost

@Composable
fun AppNav(
    navController: NavHostController = rememberNavController()
) {
    val isReducedMotion = LocalReducedMotion.current
    var foregroundDate by remember { mutableStateOf(LocalDate.now()) }
    var launchSyncFinished by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { foregroundDate = LocalDate.now() }
    LaunchedEffect(Unit) {
        ServiceLocator.webDavSyncController.maybeAutoSyncOnLaunchAndWait()
        launchSyncFinished = true
        ServiceLocator.updateController.maybeAutoCheckOnLaunch()
    }
    LaunchedEffect(launchSyncFinished, foregroundDate) {
        if (launchSyncFinished) ServiceLocator.recurringController.processDueAutoBills(foregroundDate)
    }

    // Reduced Motion 不等于「没有反馈」，而是换成不引起眩晕的等价物：
    // 去掉位移与视差，只留一次短促的交叉淡入淡出。
    val reducedIn = fadeIn(animationSpec = tween(durationMillis = 150))
    val reducedOut = fadeOut(animationSpec = tween(durationMillis = 150))

    NavHost(
        navController = navController,
        startDestination = Screen.FluidSplash.route,
        enterTransition = {
            when {
                initialState.destination.route == Screen.FluidSplash.route -> fadeIn(tween(350))
                isReducedMotion -> reducedIn
                else -> ApplePageTransitions.pushEnter()
            }
        },
        exitTransition = {
            when {
                targetState.destination.route == Screen.AddRecord.route -> ExitTransition.KeepUntilTransitionsFinished
                isReducedMotion -> reducedOut
                else -> ApplePageTransitions.pushExit()
            }
        },
        popEnterTransition = {
            when {
                initialState.destination.route == Screen.AddRecord.route -> EnterTransition.None
                isReducedMotion -> reducedIn
                else -> ApplePageTransitions.popEnter()
            }
        },
        popExitTransition = {
            if (isReducedMotion) reducedOut else ApplePageTransitions.popExit()
        }
    ) {
        // 1. 启动画境：收支液态流体心流页
        composable(
            route = Screen.FluidSplash.route,
            exitTransition = {
                fadeOut(animationSpec = tween(durationMillis = 350))
            }
        ) {
            FluidSplashScreen(
                onEnterApp = {
                    navController.navigate(Screen.List.route) {
                        popUpTo(Screen.FluidSplash.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.List.route) {
            RecordListScreen(
                onNavigateToAddRecord = { recordId ->
                    navController.navigate(Screen.AddRecord.createRoute(recordId = recordId))
                },
                onNavigateToAddRecordForDate = { date ->
                    navController.navigate(Screen.AddRecord.createRoute(epochDay = date.toEpochDay()))
                },
                onNavigateToStats = {
                    navController.navigate(Screen.Stats.route)
                },
                onNavigateToBudget = {
                    navController.navigate(Screen.Budget.route)
                },
                onNavigateToLedgerManage = {
                    navController.navigate(Screen.LedgerManage.route)
                },
                onNavigateToCategoryManage = {
                    navController.navigate(Screen.CategoryManage.route)
                },
                onNavigateToSearch = {
                    navController.navigate(Screen.Search.baseRoute)
                },
                onNavigateToSettings = {
                    navController.navigate(Screen.Settings.route)
                },
                onNavigateToProfile = {
                    navController.navigate(Screen.Profile.route)
                },
                onNavigateToRecurring = {
                    navController.navigate(Screen.RecurringBills.route)
                },
                onNavigateToAccounts = {
                    navController.navigate(Screen.Accounts.route)
                }
            )
        }

        // 「记一笔/编辑」作为沉浸式模态卡片 (Modal Sheet) 弹出
        composable(
            route = Screen.AddRecord.route,
            arguments = listOf(
                navArgument("recordId") {
                    type = NavType.LongType
                    defaultValue = -1L
                },
                navArgument("epochDay") {
                    type = NavType.LongType
                    defaultValue = -1L
                },
                navArgument("accountId") {
                    type = NavType.LongType
                    defaultValue = -1L
                }
            ),
            enterTransition = {
                if (isReducedMotion) reducedIn else ApplePageTransitions.modalEnter()
            },
            exitTransition = {
                if (isReducedMotion) reducedOut else ApplePageTransitions.modalExit()
            },
            popEnterTransition = {
                if (isReducedMotion) reducedIn else ApplePageTransitions.modalEnter()
            },
            popExitTransition = {
                if (isReducedMotion) reducedOut else ApplePageTransitions.modalExit()
            }
        ) { backStackEntry ->
            val recordId = backStackEntry.arguments?.getLong("recordId")?.takeIf { it > 0 }
            val epochDay = backStackEntry.arguments?.getLong("epochDay")?.takeIf { it > 0 }
            val accountId = backStackEntry.arguments?.getLong("accountId")?.takeIf { it > 0 }
            AddRecordScreen(
                recordId = recordId,
                initialEpochDay = epochDay,
                initialAccountId = accountId,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Stats.route) {
            StatsScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToSearch = { categoryId, type, from, to, ledgerId, accountId ->
                    navController.navigate(Screen.Search.createRoute(categoryId, type, from, to, ledgerId, accountId = accountId))
                },
                onNavigateToKeywordSearch = { keyword, type, from, to, ledgerId, accountId ->
                    navController.navigate(
                        Screen.Search.createRoute(
                            categoryId = -1L,
                            type = type,
                            from = from,
                            to = to,
                            ledgerId = ledgerId,
                            keyword = keyword,
                            exactNote = true,
                            accountId = accountId
                        )
                    )
                },
                onNavigateToAccountSearch = { accountId, type, from, to, ledgerId ->
                    navController.navigate(
                        Screen.Search.createRoute(
                            categoryId = -1L,
                            type = type,
                            from = from,
                            to = to,
                            ledgerId = ledgerId,
                            accountId = accountId
                        )
                    )
                }
            )
        }

        composable(Screen.Accounts.route) {
            AccountListScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToAccountDetail = { accountId ->
                    navController.navigate(Screen.AccountDetail.createRoute(accountId))
                }
            )
        }

        composable(
            route = Screen.AccountDetail.route,
            arguments = listOf(
                navArgument("accountId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val accountId = backStackEntry.arguments?.getLong("accountId") ?: 0L
            AccountDetailScreen(
                accountId = accountId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToAddRecord = { preselectedAccountId ->
                    navController.navigate(Screen.AddRecord.createRoute(accountId = preselectedAccountId))
                },
                onNavigateToEditRecord = { recordId ->
                    navController.navigate(Screen.AddRecord.createRoute(recordId = recordId))
                }
            )
        }

        composable(Screen.Budget.route) {
            BudgetScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.LedgerManage.route) {
            LedgerManageScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.CategoryManage.route) {
            CategoryManageScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.Search.route,
            arguments = listOf(
                navArgument("categoryId") { type = NavType.LongType; defaultValue = -1L },
                navArgument("type") { type = NavType.IntType; defaultValue = -1 },
                navArgument("from") { type = NavType.LongType; defaultValue = -1L },
                navArgument("to") { type = NavType.LongType; defaultValue = -1L },
                navArgument("ledgerId") { type = NavType.LongType; defaultValue = -1L },
                navArgument("keyword") { type = NavType.StringType; defaultValue = "" },
                navArgument("exactNote") { type = NavType.BoolType; defaultValue = false },
                navArgument("accountId") { type = NavType.LongType; defaultValue = Screen.Search.ACCOUNT_FILTER_NONE }
            )
        ) { entry ->
            val rawKeyword = entry.arguments?.getString("keyword").orEmpty()
            val decodedKeyword = rawKeyword.takeIf { it.isNotBlank() }
            val rawAccountId = entry.arguments?.getLong("accountId") ?: Screen.Search.ACCOUNT_FILTER_NONE
            val initialAccountId = rawAccountId.takeIf { it != Screen.Search.ACCOUNT_FILTER_NONE }
            SearchScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEditRecord = { recordId -> navController.navigate(Screen.AddRecord.createRoute(recordId)) },
                initialCategoryId = entry.arguments?.getLong("categoryId")?.takeIf { it >= 0 },
                initialType = entry.arguments?.getInt("type")?.takeIf { it >= 0 },
                initialFrom = entry.arguments?.getLong("from")?.takeIf { it >= 0 },
                initialTo = entry.arguments?.getLong("to")?.takeIf { it >= 0 },
                initialLedgerId = entry.arguments?.getLong("ledgerId")?.takeIf { it >= 0 },
                initialKeyword = decodedKeyword,
                exactNote = entry.arguments?.getBoolean("exactNote") == true,
                initialAccountId = initialAccountId
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToLedgerManage = { navController.navigate(Screen.LedgerManage.route) },
                onNavigateToCategoryManage = { navController.navigate(Screen.CategoryManage.route) },
                onNavigateToAccounts = { navController.navigate(Screen.Accounts.route) },
                onNavigateToProfile = { navController.navigate(Screen.Profile.route) },
                onNavigateToRecurring = { navController.navigate(Screen.RecurringBills.route) },
                onNavigateToDurable = { navController.navigate(Screen.DurableItems.route) },
                onNavigateToWebDavSync = { navController.navigate(Screen.WebDavSync.route) }
            )
        }

        composable(Screen.Profile.route) {
            ProfileScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.RecurringBills.route) {
            RecurringBillsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.DurableItems.route) {
            DurableItemsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.WebDavSync.route) {
            WebDavSyncScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }

    // 全局应用内自动更新与 WebDAV 云同步冲突弹窗宿主
    AppUpdateHost()
    WebDavSyncHost()
}
