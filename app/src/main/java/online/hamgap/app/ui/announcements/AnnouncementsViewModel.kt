package online.hamgap.app.ui.announcements

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import online.hamgap.app.ServiceLocator
import online.hamgap.app.data.Announcement
import online.hamgap.app.data.ListState

/**
 * وضعیت صفحه‌ی اطلاعیه‌ها.
 *
 * فهرست زنده خوانده می‌شود، پس اگر مدیر همان لحظه پیام عمومی تازه بفرستد، بدون
 * باز کردن دوباره‌ی صفحه بالای فهرست ظاهر می‌شود.
 */
class AnnouncementsViewModel : ViewModel() {

    private val _state = MutableStateFlow(ListState<Announcement>())
    val state: StateFlow<ListState<Announcement>> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            ServiceLocator.announcementRepository.observe().collect { _state.value = it }
        }
    }
}
