package online.hamgap.app.ui

import online.hamgap.app.data.Errors
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.ListState
import online.hamgap.app.data.isGroupId
import online.hamgap.app.data.UserProfile
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import online.hamgap.app.ui.auth.AuthGateViewModel
import online.hamgap.app.ui.auth.GateState
import online.hamgap.app.ui.auth.OnboardingScreen
import online.hamgap.app.ui.auth.PhoneLoginScreen
import online.hamgap.app.ui.call.CallController
import online.hamgap.app.ui.call.CallScreen
import online.hamgap.app.ui.call.IncomingCallScreen
import online.hamgap.app.ui.chat.ChatScreen
import online.hamgap.app.ui.cinema.CinemaScreen
import online.hamgap.app.ui.chats.ChatListScreen
import online.hamgap.app.ui.components.HamgapBottomBar
import online.hamgap.app.ui.discover.DiscoverScreen
import online.hamgap.app.ui.discover.MiniAppScreen
import online.hamgap.app.ui.invite.InviteScreen
import online.hamgap.app.ui.nav.Routes
import online.hamgap.app.ui.profile.EditInfoScreen
import online.hamgap.app.ui.profile.GroupEditScreen
import online.hamgap.app.ui.profile.GroupProfileScreen
import online.hamgap.app.ui.profile.PeerProfileScreen
import online.hamgap.app.ui.profile.ProfileScreen
import online.hamgap.app.ui.profile.UsernameScreen
import online.hamgap.app.ui.search.NewChatScreen
import online.hamgap.app.ui.search.GroupSettingsScreen
import online.hamgap.app.ui.search.NewGroupScreen
import online.hamgap.app.ui.search.NewMessageScreen
import online.hamgap.app.ui.settings.SettingsScreen

/** پیش‌نویس گروه تازه (نام و اعضا) میان «گروه جدید» و «تنظیمات گروه». */
data class GroupDraft(val name: String, val members: List<String>) {
    companion object {
        val Saver = androidx.compose.runtime.saveable.Saver<GroupDraft?, List<String>>(
            save = { d -> if (d == null) emptyList() else listOf(d.name) + d.members },
            restore = { l -> if (l.isEmpty()) null else GroupDraft(l.first(), l.drop(1)) }
        )
    }
}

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
            key(current.uid) { MainNav(current.uid) }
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
    // نام و اعضای گروهی که هنوز ساخته نشده؛ با چرخش گوشی هم می‌ماند.
    var groupDraft by rememberSaveable(stateSaver = GroupDraft.Saver) { mutableStateOf<GroupDraft?>(null) }
    // میانبر گروه از صفحه‌ی اصلی گوشی: همان گروه را باز می‌کند.
    val pendingChat by online.hamgap.app.PendingOpen.chatId.collectAsStateWithLifecycle()
    LaunchedEffect(pendingChat) {
        pendingChat?.let { id ->
            online.hamgap.app.PendingOpen.chatId.value = null
            navController.navigate(Routes.chat(id, id)) { launchSingleTop = true }
        }
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val isTab = route != null && Routes.tabs.any { it == route }
    val imeVisible = WindowInsets.isImeVisible
    // در تماس، نوار تب زیر صفحه‌ی تماس پنهان می‌شود تا دکمه‌های سیستم تماس دیده شوند.
    val showBar = (route == null || isTab) && !imeVisible &&
        CallController.active == null && CallController.incoming == null

    val profileFlow = remember(uid) { ServiceLocator.userRepository.observeProfile(uid) }
    val myProfile by profileFlow.collectAsStateWithLifecycle(initialValue = null as UserProfile?)
    val myName = myProfile?.displayName.orEmpty()

    // تماس صوتی: شنونده‌ی زنگ‌های ورودی و نمایش صفحه‌ی تماس روی هر صفحه‌ای که کاربر باشد.
    LaunchedEffect(uid) { CallController.watch(uid) }
    val activeCall = CallController.active
    val incomingCall = CallController.incoming
    val callNotice = CallController.notice
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(callNotice) {
        val text = callNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        CallController.clearNotice()
    }

    LaunchedEffect(myName) {
        if (myName.isNotBlank()) ServiceLocator.chatRepository.updateCachedName(uid, myName)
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
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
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
                        onNewChat = { navController.navigate(Routes.NEW_MESSAGE) }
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
                composable(Routes.NEW_MESSAGE) {
                    NewMessageScreen(
                        onBack = { navController.popBackStack() },
                        onNewGroup = { navController.navigate(Routes.NEW_GROUP) },
                        onOpenChat = { chatId, peerUid ->
                            navController.navigate(Routes.chat(chatId, peerUid)) {
                                popUpTo(Routes.NEW_MESSAGE) { inclusive = true }
                            }
                        }
                    )
                }
                composable(Routes.NEW_GROUP) {
                    NewGroupScreen(
                        onBack = { navController.popBackStack() },
                        onNext = { name, members ->
                            groupDraft = GroupDraft(name, members)
                            navController.navigate(Routes.GROUP_SETTINGS)
                        }
                    )
                }
                composable(Routes.GROUP_SETTINGS) {
                    val draft = groupDraft
                    if (draft == null) {
                        // پردازش اپ بعد از چرخش یا بستن از نو ساخته شده و پیش‌نویس گم شده است.
                        LaunchedEffect(Unit) { navController.popBackStack(Routes.NEW_MESSAGE, inclusive = false) }
                    } else {
                        GroupSettingsScreen(
                            name = draft.name,
                            members = draft.members,
                            onBack = { navController.popBackStack() },
                            onCreated = { chatId ->
                                groupDraft = null
                                navController.navigate(Routes.chat(chatId, chatId)) {
                                    popUpTo(Routes.NEW_MESSAGE) { inclusive = true }
                                }
                            }
                        )
                    }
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
                // بنری که مقصدش «سینما» باشد، همین صفحه را باز می‌کند (بدون وب‌ویو).
                composable(Routes.CINEMA) {
                    CinemaScreen(
                        onBack = { navController.popBackStack() },
                        myName = myName,
                        myPhoto = myProfile?.photoUrl
                    )
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onEditInfo = { navController.navigate(Routes.EDIT_INFO) }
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
                        myName = myName,
                        onBack = { navController.popBackStack() },
                        // لمس کارت بالای گفت‌وگو پروفایل همان کاربر را باز می‌کند.
                        onOpenProfile = {
                            val chatArg = entry.arguments?.getString("chatId").orEmpty()
                            // گروه: صفحه‌ی اطلاعات گروه؛ گفت‌وگوی دو نفره: پروفایل طرف مقابل.
                            navController.navigate(
                                if (isGroupId(chatArg)) Routes.groupProfile(chatArg)
                                else Routes.peerProfile(entry.arguments?.getString("peerUid").orEmpty())
                            )
                        }
                    )
                }
                composable(
                    route = Routes.GROUP_PROFILE,
                    enterTransition = {
                        slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(240))
                    },
                    exitTransition = { fadeOut(tween(120)) },
                    popEnterTransition = { fadeIn(tween(150)) },
                    popExitTransition = {
                        slideOutHorizontally(tween(220)) { it / 4 } + fadeOut(tween(200))
                    }
                ) { entry ->
                    val groupChatId = entry.arguments?.getString("chatId").orEmpty()
                    val scope = rememberCoroutineScope()
                    GroupProfileScreen(
                        chatId = groupChatId,
                        onBack = { navController.popBackStack() },
                        onMessage = { navController.popBackStack() },
                        onEdit = { navController.navigate(Routes.groupEdit(groupChatId)) },
                        // ترک گروه: همه‌ی صفحه‌های گروه را ببند و به فهرست گفت‌وگوها برگرد.
                        onLeft = { navController.popBackStack(Routes.CHATS, inclusive = false) },
                        // لمس عضو: گفت‌وگوی خصوصی با او باز (یا ساخته) می‌شود.
                        onOpenMember = { member ->
                            scope.launch {
                                ServiceLocator.chatRepository.openDirectChat(member).onSuccess { id ->
                                    navController.navigate(Routes.chat(id, member.uid))
                                }.onFailure {
                                    snackbarHostState.showSnackbar(
                                        Errors.friendly(it, "باز نشد")
                                    )
                                }
                            }
                        }
                    )
                }
                composable(
                    route = Routes.GROUP_EDIT,
                    enterTransition = {
                        slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(240))
                    },
                    exitTransition = { fadeOut(tween(120)) },
                    popEnterTransition = { fadeIn(tween(150)) },
                    popExitTransition = {
                        slideOutHorizontally(tween(220)) { it / 4 } + fadeOut(tween(200))
                    }
                ) { entry ->
                    GroupEditScreen(
                        chatId = entry.arguments?.getString("chatId").orEmpty(),
                        onBack = { navController.popBackStack() },
                        // گروه حذف شد: همه‌ی صفحه‌های گروه را ببند و به فهرست گفت‌وگوها برگرد.
                        onClosed = { navController.popBackStack(Routes.CHATS, inclusive = false) }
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

            // صفحه‌ی تماس و زنگ ورودی روی همه‌ی صفحه‌ها می‌نشینند تا تماس از دست نرود.
            activeCall?.let { call ->
                BackHandler(enabled = true) { }
                CallScreen(call = call, onEnd = { CallController.hangUp() })
            }
            incomingCall?.let { invite ->
                BackHandler(enabled = true) { CallController.decline() }
                IncomingCallScreen(
                    invite = invite,
                    onAccept = { CallController.accept() },
                    onDecline = { CallController.decline() }
                )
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
