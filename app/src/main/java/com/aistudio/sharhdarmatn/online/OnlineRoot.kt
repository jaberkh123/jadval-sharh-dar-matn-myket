package com.aistudio.sharhdarmatn.online

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aistudio.sharhdarmatn.ui.AppBackdrop

/**
 * ریشهٔ بخش «رقابت آنلاین» اپ شرح — با پس‌زمینهٔ یکدست و ترنزیشن نرم بین صفحه‌ها.
 */
@Composable
fun OnlineRoot(parentVm: com.aistudio.sharhdarmatn.ui.PuzzleViewModel) {
    val vm: PuzzleViewModel = viewModel()

    BackHandler {
        if (!vm.handleBackPress()) parentVm.navigateToHome()
    }

    LaunchedEffect(DuelManager.inviteAcceptedTick) {
        if (DuelManager.inviteAcceptedTick > 0) {
            vm.navigateTo(Screen.DUEL_MATCH)
        }
    }

    // «برترین‌ها» از صفحهٔ اول: مستقیم صفحهٔ لیدربرد (کلی/دیروز/رقابت) باز شود
    LaunchedEffect(Unit) {
        if (parentVm.consumeOpenLeaderboardOnEnter()) {
            vm.openLeaderboard(0, fromAppHome = true)
        }
    }

    // پیام هدفمند بخش‌های رقابت آنلاین (پنل ادمین — پورت جدول بزرگسال)
    // ورود به هر صفحهٔ آنلاین کلید بخش متناظر را به MessagesManager می‌دهد.
    LaunchedEffect(vm.currentScreen) {
        val keys = when (vm.currentScreen) {
            Screen.DUEL_ENTRY, Screen.DUEL_MATCH, Screen.DUEL_GAME, Screen.DUEL_PICKER, Screen.DUELS_HISTORY -> listOf("duel", "online")
            Screen.PROFILE, Screen.PUBLIC_PROFILE -> listOf("profile", "online")
            Screen.LEADERBOARD -> listOf("leaderboard", "online")
            Screen.FRIENDS, Screen.ONLINE_PEOPLE -> listOf("friends", "online")
            Screen.MESSAGES -> listOf("messages", "online")
            Screen.NEWS_LIST, Screen.NEWS_DETAIL -> listOf("news", "online")
            else -> listOf("online")
        }
        MessagesManager.onEnterSection(keys)
    }

    AppBackdrop {
        AnimatedContent(
            targetState = vm.currentScreen,
            transitionSpec = {
                fadeIn(tween(200)) togetherWith fadeOut(tween(160))
            },
            label = "OnlineScreenTransition"
        ) { screen ->
            when (screen) {
                Screen.DUEL_GAME -> DuelGameScreen(vm)
                Screen.DUEL_MATCH -> DuelMatchmakingScreen(vm)
                Screen.DUEL_PICKER -> DuelPickerScreen(vm)
                Screen.DUELS_HISTORY -> DuelsHistoryScreen(vm)
                Screen.LEADERBOARD -> LeaderboardScreen(vm, onExitToAppHome = { parentVm.navigateToHome() })
                Screen.PROFILE -> ProfileScreenOnline(vm)
                Screen.PUBLIC_PROFILE -> PublicProfileScreen(vm)
                Screen.FRIENDS -> FriendsScreen(vm)
                Screen.MESSAGES -> MessagesScreen(vm)
                Screen.ONLINE_PEOPLE -> OnlinePeopleScreen(vm)
                else -> DuelEntryScreen(vm, onExit = { parentVm.navigateToHome() })
            }
        }

        vm.showMedalAward?.let { ev ->
            MedalAwardDialog(
                title = ev.title,
                message = ev.message,
                medalOrder = ev.medalOrder,
                onDismiss = { vm.dismissMedalAward() }
            )
        }

        if (DuelManager.incomingInvite != null) {
            DuelIncomingInviteDialog(
                dm = DuelManager,
                onAcceptIds = { vm.duelCandidateIds() }
            )
        }
    }
}
