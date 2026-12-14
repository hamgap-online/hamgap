package online.hamgap.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * تنها راه ورود به هم‌گپ شماره موبایل است. هیچ ایمیل و رمزی از کاربر پرسیده نمی‌شود:
 * شماره با کد واتساپ ثابت می‌شود و نشست Firebase از همان شماره ساخته می‌شود.
 */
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

    /**
     * Keeps the profile document findable without inventing a name for anybody. A missing
     * document is created and the number is stored only as a hash, so people can be found by
     * it without the number itself being public. Fields older builds wrote for the email
     * login are scrubbed here.
     */
    suspend fun ensureProfile(): Result<Unit> = runCatching {
        val user = auth.currentUser ?: return@runCatching
        val ref = firestore.collection(USERS).document(user.uid)
        val snapshot = ref.get().await()
        val patch = mutableMapOf<String, Any>()
        // The profile document is readable by every signed in user, so the account address
        // lives in Firebase Auth only. Older builds left these two behind.
        if (snapshot.contains("email")) patch["email"] = FieldValue.delete()
        if (snapshot.contains("emailHash")) patch["emailHash"] = FieldValue.delete()
        if (snapshot.contains("pendingVerification")) patch["pendingVerification"] = FieldValue.delete()
        val phone = phoneOf(user.email)
        if (phone.isNotEmpty()) {
            val key = phoneHash(phone)
            if (snapshot.getString("phoneHash") != key) patch["phoneHash"] = key
            if (snapshot.getString("authMethod") != PHONE_METHOD) patch["authMethod"] = PHONE_METHOD
        }
        if (!snapshot.exists()) {
            patch["createdAt"] = FieldValue.serverTimestamp()
            patch["lastSeen"] = FieldValue.serverTimestamp()
        } else {
            // Accounts from older builds keep working even when their search key went missing.
            val name = snapshot.getString("displayName").orEmpty()
            if (name.isNotBlank() && snapshot.getString("displayNameLower").isNullOrBlank()) {
                patch["displayNameLower"] = name.lowercase()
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
     * The first page after the number is confirmed: a name and a handle are required, the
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

    /** The number of the signed in account, as digits, or an empty string. */
    val currentPhone: String get() = phoneOf(auth.currentUser?.email)

    /** The number as it is shown on screen: with a plus, like any international number. */
    val displayPhone: String get() = currentPhone.let { if (it.isBlank()) "" else "+$it" }

    /**
     * Signs in the number that just passed the WhatsApp code, opening the account on the first
     * visit. Firebase knows nothing about people who have no email, so the number becomes a
     * private address that only this app can produce, with a password derived from that same
     * number. The profile document, the rules and the rest of the app stay untouched.
     */
    suspend fun signInWithPhone(phone: String): Result<Unit> = runCatching {
        val clean = OtpApi.normalizePhone(phone)
        require(clean.length in 8..15) { "شماره موبایل درست نیست" }
        val address = phoneEmail(clean)
        val secret = phoneSecret(clean)
        val attempt = runCatching { auth.signInWithEmailAndPassword(address, secret).await() }
        if (attempt.isFailure) {
            val code = (attempt.exceptionOrNull() as? FirebaseAuthException)?.errorCode
            if (code == "ERROR_NETWORK_REQUEST_FAILED") error("اتصال اینترنت برقرار نیست")
            // No account yet, or the derived password no longer matches: try to open it.
            val created = runCatching { auth.createUserWithEmailAndPassword(address, secret).await() }
            if (created.isFailure) {
                val reason = (created.exceptionOrNull() as? FirebaseAuthException)?.errorCode
                if (reason == "ERROR_EMAIL_ALREADY_IN_USE") error("این شماره با رمز دیگری ثبت شده است")
                throw IllegalStateException(Errors.auth(created.exceptionOrNull()))
            }
        }
        ensureProfile().getOrThrow()
    }

    fun signOut() = auth.signOut()

    companion object {
        /** Private domain of the stand-in addresses that a phone number signs in with. */
        const val PHONE_DOMAIN = "phone.hamgap.online"

        /** Written on phone accounts so the rest of the app can tell them apart. */
        const val PHONE_METHOD = "phone"

        /**
         * Salt of the password derived from a number. It is inside the beta build because the
         * app talks to the code service itself; moving that behind our own server retires it.
         */
        private const val PHONE_SALT = "157f4d3822a15cf7bb026f56d32d6650"

        /** SHA-256 of the normalized number, so people can be found by phone without it being public. */
        fun phoneHash(phone: String?): String {
            val clean = OtpApi.normalizePhone(phone.orEmpty())
            if (clean.isBlank()) return ""
            return sha256(clean)
        }

        /** The private address a number signs in with. */
        fun phoneEmail(phone: String): String = "$phone@$PHONE_DOMAIN"

        /** The number inside a phone address, or an empty string for an ordinary email. */
        fun phoneOf(email: String?): String {
            val address = email.orEmpty().trim().lowercase()
            if (!address.endsWith("@$PHONE_DOMAIN")) return ""
            return address.substringBefore("@")
        }

        /** Deterministic password for a phone account: same number, same password, every device. */
        private fun phoneSecret(phone: String): String = sha256("$PHONE_SALT|$phone").take(40)

        private fun sha256(value: String): String =
            java.security.MessageDigest.getInstance("SHA-256")
                .digest(value.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }

        const val USERS = "users"
        const val NAME_MAX = 40
        val USERNAME_REGEX = Regex("^[a-z0-9_]{5,24}$")
    }
}
