package online.hamgap.app.ui.nav

/** Routes of the app. The first four are the bottom bar tabs. */
object Routes {
    const val CHATS = "chats"
    const val CONTACTS = "contacts"
    const val SETTINGS = "settings"
    const val PROFILE = "profile"

    const val CHAT = "chat/{chatId}/{peerUid}"

    fun chat(chatId: String, peerUid: String) = "chat/$chatId/$peerUid"

    val tabs = listOf(CHATS, CONTACTS, SETTINGS, PROFILE)
}
