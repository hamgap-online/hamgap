package online.hamgap.app.ui.cinema

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.CinemaFilm
import online.hamgap.app.util.readCinemaWatched
import online.hamgap.app.util.writeCinemaWatched

/**
 * چه چیزی در صفحه‌ی سینما دیده می‌شود.
 *
 * همه‌چیز از همان فهرست فیلم‌های Firestore ساخته می‌شود؛ هیچ داده‌ی تازه‌ای لازم
 * نیست: «کوتاه» از دسته‌ی فیلم می‌آید، «دسته‌بندی» از دسته‌ها و «فیلم‌های من» از
 * فیلم‌هایی که کاربر روی همین گوشی باز کرده است.
 */
data class CinemaState(
    val films: List<CinemaFilm> = emptyList(),
    val loading: Boolean = true,
    val tab: CinemaTab = CinemaTab.HOME,
    val query: String = "",
    val searchActive: Boolean = false,
    val category: String? = null,
    val watched: List<String> = emptyList()
) {
    /** فیلمی که بالای خانه، بزرگ و سینمایی نشان داده می‌شود. */
    val featured: CinemaFilm? get() = films.firstOrNull()

    /** بقیه‌ی فیلم‌ها در ردیف افقی. */
    val rest: List<CinemaFilm> get() = films.drop(1)

    /** فیلم‌های کوتاه: هر فیلمی که دسته‌اش «کوتاه» باشد. */
    val shorts: List<CinemaFilm> get() = films.filter { it.isShort }

    /** فیلم‌هایی که کاربر باز کرده، تازه‌ترین اول. */
    val mine: List<CinemaFilm> get() = watched.mapNotNull { id -> films.firstOrNull { it.id == id } }

    /** دسته‌ها با تعداد فیلم‌هایشان؛ پرترین دسته اول. */
    val categories: List<Pair<String, List<CinemaFilm>>>
        get() = films
            .filter { it.genre.isNotBlank() }
            .groupBy { it.genre.trim() }
            .map { (name, list) -> name to list }
            .sortedWith(
                compareByDescending<Pair<String, List<CinemaFilm>>> { it.second.size }
                    .thenBy { it.first }
            )

    /** فیلم‌های دسته‌ی بازشده. */
    val inCategory: List<CinemaFilm>
        get() = category?.let { name -> films.filter { it.genre.trim() == name } }.orEmpty()

    /** نتیجه‌ی جست‌وجو در همه‌ی فیلم‌ها، مستقل از تبی که باز است. */
    val results: List<CinemaFilm>
        get() {
            val text = query.trim()
            if (text.isEmpty()) return emptyList()
            return films.filter { film ->
                film.title.contains(text, ignoreCase = true) ||
                    film.genre.contains(text, ignoreCase = true) ||
                    film.year.contains(text, ignoreCase = true) ||
                    film.description.contains(text, ignoreCase = true)
            }
        }
}

/** بخش‌های صفحه که کاربر عوض می‌کند و لازم نیست در Firestore بمانند. */
private data class CinemaUi(
    val tab: CinemaTab = CinemaTab.HOME,
    val query: String = "",
    val searchActive: Boolean = false,
    val category: String? = null
)

/**
 * فیلم‌های سینما را زنده از Firestore می‌خواند؛ هر فیلمی که مدیر اضافه یا حذف کند
 * بدون بستن اپ روی گوشی می‌نشیند. اگر خواندن ممکن نباشد، صفحه خالی می‌ماند.
 */
class CinemaViewModel : ViewModel() {

    private val films = ServiceLocator.discoverRepository
        .observeFilms()
        .catch { emit(emptyList()) }

    private val ui = MutableStateFlow(CinemaUi())

    private val watched = MutableStateFlow(readWatched())

    val state: StateFlow<CinemaState> = combine(films, ui, watched) { list, uiState, watchedIds ->
        CinemaState(
            films = list,
            loading = false,
            tab = uiState.tab,
            query = uiState.query,
            searchActive = uiState.searchActive,
            category = uiState.category,
            watched = watchedIds
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CinemaState())

    /** رفتن به یک تب؛ جست‌وجو و دسته‌ی باز هم با آن بسته می‌شوند. */
    fun selectTab(tab: CinemaTab) {
        ui.update {
            it.copy(tab = tab, query = "", searchActive = false, category = null)
        }
    }

    fun selectCategory(name: String?) {
        ui.update { it.copy(category = name) }
    }

    fun openSearch() {
        ui.update { it.copy(searchActive = true) }
    }

    fun closeSearch() {
        ui.update { it.copy(searchActive = false, query = "") }
    }

    fun onQueryChange(text: String) {
        ui.update { it.copy(query = text) }
    }

    /**
     * فیلمی که کاربر باز کرد را برای «فیلم‌های من» نگه می‌دارد. روی همین گوشی
     * می‌ماند و آخرین فیلم همیشه اول فهرست است.
     */
    fun markWatched(filmId: String) {
        if (filmId.isBlank()) return
        val next = (listOf(filmId) + watched.value.filter { it != filmId }).take(MAX_WATCHED)
        watched.value = next
        runCatching { writeCinemaWatched(ServiceLocator.appContext, next) }
    }

    private fun readWatched(): List<String> =
        runCatching { readCinemaWatched(ServiceLocator.appContext) }.getOrDefault(emptyList())

    private companion object {
        /** بیشتر از این، فهرست «فیلم‌های من» بی‌فایده می‌شود. */
        const val MAX_WATCHED = 60
    }
}
