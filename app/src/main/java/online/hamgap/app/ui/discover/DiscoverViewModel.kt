package online.hamgap.app.ui.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.DiscoverBanner
import online.hamgap.app.data.DiscoverContent
import online.hamgap.app.data.DiscoverItem

/** یک دسته از مینی‌اپلیکیشن‌ها؛ مثل «ارتباط» یا «حساب من». */
data class DiscoverGroup(val category: String, val items: List<DiscoverItem>)

data class DiscoverUiState(
    val loading: Boolean = true,
    val banners: List<DiscoverBanner> = emptyList(),
    val groups: List<DiscoverGroup> = emptyList(),
    val popular: List<DiscoverItem> = emptyList(),
    val query: String = "",
    val searchOpen: Boolean = false
) {
    /** جست‌وجو باز است یا چیزی در آن نوشته شده. */
    val searchActive: Boolean get() = searchOpen || query.isNotBlank()

    /** همه‌ی نتایج جست‌وجو، مینی‌اپ و محبوب‌ها با هم. */
    val results: List<DiscoverItem>
        get() = groups.flatMap { it.items } + popular

    val hasCategories: Boolean get() = groups.size > 1
}

/**
 * وضعیت تب کشف.
 *
 * محتوا از [online.hamgap.app.data.DiscoverRepository] می‌آید و جست‌وجو روی همان
 * چیزی کار می‌کند که روی صفحه است، پس نه درخواست تازه‌ای می‌رود نه اینترنت لازم است.
 */
class DiscoverViewModel : ViewModel() {

    private val repository = ServiceLocator.discoverRepository
    private val query = MutableStateFlow("")
    private val searchOpen = MutableStateFlow(false)

    /** null یعنی هنوز اولین پاسخ Firestore نیامده. */
    private val content = repository.observeContent()
        .map<DiscoverContent, DiscoverContent?> { it }
        .catch { emit(DiscoverContent()) }
        .onStart { emit(null) }

    val state: StateFlow<DiscoverUiState> =
        combine(content, query, searchOpen) { content, query, searchOpen ->
            if (content == null) {
                return@combine DiscoverUiState(
                    loading = true,
                    query = query,
                    searchOpen = searchOpen
                )
            }
            val items = filter(content.items, query)
            DiscoverUiState(
                loading = false,
                banners = content.banners,
                groups = group(items.filter { !it.isPopular }),
                popular = items.filter { it.isPopular },
                query = query,
                searchOpen = searchOpen
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DiscoverUiState()
        )

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun openSearch() {
        searchOpen.value = true
    }

    /** بستن جست‌وجو هم متن را پاک می‌کند تا صفحه به حالت عادی برگردد. */
    fun closeSearch() {
        query.value = ""
        searchOpen.value = false
    }

    private fun filter(items: List<DiscoverItem>, rawQuery: String): List<DiscoverItem> {
        val needle = rawQuery.trim()
        if (needle.isEmpty()) return items
        return items.filter { item ->
            item.name.contains(needle, ignoreCase = true) ||
                item.description.contains(needle, ignoreCase = true) ||
                item.category.contains(needle, ignoreCase = true)
        }
    }

    /** دسته‌ها به ترتیب اولین آیتمشان می‌آیند، نه به ترتیب حروف. */
    private fun group(items: List<DiscoverItem>): List<DiscoverGroup> =
        items.groupBy { it.category.ifBlank { DEFAULT_CATEGORY } }
            .map { (category, list) -> DiscoverGroup(category, list) }

    private companion object {
        const val DEFAULT_CATEGORY = "امکانات"
    }
}
