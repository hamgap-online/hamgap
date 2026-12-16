package online.hamgap.app.ui.cinema

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.CinemaFilm

/** چه چیزی در صفحه‌ی سینما دیده می‌شود. */
data class CinemaState(
    val films: List<CinemaFilm> = emptyList(),
    val loading: Boolean = true
) {
    /** فیلمی که بالای صفحه، بزرگ و سینمایی نشان داده می‌شود. */
    val featured: CinemaFilm? get() = films.firstOrNull()

    /** بقیه‌ی فیلم‌ها در ردیف افقی. */
    val rest: List<CinemaFilm> get() = films.drop(1)
}

/**
 * فیلم‌های سینما را زنده از Firestore می‌خواند؛ هر فیلمی که مدیر اضافه یا حذف کند
 * بدون بستن اپ روی گوشی می‌نشیند. اگر خواندن ممکن نباشد، صفحه خالی می‌ماند.
 */
class CinemaViewModel : ViewModel() {

    val state: StateFlow<CinemaState> = ServiceLocator.discoverRepository
        .observeFilms()
        .map { CinemaState(films = it, loading = false) }
        .catch { emit(CinemaState(films = emptyList(), loading = false)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CinemaState())
}
