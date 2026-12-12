package online.hamgap.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class UserRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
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

    /** Prefix search on displayNameLower, a single field index, so no setup is needed. */
    suspend fun search(term: String): Result<List<UserProfile>> = runCatching {
        val query = term.trim().lowercase()
        if (query.isBlank()) return@runCatching emptyList()
        val snapshot = firestore.collection(AuthRepository.USERS)
            .orderBy("displayNameLower")
            .startAt(query)
            .endAt(query + "\uF8FF")
            .limit(25)
            .get()
            .await()
        val me = auth.currentUser?.uid
        snapshot.documents
            .map { it.toUserProfile() }
            .filter { it.uid.isNotBlank() && it.uid != me }
    }
}
