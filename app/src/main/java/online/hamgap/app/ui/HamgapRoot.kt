package online.hamgap.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.flowOf
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.UserProfile
import online.hamgap.app.ui.auth.LoginScreen
import online.hamgap.app.ui.chat.ChatScreen
import online.hamgap.app.ui.chats.ChatListScreen
import online.hamgap.app.ui.components.HamgapBottomBar
import online.hamgap.app.ui.nav.Routes
import online.hamgap.app.ui.profile.ProfileScreen
import online.hamgap.app.ui.search.NewChatScreen
import online.hamgap.app.ui.settings.SettingsScreen

@Composable
fun HamgapRoot() {
    val authRepository = ServiceLocator.authRepository
    val uid by authRepository.authState
        .collectAsStateWithLifecycle(initialValue = authRepository.currentUid)

    if (uid == null) {
        LoginScreen()
    } else {
        MainNav()
    }
}

@Composable
private fun MainNav() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val isTab = route != null && Routes.tabs.any { it == route }
    val showBar = route == null || isTab

    val uid = ServiceLocator.authRepository.currentUid
    val profileFlow = remember(uid) {
        uid?.let { ServiceLocator.userRepository.observeProfile(it) } ?: flowOf<UserProfile?>(null)
    }
    val myProfile by profileFlow.collectAsStateWithLifecycle(initialValue = null)
    val myName = myProfile?.displayName.orEmpty()

    fun openTab(target: String) {
        navController.navigate(target) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BackHandler(enabled = isTab && route != Routes.CHATS) {
        openTab(Routes.CHATS)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBar) {
                HamgapBottomBar(
                    currentRoute = route,
                    myName = myName,
                    onSelect = { openTab(it) }
                )
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.CHATS,
            modifier = Modifier.padding(padding)
        ) {
            composable(Routes.CHATS) {
                ChatListScreen(
                    onOpenChat = { chatId, peerUid ->
                        navController.navigate(Routes.chat(chatId, peerUid))
                    },
                    onNewChat = { openTab(Routes.CONTACTS) }
                )
            }
            composable(Routes.CONTACTS) {
                NewChatScreen(
                    embedded = true,
                    onOpenChat = { chatId, peerUid ->
                        navController.navigate(Routes.chat(chatId, peerUid))
                    }
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen()
            }
            composable(Routes.PROFILE) {
                ProfileScreen()
            }
            composable(Routes.CHAT) { entry ->
                ChatScreen(
                    chatId = entry.arguments?.getString("chatId").orEmpty(),
                    peerUid = entry.arguments?.getString("peerUid").orEmpty(),
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
