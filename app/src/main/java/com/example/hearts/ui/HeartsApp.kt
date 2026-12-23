package com.example.hearts.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.hearts.online.OnlineStage
import com.example.hearts.online.OnlineViewModel
import com.example.hearts.ui.game.GameUiState
import com.example.hearts.ui.game.GameViewModel
import com.example.hearts.ui.game.Screen
import com.example.hearts.ui.game.TableSetup
import com.example.hearts.ui.screens.HomeScreen
import com.example.hearts.ui.screens.LobbyScreen
import com.example.hearts.ui.screens.OnlineMenuScreen
import com.example.hearts.ui.screens.PassScreen
import com.example.hearts.ui.screens.ResultScreen
import com.example.hearts.ui.screens.TableScreen

private object Routes {
    const val HOME = "home"
    const val OFFLINE = "offline"
    const val ONLINE = "online"
}

/**
 * Home lets you choose offline or online. Inside each mode the game state decides which
 * screen shows (passing, table, result), so those aren't separate destinations.
 *
 * [joinCode] comes from an invite link; it opens the online menu with the code filled in.
 */
@Composable
fun HeartsApp(splashFinished: Boolean, joinCode: String?, onJoinCodeHandled: () -> Unit) {
    val navController = rememberNavController()
    val offline: GameViewModel = viewModel()
    val online: OnlineViewModel = viewModel()
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("hearts", Context.MODE_PRIVATE) }
    var heartsMustBreak by remember { mutableStateOf(prefs.getBoolean(OnlineViewModel.KEY_HEARTS_BREAK, true)) }

    LaunchedEffect(joinCode) {
        if (joinCode != null) {
            online.prefillCode(joinCode)
            navController.navigate(Routes.ONLINE) { launchSingleTop = true }
            onJoinCodeHandled()
        }
    }

    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                splashFinished = splashFinished,
                onPlayOffline = {
                    offline.useHeartsRule(heartsMustBreak)
                    navController.navigate(Routes.OFFLINE)
                },
                onPlayOnline = { navController.navigate(Routes.ONLINE) },
                heartsMustBreak = heartsMustBreak,
                onHeartsRuleChange = {
                    heartsMustBreak = it
                    prefs.edit().putBoolean(OnlineViewModel.KEY_HEARTS_BREAK, it).apply()
                },
            )
        }
        composable(Routes.OFFLINE) {
            val ui by offline.ui.collectAsStateWithLifecycle()
            GameScreens(
                ui = ui,
                onToggleCard = offline::togglePassCard,
                onConfirmPass = offline::confirmPass,
                onPlayCard = offline::playCard,
                onNextHand = offline::nextHand,
                onNewGame = { offline.newGame(it) },
                canChangePlayers = true,
                onReact = offline::react,
                onClaim = offline::claim,
                onMoon = offline::requestMoon,
                onBack = { navController.popBackStack() }, // the game is kept; Play offline resumes it
            )
        }
        composable(Routes.ONLINE) {
            OnlineRoute(online, navController)
        }
    }
}

@Composable
private fun OnlineRoute(vm: OnlineViewModel, navController: NavHostController) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var confirmLeave by remember { mutableStateOf(false) }
    val inRoom = ui.stage != OnlineStage.MENU
    val askToLeave = { confirmLeave = true }

    BackHandler(enabled = inRoom) { askToLeave() }

    when (ui.stage) {
        OnlineStage.MENU -> OnlineMenuScreen(
            ui = ui,
            onNameChange = vm::setName,
            onCodeChange = vm::setCode,
            onCreate = vm::createRoom,
            onJoin = vm::joinRoom,
            onShowFullMenu = vm::clearInvite,
            onDismissError = vm::dismissError,
            onBack = {
                vm.clearInvite()
                navController.popBackStack()
            },
        )
        OnlineStage.LOBBY -> LobbyScreen(
            ui = ui,
            onStart = vm::startGame,
            onPassingChange = vm::setPassingEnabled,
            onFillBotsChange = vm::setFillWithBots,
            onHeartsBreakChange = vm::setHeartsMustBreak,
            onDismissError = vm::dismissError,
            onLeave = askToLeave,
        )
        OnlineStage.GAME -> GameScreens(
            ui = ui.game!!,
            onToggleCard = vm::togglePassCard,
            onConfirmPass = vm::confirmPass,
            onPlayCard = vm::playCard,
            onNextHand = vm::nextHand,
            onNewGame = if (ui.isHost) { setup -> vm.newGame(setup.passing, setup.heartsMustBreak) } else null,
            canChangePlayers = false,
            onReact = vm::react,
            onClaim = vm::claim,
            onMoon = vm::requestMoon,
            onBack = askToLeave,
        )
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Leave the room?") },
            text = {
                Text(
                    if (ui.isHost) "You're the host: leaving closes the room for everyone."
                    else "You can rejoin with the same code while the room is open."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmLeave = false; vm.leaveRoom() }) { Text("Leave") }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Stay") } },
        )
    }
}

/** Passing, table or result, whichever the game is at. Shared by offline and online play. */
@Composable
private fun GameScreens(
    ui: GameUiState,
    onToggleCard: (com.example.hearts.game.Card) -> Unit,
    onConfirmPass: () -> Unit,
    onPlayCard: (com.example.hearts.game.Card) -> Unit,
    onNextHand: () -> Unit,
    onNewGame: ((TableSetup) -> Unit)?,
    canChangePlayers: Boolean,
    onReact: (String) -> Unit,
    onClaim: () -> Unit,
    onMoon: (String) -> Unit,
    onBack: () -> Unit,
) {
    when (ui.screen) {
        Screen.PASS -> PassScreen(ui, onToggleCard, onConfirmPass, onBack, onNewGame, canChangePlayers, onMoon)
        Screen.TABLE -> TableScreen(ui, onPlayCard, onNextHand, onBack, onNewGame, canChangePlayers, onReact, onClaim, onMoon)
        Screen.RESULT -> ResultScreen(ui, onNewGame, onBack)
    }
}
