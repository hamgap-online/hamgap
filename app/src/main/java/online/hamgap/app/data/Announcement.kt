package online.hamgap.app.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * پیام عمومی مدیریت هم‌گپ (اطلاعیه).
 *
 * مدیر از اپ مدیریت (`hamgap-admin`) یک پیام عمومی می‌نویسد و آن پیام در همین مجموعه
 * می‌ماند تا از صفحه‌ی «اطلاعیه‌ها» خوانده شود. نوشتن این مجموعه فقط از اپ مدیریت
 * ممکن است، چون قاعده‌ی `isAdmin()` در `firestore.rules` جلوی بقیه را می‌گیرد.
 *
 * ```
 * broadcasts/{id}   title, body, link, createdBy, createdAt
 * ```
 */
data class Announcement(
    val id: String,
    val title: String,
    val body: String,
    val link: String,
    /** زمان ساخت، به میلی‌ثانیه؛ `null` یعنی سند تازه ساخته شده و مهر سرور نرسیده. */
    val createdAt: Long?
)

class AnnouncementRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    /**
     * فهرست زنده‌ی اطلاعیه‌ها، تازه‌ترین بالا.
     *
     * مرتب‌سازی روی یک فیلد است، پس به ایندکس ترکیبی نیاز ندارد. اطلاعیه‌ای که هنوز
     * ارسالش تمام نشده هم می‌آید و در صفحه با برچسب «در حال ارسال» نشان داده می‌شود.
     */
    fun observe(): Flow<ListState<Announcement>> = callbackFlow {
        val registration = firestore.collection(COLLECTION)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(LIMIT)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(ListState(emptyList(), loading = false, error = Errors.firestore(error)))
                } else {
                    val items = snapshot?.documents?.map { it.toAnnouncement() }.orEmpty()
                    trySend(ListState(items, loading = false))
                }
            }
        awaitClose { registration.remove() }
    }

    companion object {
        const val COLLECTION = "broadcasts"
        private const val LIMIT = 50L
    }
}

private fun DocumentSnapshot.toAnnouncement(): Announcement = Announcement(
    id = id,
    title = getString("title").orEmpty(),
    body = getString("body").orEmpty(),
    link = getString("link").orEmpty(),
    createdAt = getTimestamp("createdAt")?.toDate()?.time
)
