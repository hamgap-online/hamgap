package online.hamgap.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class UserRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val watchers = HashMap<String, Job>()
    private val _profiles = MutableStateFlow<Map<String, UserProfile>>(emptyMap())

    /** Live profiles of everybody the UI asked for through [watch]. */
    val profiles: StateFlow<Map<String, UserProfile>> = _profiles.asStateFlow()

    /** Starts (once) a listener for [uid] so names, photos and presence stay fresh. Main thread only. */
    fun watch(uid: String) {
        if (uid.isBlank() || watchers.containsKey(uid)) return
        watchers[uid] = scope.launch {
            observeProfile(uid).collect { profile ->
                if (profile != null) _profiles.update { it + (uid to profile) }
            }
        }
    }

    fun clearCache() {
        watchers.values.forEach { it.cancel() }
        watchers.clear()
        _profiles.value = emptyMap()
    }

    fun observeProfile(uid: String): Flow<UserProfile?> = callbackFlow {
        if (uid.isBlank()) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val registration = firestore.collection(AuthRepository.USERS).document(uid)
            .addSnapshotListener { snapshot, _ ->
                trySend(snapshot?.takeIf { it.exists() }?.toUserProfile())
            }
        awaitClose { registration.remove() }
    }

    /**
     * Prefix search on displayNameLower. With a blank term it returns the first people in the
     * directory, so the contacts tab is useful before anything is typed.
     */
    suspend fun search(term: String): Result<List<UserProfile>> = runCatching {
        val query = term.trim().lowercase()
        val base = firestore.collection(AuthRepository.USERS).orderBy("displayNameLower")
        val snapshot = if (query.isBlank()) {
            base.limit(60).get().await()
        } else {
            base.startAt(query).endAt(query + "\uF8FF").limit(40).get().await()
        }
        val me = auth.currentUser?.uid
        snapshot.documents
            .map { it.toUserProfile() }
            .filter { it.uid.isNotBlank() && it.uid != me && it.displayName.isNotBlank() }
    }

    /**
     * Finds people by their public @username. A blank term returns nothing: the directory is
     * never listed. Matches the exact handle first, then handles that start with the term.
     */
    suspend fun searchByUsername(term: String): Result<List<UserProfile>> = runCatching {
        val query = term.trim().removePrefix("@").lowercase()
        if (query.length < 2) return@runCatching emptyList()
        val snapshot = firestore.collection(AuthRepository.USERS)
            .orderBy("username")
            .startAt(query).endAt(query + "\uF8FF")
            .limit(30).get().await()
        val me = auth.currentUser?.uid
        snapshot.documents
            .map { it.toUserProfile() }
            .filter { it.uid.isNotBlank() && it.uid != me && it.displayName.isNotBlank() }
            .sortedByDescending { it.username == query }
    }

    /** Finds the one account registered with exactly this email, or null when there is none. */
    suspend fun findByEmail(rawEmail: String): Result<UserProfile?> = runCatching {
        val hash = AuthRepository.emailHash(rawEmail)
        if (hash.isBlank()) return@runCatching null
        val me = auth.currentUser?.uid
        firestore.collection(AuthRepository.USERS)
            .whereEqualTo("emailHash", hash).limit(3).get().await()
            .documents.map { it.toUserProfile() }
            .firstOrNull { it.uid.isNotBlank() && it.uid != me && it.displayName.isNotBlank() }
    }

    /** Presence heartbeat. Skipped when the user chose to hide their last seen time. */
    fun touchLastSeen(hidden: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        if (hidden) return
        firestore.collection(AuthRepository.USERS).document(uid)
            .set(mapOf("lastSeen" to FieldValue.serverTimestamp()), SetOptions.merge())
    }

    suspend fun setHideLastSeen(hidden: Boolean): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("حساب پیدا نشد")
        val patch = mutableMapOf<String, Any>("hideLastSeen" to hidden)
        if (hidden) patch["lastSeen"] = FieldValue.delete()
        firestore.collection(AuthRepository.USERS).document(uid)
            .set(patch, SetOptions.merge()).await()
    }

    suspend fun setPhotoUrl(url: String): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("حساب پیدا نشد")
        firestore.collection(AuthRepository.USERS).document(uid)
            .set(mapOf("photoUrl" to url), SetOptions.merge()).await()
    }
}
