package online.hamgap.app.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine

/**
 * محتوای تب کشف را زنده از Firestore می‌خواند.
 *
 * دو مجموعه دارد: `discover_banners` برای کارت تبلیغاتی و `discover_items` برای
 * مینی‌اپلیکیشن‌ها و کارت‌های «محبوب‌ترین‌ها». هر تغییری در پنل مدیریت، بدون
 * بستن اپ روی گوشی می‌نشیند.
 *
 * اگر مجموعه‌ای خالی باشد یا خواندنش اجازه نداشته باشد (مثلاً قوانین Firestore
 * هنوز منتشر نشده)، فهرست پیش‌فرض همان بخش نشان داده می‌شود؛ پس تب کشف هرگز
 * خطا یا صفحه‌ی خالی نشان نمی‌دهد.
 */
class DiscoverRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    fun observeContent(): Flow<DiscoverContent> = combine(
        observeBanners(),
        observeItems()
    ) { banners, items ->
        DiscoverContent(
            banners = banners.ifEmpty { DiscoverDefaults.banners },
            items = items.ifEmpty { DiscoverDefaults.items }
        )
    }

    private fun observeBanners(): Flow<List<DiscoverBanner>> = callbackFlow {
        val registration = firestore.collection(BANNERS)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    // خواندن نشد: پیش‌فرض‌ها نشان داده می‌شوند.
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val banners = snapshot?.documents
                    ?.map { it.toDiscoverBanner() }
                    ?.filter { it.imageUrl.isNotBlank() || it.title.isNotBlank() }
                    ?.sortedWith(compareBy({ it.order }, { it.title }))
                    .orEmpty()
                trySend(banners)
            }
        awaitClose { registration.remove() }
    }

    private fun observeItems(): Flow<List<DiscoverItem>> = callbackFlow {
        val registration = firestore.collection(ITEMS)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val items = snapshot?.documents
                    ?.map { it.toDiscoverItem() }
                    ?.filter { it.name.isNotBlank() }
                    ?.sortedWith(compareBy({ it.order }, { it.name }))
                    .orEmpty()
                trySend(items)
            }
        awaitClose { registration.remove() }
    }

    companion object {
        const val BANNERS = "discover_banners"
        const val ITEMS = "discover_items"
    }
}
