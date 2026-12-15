package online.hamgap.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.flowOf
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.ListState
import online.hamgap.app.data.UserProfile
import online.hamgap.app.ui.auth.AuthGateViewModel
import online.hamgap.app.ui.auth.GateState
import online.hamgap.app.ui.announcements.AnnouncementsScreen
import online.hamgap.app.ui.auth.OnboardingScreen
import online.hamgap.app.ui.auth.PhoneLoginScreen
import online.hamgap.app.ui.chat.ChatScreen
import online.hamgap.app.ui.chats.ChatListScreen
import online.hamgap.app.ui.components.HamgapBottomBar
import online.hamgap.app.ui.discover.DiscoverScreen
import online.hamgap.app.ui.discover.MiniAppScreen
import online.hamgap.app.ui.invite.InviteScreen
import online.hamgap.app.push.PushRouter
import online.hamgap.app.push.PushTokens
import online.hamgap.app.ui.nav.Routes
import online.hamgap.app.ui.profile.EditInfoScreen
import online.hamgap.app.ui.profile.PeerProfileScreen
import online.hamgap.app.ui.profile.ProfileScreen
import online.hamgap.app.ui.profile.UsernameScreen
import online.hamgap.app.ui.search.NewChatScreen
import online.hamgap.app.ui.settings.SettingsScreen

/**
 * The three doors of the app, in order: the number login form, the first entry form that asks
 * for a name and a @username, and finally the chats.
 */
@Composable
fun HamgapRoot(gate: AuthGateViewModel = viewModel()) {
    val state by gate.state.collectAsStateWithLifecycle()
    when (val current = state) {
        is GateState.SignedOut -> PhoneLoginScreen()
        is GateState.Onboarding -> OnboardingScreen()
        is GateState.Ready -> // A new account gets a fresh navigation stack and fresh ViewModels.
            key(current.uid) {
                // بعد از ورود، اجازه‌ی اعلان گرفته می‌شود (اندروید ۱۳ به بالا).
                NotificationPermissionGate()
                MainNav(current.uid)
            }
        is GateState.Loading -> Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(strokeWidth = 2.5.dp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MainNav(uid: String) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val isTab = route != null && Routes.tabs.any { it == route }
    val imeVisible = WindowInsets.isImeVisible
    val showBar = (route == null || isTab) && !imeVisible

    val profileFlow = remember(uid) { ServiceLocator.userRepository.observeProfile(uid) }
    val myProfile by profileFlow.collectAsStateWithLifecycle(initialValue = null as UserProfile?)
    val myName = myProfile?.displayName.orEmpty()

    LaunchedEffect(myName) {
        if (myName.isNotBlank()) ServiceLocator.chatRepository.updateCachedName(uid, myName)
    }

    val context = LocalContext.current

    // توکن اعلان همین گوشی روی پروفایل ثبت می‌شود تا پوش بیاید.
    LaunchedEffect(uid) { PushTokens.sync(context) }

    // کاربر روی اعلان زده و باید همان گفت‌وگو باز شود.
    val pendingPush by PushRouter.pending.collectAsStateWithLifecycle()
    LaunchedEffect(pendingPush) {
        val open = pendingPush ?: return@LaunchedEffect
        PushRouter.consume()
        val target = if (open.peerUid.isBlank()) Routes.CHATS else Routes.chat(open.chatId, open.peerUid)
        navController.navigate(target) { launchSingleTop = true }
    }

    // کاربر روی اعلان یک «اطلاعیه» زده و باید صفحه‌ی اطلاعیه‌ها باز شود.
    val pendingAnnouncements by PushRouter.announcements.collectAsStateWithLifecycle()
    LaunchedEffect(pendingAnnouncements) {
        if (!pendingAnnouncements) return@LaunchedEffect
        PushRouter.consumeAnnouncements()
        navController.navigate(Routes.ANNOUNCEMENTS) { launchSingleTop = true }
    }

    // Total unread messages for the badge on the chats tab.
    val chatsFlow = remember(uid) { ServiceLocator.chatRepository.observeChats() }
    val chats by chatsFlow.collectAsStateWithLifecycle(initialValue = ListState())
    val unreadTotal = chats.items.sumOf { it.unread }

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

    // نوار تب دیگر در جای مخصوص خودش نیست: روی محتوا شناور است تا لیست‌ها از
    // زیرش رد شوند و لبه‌ی بریده‌شده‌ای بالای نوار نماند.
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = Routes.CHATS,
                modifier = Modifier.padding(padding),
                enterTransition = { fadeIn(tween(150)) },
                exitTransition = { fadeOut(tween(120)) },
                popEnterTransition = { fadeIn(tween(150)) },
                popExitTransition = { fadeOut(tween(120)) }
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
                        onOpenChat = { chatId, peerUid ->
                            navController.navigate(Routes.chat(chatId, peerUid))
                        },
                        onInvite = { navController.navigate(Routes.INVITE) }
                    )
                }
                composable(Routes.INVITE) {
                    InviteScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.DISCOVER) {
                    DiscoverScreen(
                        myName = myName,
                        myPhoto = myProfile?.photoUrl,
                        onOpenRoute = { target ->
                            if (Routes.tabs.any { it == target }) openTab(target)
                            else navController.navigate(target)
                        },
                        // لینک مینی‌اپ‌ها در مرورگر داخلی خود اپ باز می‌شود، نه در کروم.
                        onOpenWeb = { url, title -> navController.navigate(Routes.miniApp(url, title)) }
                    )
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onEditInfo = { navController.navigate(Routes.EDIT_INFO) },
                        onAnnouncements = { navController.navigate(Routes.ANNOUNCEMENTS) }
                    )
                }
                composable(Routes.ANNOUNCEMENTS) {
                    AnnouncementsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenWeb = { url, title ->
                            navController.navigate(Routes.miniApp(url, title))
                        }
                    )
                }
                composable(Routes.PROFILE) {
                    ProfileScreen(
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onEditInfo = { navController.navigate(Routes.EDIT_INFO) }
                    )
                }
                composable(Routes.EDIT_INFO) {
                    EditInfoScreen(
                        onBack = { navController.popBackStack() },
                        onEditUsername = { navController.navigate(Routes.USERNAME) }
                    )
                }
                composable(Routes.USERNAME) {
                    UsernameScreen(onBack = { navController.popBackStack() })
                }
                composable(
                    route = Routes.MINI_APP,
                    enterTransition = {
                        slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(240))
                    },
                    exitTransition = { fadeOut(tween(120)) },
                    popEnterTransition = { fadeIn(tween(150)) },
                    popExitTransition = {
                        slideOutHorizontally(tween(220)) { it / 4 } + fadeOut(tween(200))
                    }
                ) { entry ->
                    MiniAppScreen(
                        url = entry.arguments?.getString("url").orEmpty(),
                        title = entry.arguments?.getString("title").orEmpty(),
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(
                    route = Routes.CHAT,
                    enterTransition = {
                        slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(240))
                    },
                    exitTransition = { fadeOut(tween(120)) },
                    popEnterTransition = { fadeIn(tween(150)) },
                    popExitTransition = {
                        slideOutHorizontally(tween(220)) { it / 4 } + fadeOut(tween(200))
                    }
                ) { entry ->
                    ChatScreen(
                        chatId = entry.arguments?.getString("chatId").orEmpty(),
                        peerUid = entry.arguments?.getString("peerUid").orEmpty(),
                        onBack = { navController.popBackStack() },
                        // لمس کارت بالای گفت‌وگو پروفایل همان کاربر را باز می‌کند.
                        onOpenProfile = {
                            navController.navigate(
                                Routes.peerProfile(entry.arguments?.getString("peerUid").orEmpty())
                            )
                        }
                    )
                }
                composable(
                    route = Routes.PEER_PROFILE,
                    enterTransition = {
                        slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(240))
                    },
                    exitTransition = { fadeOut(tween(120)) },
                    popEnterTransition = { fadeIn(tween(150)) },
                    popExitTransition = {
                        slideOutHorizontally(tween(220)) { it / 4 } + fadeOut(tween(200))
                    }
                ) { entry ->
                    PeerProfileScreen(
                        peerUid = entry.arguments?.getString("peerUid").orEmpty(),
                        onBack = { navController.popBackStack() },
                        onMessage = { navController.popBackStack() }
                    )
                }
            }

            if (showBar) {
                HamgapBottomBar(
                    currentRoute = route,
                    myName = myName,
                    myPhoto = myProfile?.photoUrl,
                    chatsBadge = unreadTotal,
                    onSelect = { openTab(it) },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

/**
 * اجازه‌ی اعلان در اندروید ۱۳ به بالا. یک‌بار بعد از ورود پرسیده می‌شود؛ اگر کاربر
 * رد کند، اپ باز هم کار می‌کند و اعلان‌ها فقط نمی‌آیند.
 */
@Composable
private fun NotificationPermissionGate() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
