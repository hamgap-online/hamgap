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

    val authState: Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun signIn(email: String, password: String): Result<Unit> = runCatching {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
        ensureProfile().getOrThrow()
    }

    suspend fun signUp(email: String, password: String, displayName: String): Result<Unit> = runCatching {
        val name = displayName.trim().ifBlank { email.substringBefore("@") }
        val created = auth.createUserWithEmailAndPassword(email.trim(), password).await()
        val user = created.user ?: error("حساب ساخته نشد")
        firestore.collection(USERS).document(user.uid).set(
            mapOf(
                "displayName" to name,
                "displayNameLower" to name.lowercase(),
                "username" to usernameFor(email, user.uid),
                "emailHash" to emailHash(email),
                "createdAt" to FieldValue.serverTimestamp(),
                "lastSeen" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    /** Sends the password reset mail. The address never has to exist in Firestore. */
    suspend fun sendPasswordReset(email: String): Result<Unit> = runCatching {
        val address = email.trim()
        require(address.isNotBlank()) { "ایمیل را بنویس" }
        auth.sendPasswordResetEmail(address).await()
    }

    /**
     * Makes sure the profile document exists and can be found by search. Accounts created by
     * older builds may be missing displayNameLower, so it is backfilled here.
     */
    suspend fun ensureProfile(): Result<Unit> = runCatching {
        val user = auth.currentUser ?: return@runCatching
        val ref = firestore.collection(USERS).document(user.uid)
        val snapshot = ref.get().await()
        val name = snapshot.getString("displayName")?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")
            ?: "کاربر"
        // The profile document is readable by every signed in user, so the email lives in
        // Firebase Auth only. Older accounts get the field scrubbed here.
        val patch = mutableMapOf<String, Any>(
            "displayName" to name,
            "email" to FieldValue.delete()
        )
        if (snapshot.getString("displayNameLower").isNullOrBlank()) {
            patch["displayNameLower"] = name.lowercase()
        }
        // The handle is public like the name. Older accounts never had one, so it is
        // created here the first time they open the app.
        if (snapshot.getString("username").isNullOrBlank()) {
            patch["username"] = usernameFor(user.email, user.uid)
        }
        // Only a hash of the address is public, so people can be found by the exact email
        // without the address itself ever being readable.
        val hash = emailHash(user.email)
        if (hash.isNotBlank() && snapshot.getString("emailHash") != hash) {
            patch["emailHash"] = hash
        }
        if (!snapshot.exists()) {
            patch["createdAt"] = FieldValue.serverTimestamp()
        }
        ref.set(patch, SetOptions.merge()).await()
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
