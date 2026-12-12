package online.hamgap.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import online.hamgap.app.ServiceLocator
import online.hamgap.app.ui.auth.LoginScreen
import online.hamgap.app.ui.chat.ChatScreen
import online.hamgap.app.ui.chats.ChatListScreen
import online.hamgap.app.ui.search.NewChatScreen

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

    NavHost(navController = navController, startDestination = ROUTE_CHATS) {
        composable(ROUTE_CHATS) {
            ChatListScreen(
                onOpenChat = { chatId, peerUid ->
                    navController.navigate("chat/$chatId/$peerUid")
                },
                onNewChat = { navController.navigate(ROUTE_SEARCH) }
            )
        }
        composable(ROUTE_SEARCH) {
            NewChatScreen(
                onBack = { navController.popBackStack() },
                onOpenChat = { chatId, peerUid ->
                    navController.popBackStack()
                    navController.navigate("chat/$chatId/$peerUid")
                }
            )
        }
        composable("chat/{chatId}/{peerUid}") { entry ->
            ChatScreen(
                chatId = entry.arguments?.getString("chatId").orEmpty(),
                peerUid = entry.arguments?.getString("peerUid").orEmpty(),
                onBack = { navController.popBackStack() }
            )
        }
    }
}

private const val ROUTE_CHATS = "chats"
private const val ROUTE_SEARCH = "search"
