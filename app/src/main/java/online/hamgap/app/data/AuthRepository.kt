package online.hamgap.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    val currentUid: String? get() = auth.currentUser?.uid
    val currentUser: FirebaseUser? get() = auth.currentUser

    /** What Firebase Auth last told us about the address. Refreshed by [refreshVerification]. */
    val isEmailVerified: Boolean get() = auth.currentUser?.isEmailVerified == true

    val authState: Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun signIn(email: String, password: String): Result<Unit> = runCatching {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
        ensureProfile().getOrThrow()
    }

    /**
     * Creates the account, then mails the confirmation link. The profile document stays empty
     * of a name and a handle on purpose: the first entry after the address is confirmed is the
     * page that asks for them.
     */
    suspend fun signUp(email: String, password: String): Result<Unit> = runCatching {
        val address = email.trim()
        val created = auth.createUserWithEmailAndPassword(address, password).await()
        val user = created.user ?: error("حساب ساخته نشد")
        firestore.collection(USERS).document(user.uid).set(
            mapOf(
                "emailHash" to emailHash(address),
                "pendingVerification" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "lastSeen" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
        // A failed mail must not undo the account: the confirmation screen can resend it.
        runCatching { user.sendEmailVerification().await() }
    }

    /** Sends the confirmation link again. */
    suspend fun sendVerificationEmail(): Result<Unit> = runCatching {
        val user = auth.currentUser ?: error("حساب پیدا نشد")
        require(!user.isEmailVerified) { "ایمیل قبلاً تأیید شده است" }
        user.sendEmailVerification().await()
    }

    /**
     * Asks the server whether the link was clicked, instead of trusting the cached flag.
     * A confirmed address clears the pending mark so the app stops asking.
     */
    suspend fun refreshVerification(): Result<Boolean> = runCatching {
        val user = auth.currentUser ?: return@runCatching false
        user.reload().await()
        val verified = user.isEmailVerified
        if (verified) clearPendingVerification()
        verified
    }

    private suspend fun clearPendingVerification() {
        val uid = auth.currentUser?.uid ?: return
        runCatching {
            firestore.collection(USERS).document(uid)
                .set(mapOf("pendingVerification" to false), SetOptions.merge()).await()
        }
    }

    /** Sends the password reset mail. The address never has to exist in Firestore. */
    suspend fun sendPasswordReset(email: String): Result<Unit> = runCatching {
        val address = email.trim()
        require(address.isNotBlank()) { "ایمیل را بنویس" }
        auth.sendPasswordResetEmail(address).await()
    }

    /**
     * Keeps the profile document findable without inventing a name for anybody. A missing
     * document is created, an address confirmed in the meantime is un-marked, and the public
     * email hash is kept fresh. displayName and username are only written by the person
     * themselves: the app no longer fills them in from the address.
     */
    suspend fun ensureProfile(): Result<Unit> = runCatching {
        val user = auth.currentUser ?: return@runCatching
        val ref = firestore.collection(USERS).document(user.uid)
        val snapshot = ref.get().await()
        val patch = mutableMapOf<String, Any>()
        // The profile document is readable by every signed in user, so the email lives in
        // Firebase Auth only. Older accounts get the field scrubbed here.
        if (snapshot.contains("email")) patch["email"] = FieldValue.delete()
        // Only a hash of the address is public, so people can be found by the exact email
        // without the address itself ever being readable.
        val hash = emailHash(user.email)
        if (hash.isNotBlank() && snapshot.getString("emailHash") != hash) {
            patch["emailHash"] = hash
        }
        if (!snapshot.exists()) {
            patch["createdAt"] = FieldValue.serverTimestamp()
            patch["lastSeen"] = FieldValue.serverTimestamp()
            patch["pendingVerification"] = !user.isEmailVerified
        } else {
            // Accounts from older builds keep working even when their search key went missing.
            val name = snapshot.getString("displayName").orEmpty()
            if (name.isNotBlank() && snapshot.getString("displayNameLower").isNullOrBlank()) {
                patch["displayNameLower"] = name.lowercase()
            }
            if (user.isEmailVerified && snapshot.getBoolean("pendingVerification") == true) {
                patch["pendingVerification"] = false
            }
        }
        if (patch.isNotEmpty()) ref.set(patch, SetOptions.merge()).await()
    }

    /** Renames the account. displayNameLower is written too so search keeps finding it. */
    suspend fun updateDisplayName(raw: String): Result<Unit> = runCatching {
        val user = auth.currentUser ?: error("حساب پیدا نشد")
        val name = raw.trim()
        require(name.isNotBlank()) { "نام نمایشی نمی‌تواند خالی باشد" }
        firestore.collection(USERS).document(user.uid).set(
            mapOf(
                "displayName" to name,
                "displayNameLower" to name.lowercase()
            ),
            SetOptions.merge()
        ).await()
    }

    /**
     * Public handle shown as @username. It comes from the address once and never changes with
     * the display name, so people keep the same handle when they rename themselves.
     */
    private fun usernameFor(email: String?, uid: String): String {
        val base = email.orEmpty().substringBefore("@").lowercase()
            .filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }
            .trim('_')
        val suffix = uid.take(6).lowercase().filter { it in 'a'..'z' || it in '0'..'9' }
        return when {
            base.length >= 5 -> base.take(24)
            else -> (base + "user" + suffix).take(24)
        }
    }

    /**
     * Saves the "edit info" page: first name and last name. displayName is stored as
     * "first last" so chats and search keep working, lastName is kept separately so the
     * page can show the two fields again.
     */
    suspend fun updateAccountInfo(rawFirstName: String, rawLastName: String): Result<Unit> = runCatching {
        val user = auth.currentUser ?: error("حساب پیدا نشد")
        val first = rawFirstName.trim()
        val last = rawLastName.trim()
        require(first.isNotBlank()) { "نام نمی‌تواند خالی باشد" }
        val full = if (last.isBlank()) first else "$first $last"
        firestore.collection(USERS).document(user.uid).set(
            mapOf(
                "displayName" to full,
                "displayNameLower" to full.lowercase(),
                "lastName" to last
            ),
            SetOptions.merge()
        ).await()
    }

    /**
     * The first page after the address is confirmed: a name and a handle are required, the
     * family name is optional. Nothing else in the app is reachable before this succeeds.
     */
    suspend fun completeOnboarding(
        rawFirstName: String,
        rawLastName: String,
        rawUsername: String
    ): Result<Unit> = runCatching {
        val user = auth.currentUser ?: error("حساب پیدا نشد")
        val first = rawFirstName.trim()
        val last = rawLastName.trim()
        val username = rawUsername.trim().removePrefix("@").lowercase()
        require(first.isNotBlank()) { "نام نمی‌تواند خالی باشد" }
        require(first.length <= NAME_MAX) { "نام حداکثر ۴۰ نویسه باشد" }
        require(USERNAME_REGEX.matches(username)) {
            "نام کاربری باید ۵ تا ۲۴ نویسه و فقط a-z، ۰-۹ و _ باشد"
        }
        val users = firestore.collection(USERS)
        val taken = users.whereEqualTo("username", username).limit(2).get().await()
            .documents.any { it.id != user.uid }
        require(!taken) { "این نام کاربری قبلاً گرفته شده" }
        val full = if (last.isBlank()) first else "$first $last"
        users.document(user.uid).set(
            mapOf(
                "displayName" to full,
                "displayNameLower" to full.lowercase(),
                "lastName" to last,
                "username" to username,
                "onboarded" to true,
                "lastSeen" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
    }

    /** True when [username] is well formed (5 to 24 letters, digits or underscore). */
    fun isValidUsername(username: String): Boolean = USERNAME_REGEX.matches(username)

    /** True when nobody else already uses [username]. */
    suspend fun isUsernameFree(username: String): Result<Boolean> = runCatching {
        val uid = auth.currentUser?.uid ?: error("حساب پیدا نشد")
        firestore.collection(USERS).whereEqualTo("username", username).limit(2).get().await()
            .documents.none { it.id != uid }
    }

    /** Saves the @username. It must be well formed and unique among all users. */
    suspend fun updateUsername(raw: String): Result<Unit> = runCatching {
        val user = auth.currentUser ?: error("حساب پیدا نشد")
        val username = raw.trim().removePrefix("@").lowercase()
        require(USERNAME_REGEX.matches(username)) {
            "نام کاربری باید ۵ تا ۲۴ نویسه و فقط a-z، ۰-۹ و _ باشد"
        }
        val users = firestore.collection(USERS)
        val taken = users.whereEqualTo("username", username).limit(2).get().await()
            .documents.any { it.id != user.uid }
        require(!taken) { "این نام کاربری قبلاً گرفته شده" }
        users.document(user.uid).set(mapOf("username" to username), SetOptions.merge()).await()
    }

    fun signOut() = auth.signOut()

    val currentEmail: String get() = auth.currentUser?.email.orEmpty()

    companion object {
        /** SHA-256 of the trimmed, lowercased address, as lowercase hex. Blank for a blank address. */
        fun emailHash(email: String?): String {
            val clean = email.orEmpty().trim().lowercase()
            if (clean.isBlank()) return ""
            return java.security.MessageDigest.getInstance("SHA-256")
                .digest(clean.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        }

        const val USERS = "users"
        const val NAME_MAX = 40
        val USERNAME_REGEX = Regex("^[a-z0-9_]{5,24}$")
    }
}
