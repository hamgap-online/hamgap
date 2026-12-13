package online.hamgap.app.ui.nav

/**
 * Routes of the app. The first four are the bottom bar tabs.
 *
 * Settings is no longer a tab: it opens from the summary card inside the profile
 * screen, so it stays a normal pushed screen with a back arrow.
 */
object Routes {
    const val CHATS = "chats"
    const val CONTACTS = "contacts"
    const val DISCOVER = "discover"
    const val PROFILE = "profile"

    /** Pushed from the profile screen, not a tab. */
    const val SETTINGS = "settings"

    /** Pushed from the profile screen: name, bio, email and username. */
    const val EDIT_INFO = "edit_info"

    /** Pushed from the edit info page: change the @username. */
    const val USERNAME = "username"

    /** Pushed from the contacts tab: share the app with friends. */
    const val INVITE = "invite"

    const val CHAT = "chat/{chatId}/{peerUid}"

    fun chat(chatId: String, peerUid: String) = "chat/$chatId/$peerUid"

    val tabs = listOf(CHATS, CONTACTS, DISCOVER, PROFILE)
}
