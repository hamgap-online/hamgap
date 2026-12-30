package online.hamgap.app.ui.cinema

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import online.hamgap.app.R
import online.hamgap.app.data.CinemaFilm
import online.hamgap.app.ui.chat.VideoPlayerScreen
import online.hamgap.app.ui.components.Avatar
import online.hamgap.app.ui.components.bottomBarSpace
import online.hamgap.app.util.fa

/**
 * صفحه‌ی سینما.
 *
 * بنری که در پنل مدیریت مقصدش «سینما» ست شده باشد، همین صفحه را باز می‌کند؛ نه
 * وب‌ویو، نه مرورگر. چیدمان، رنگ و اندازه‌ها همان تب کشف است: نوار بالا با
 * جست‌وجو در چپ و منو در راست، محتوای روشن با کارت‌های گرد، و نوار تب شناور پایین
 * که قرص کم‌رنگش زیر تب فعال می‌لغزد. تنها تفاوت، چهار تب خود سینماست: خانه،
 * کوتاه، دسته‌بندی و فیلم‌های من ([CinemaTab]).
 *
 * پخش داخل خود اپ است ([VideoPlayerScreen]) و فیلمی که باز شود در «فیلم‌های من»
 * می‌ماند.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CinemaScreen(
    onBack: () -> Unit,
    myName: String = "",
    myPhoto: String? = null,
    viewModel: CinemaViewModel = viewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    var playing by remember { mutableStateOf<CinemaFilm?>(null) }
    var detail by remember { mutableStateOf<CinemaFilm?>(null) }

    fun play(film: CinemaFilm) {
        detail = null
        if (film.videoUrl.isBlank()) return
        viewModel.markWatched(film.id)
        playing = film
    }

    // برگشت، اول جست‌وجو و دسته را می‌بندد، بعد به خانه‌ی سینما و در آخر به اپ.
    BackHandler {
        when {
            state.searchActive -> viewModel.closeSearch()
            state.category != null -> viewModel.selectCategory(null)
            state.tab != CinemaTab.HOME -> viewModel.selectTab(CinemaTab.HOME)
            else -> onBack()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface
            ) {
                CinemaDrawer(
                    name = myName,
                    photoUrl = myPhoto,
                    current = state.tab,
                    onTab = { tab ->
                        scope.launch { drawerState.close() }
                        viewModel.selectTab(tab)
                    },
                    onBack = {
                        scope.launch { drawerState.close() }
                        onBack()
                    }
                )
            }
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                CinemaTopBar(
                    title = stringResource(state.tab.label),
                    query = state.query,
                    searchActive = state.searchActive,
                    onQueryChange = viewModel::onQueryChange,
                    onOpenSearch = viewModel::openSearch,
                    onCloseSearch = viewModel::closeSearch,
                    onOpenMenu = { scope.launch { drawerState.open() } }
                )
            }
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                when {
                    state.loading -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp
                        )
                    }

                    state.searchActive -> CinemaSearchResults(
                        films = state.results,
                        onOpen = { detail = it },
                        onPlay = { play(it) }
                    )

                    state.tab == CinemaTab.HOME -> CinemaHomeTab(
                        state = state,
                        onOpen = { detail = it },
                        onPlay = { play(it) }
                    )

                    state.tab == CinemaTab.SHORTS -> CinemaShortTab(
                        films = state.shorts,
                        onOpen = { detail = it },
                        onPlay = { play(it) }
                    )

                    state.tab == CinemaTab.CATEGORIES -> CinemaCategoriesTab(
                        state = state,
                        onOpenCategory = viewModel::selectCategory,
                        onOpen = { detail = it },
                        onPlay = { play(it) }
                    )

                    else -> CinemaMineTab(
                        films = state.mine,
                        onOpen = { detail = it },
                        onPlay = { play(it) }
                    )
                }

                // نوار محوشدگی پایین صفحه، مثل تب کشف: لیست از زیر نوار شناور رد
                // می‌شود و لبه‌ی بریده دیده نمی‌شود.
                val background = MaterialTheme.colorScheme.background
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(bottomBarSpace() + 48.dp)
                        .drawBehind {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0f to Color.Transparent,
                                        0.45f to background.copy(alpha = 0.42f),
                                        0.75f to background.copy(alpha = 0.82f),
                                        1f to background.copy(alpha = 0.97f)
                                    )
                                )
                            )
                        }
                )

                CinemaTabBar(
                    current = state.tab,
                    onSelect = viewModel::selectTab,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }

    detail?.let { film ->
        ModalBottomSheet(
            onDismissRequest = { detail = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            CinemaDetails(film = film, onPlay = { play(film) })
        }
    }

    playing?.let { film ->
        if (film.videoUrl.isBlank()) {
            playing = null
        } else {
            VideoPlayerScreen(url = film.videoUrl, onDismiss = { playing = null })
        }
    }
}

/** حاشیه‌ی افقی محتوا؛ ردیف‌های افقی خودشان تمام‌عرض می‌مانند. */
private val ContentInset = 16.dp

/**
 * نوار بالا: جست‌وجو در سمت چپ، نام تب در وسط، منوی سه‌خط در سمت راست.
 *
 * چیدمان عمداً Ltr است تا «چپ» و «راست» دقیقاً همان باشد که در کشف هست، هرچند
 * کل اپ راست‌به‌چپ است.
 */
@Composable
private fun CinemaTopBar(
    title: String,
    query: String,
    searchActive: Boolean,
    onQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onOpenMenu: () -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp)
                .padding(top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (searchActive) {
                CinemaSearchField(
                    query = query,
                    onQueryChange = onQueryChange,
                    onClose = onCloseSearch,
                    modifier = Modifier.weight(1f)
                )
            } else {
                IconButton(onClick = onOpenSearch) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = stringResource(R.string.cinema_search_open),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onOpenMenu) {
                    Icon(
                        imageVector = Icons.Outlined.Menu,
                        contentDescription = stringResource(R.string.cinema_menu),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun CinemaSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
    }
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .heightIn(min = 52.dp)
            .focusRequester(focus),
        shape = RoundedCornerShape(16.dp),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium,
        placeholder = { Text(stringResource(R.string.cinema_search_hint)) },
        leadingIcon = {
            Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(20.dp))
        },
        trailingIcon = {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cinema_search_close),
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
    )
}

/** یک آیتم تمام‌عرض با حاشیه‌ی افقی استاندارد صفحه. */
private fun LazyListScope.insetItem(key: String, content: @Composable () -> Unit) {
    item(key = key) {
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = ContentInset)) {
            content()
        }
    }
}

/** چند ردیف پشت سر هم با همان حاشیه. */
private fun LazyListScope.insetFilms(
    films: List<CinemaFilm>,
    keyPrefix: String,
    onOpen: (CinemaFilm) -> Unit,
    onPlay: (CinemaFilm) -> Unit
) {
    items(items = films, key = { film -> "$keyPrefix-${film.id}" }) { film ->
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = ContentInset)) {
            FilmRowCard(film = film, onClick = { onOpen(film) }, onPlay = { onPlay(film) })
        }
    }
}

/** فهرست مشترک همه‌ی تب‌ها؛ فقط محتوایش فرق می‌کند. */
@Composable
private fun CinemaList(content: LazyListScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomBarSpace() + 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content
    )
}

/** تب خانه: فیلم شاخص بزرگ، بعد ردیف افقی بقیه‌ی فیلم‌ها. */
@Composable
private fun CinemaHomeTab(
    state: CinemaState,
    onOpen: (CinemaFilm) -> Unit,
    onPlay: (CinemaFilm) -> Unit
) {
    CinemaList {
        val featured = state.featured
        if (featured == null) {
            item(key = "empty") {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = ContentInset)) {
                    CinemaEmptyCard(
                        icon = Icons.Outlined.PlayCircleOutline,
                        title = stringResource(R.string.cinema_empty_title),
                        hint = stringResource(R.string.cinema_empty_hint)
                    )
                }
            }
        } else {
            item(key = "hero") {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = ContentInset)) {
                    HeroCard(
                        film = featured,
                        onClick = { onOpen(featured) },
                        onPlay = { onPlay(featured) }
                    )
                }
            }
            if (state.rest.isNotEmpty()) {
                insetItem(key = "films-title") {
                    SectionHeader(
                        title = stringResource(R.string.cinema_films),
                        subtitle = stringResource(R.string.cinema_film_count, state.films.size.fa())
                    )
                }
                item(key = "films-row") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = ContentInset)
                    ) {
                        items(items = state.rest, key = { film -> film.id }) { film ->
                            PosterCard(film = film, onClick = { onOpen(film) })
                        }
                    }
                }
            }
        }
    }
}

/** تب کوتاه: فیلم‌هایی که دسته‌شان «کوتاه» است. */
@Composable
private fun CinemaShortTab(
    films: List<CinemaFilm>,
    onOpen: (CinemaFilm) -> Unit,
    onPlay: (CinemaFilm) -> Unit
) {
    CinemaList {
        if (films.isEmpty()) {
            item(key = "empty") {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = ContentInset)) {
                    CinemaEmptyCard(
                        icon = Icons.Outlined.PlayCircleOutline,
                        title = stringResource(R.string.cinema_shorts_empty),
                        hint = stringResource(R.string.cinema_shorts_empty_hint)
                    )
                }
            }
        } else {
            insetItem(key = "title") {
                SectionHeader(
                    title = stringResource(R.string.cinema_shorts_title),
                    subtitle = stringResource(R.string.cinema_film_count, films.size.fa())
                )
            }
            insetFilms(films = films, keyPrefix = "short", onOpen = onOpen, onPlay = onPlay)
        }
    }
}

/** تب دسته‌بندی: فهرست دسته‌ها، و با انتخاب هر دسته، فیلم‌های همان دسته. */
@Composable
private fun CinemaCategoriesTab(
    state: CinemaState,
    onOpenCategory: (String?) -> Unit,
    onOpen: (CinemaFilm) -> Unit,
    onPlay: (CinemaFilm) -> Unit
) {
    CinemaList {
        val open = state.category
        if (open == null) {
            if (state.categories.isEmpty()) {
                item(key = "empty") {
                    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = ContentInset)) {
                        CinemaEmptyCard(
                            icon = Icons.Outlined.Category,
                            title = stringResource(R.string.cinema_categories_empty),
                            hint = stringResource(R.string.cinema_categories_empty_hint)
                        )
                    }
                }
            } else {
                insetItem(key = "title") {
                    SectionHeader(
                        title = stringResource(R.string.cinema_categories_title),
                        subtitle = stringResource(
                            R.string.cinema_category_count,
                            state.categories.size.fa()
                        )
                    )
                }
                items(items = state.categories, key = { pair -> "cat-${pair.first}" }) { pair ->
                    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = ContentInset)) {
                        CategoryCard(
                            name = pair.first,
                            count = pair.second.size,
                            onClick = { onOpenCategory(pair.first) }
                        )
                    }
                }
            }
        } else {
            insetItem(key = "open-title") {
                SectionHeader(
                    title = open,
                    subtitle = stringResource(R.string.cinema_film_count, state.inCategory.size.fa())
                )
            }
            insetItem(key = "all") {
                AllCategoriesChip(onClick = { onOpenCategory(null) })
            }
            if (state.inCategory.isEmpty()) {
                item(key = "empty-open") {
                    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = ContentInset)) {
                        CinemaEmptyCard(
                            icon = Icons.Outlined.Category,
                            title = stringResource(R.string.cinema_categories_empty),
                            hint = stringResource(R.string.cinema_categories_empty_hint)
                        )
                    }
                }
            } else {
                insetFilms(
                    films = state.inCategory,
                    keyPrefix = "cat-film",
                    onOpen = onOpen,
                    onPlay = onPlay
                )
            }
        }
    }
}

/** تب فیلم‌های من: فیلم‌هایی که کاربر باز کرده، تازه‌ترین اول. */
@Composable
private fun CinemaMineTab(
    films: List<CinemaFilm>,
    onOpen: (CinemaFilm) -> Unit,
    onPlay: (CinemaFilm) -> Unit
) {
    CinemaList {
        if (films.isEmpty()) {
            item(key = "empty") {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = ContentInset)) {
                    CinemaEmptyCard(
                        icon = Icons.Outlined.PlayCircleOutline,
                        title = stringResource(R.string.cinema_mine_empty),
                        hint = stringResource(R.string.cinema_mine_empty_hint)
                    )
                }
            }
        } else {
            insetItem(key = "title") {
                SectionHeader(
                    title = stringResource(R.string.cinema_mine_title),
                    subtitle = stringResource(R.string.cinema_film_count, films.size.fa())
                )
            }
            insetFilms(films = films, keyPrefix = "mine", onOpen = onOpen, onPlay = onPlay)
        }
    }
}

/** فهرست نتیجه‌های جست‌وجو؛ مستقل از تبی که باز است. */
@Composable
private fun CinemaSearchResults(
    films: List<CinemaFilm>,
    onOpen: (CinemaFilm) -> Unit,
    onPlay: (CinemaFilm) -> Unit
) {
    CinemaList {
        if (films.isEmpty()) {
            item(key = "empty") {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = ContentInset)) {
                    CinemaEmptyCard(
                        icon = Icons.Outlined.SearchOff,
                        title = stringResource(R.string.cinema_no_result),
                        hint = stringResource(R.string.cinema_no_result_hint)
                    )
                }
            }
        } else {
            insetItem(key = "title") {
                SectionHeader(
                    title = stringResource(R.string.cinema_results),
                    subtitle = stringResource(R.string.cinema_film_count, films.size.fa())
                )
            }
            insetFilms(films = films, keyPrefix = "search", onOpen = onOpen, onPlay = onPlay)
        }
    }
}

/** فیلم شاخص: پوستر بزرگ با محوشدگی پایین، مثل کارت بنر تب کشف. */
@Composable
private fun HeroCard(film: CinemaFilm, onClick: () -> Unit, onPlay: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick)
    ) {
        if (film.posterUrl.isNotBlank()) {
            AsyncImage(
                model = film.posterUrl,
                contentDescription = film.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.secondary
                            )
                        )
                    )
            )
        }
        // پرده‌ی تیره‌ی پایین کارت تا متن روی هر پوستری خوانا بماند.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)))
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = stringResource(R.string.cinema_hero_tag),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f)
            )
            Text(
                text = film.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (film.meta.isNotBlank()) {
                Text(
                    text = film.meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .clickable(onClick = onPlay)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFF10141D),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.cinema_play),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF10141D),
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = stringResource(R.string.cinema_details),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.18f))
                        .clickable(onClick = onClick)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}

/** پوستر عمودی در ردیف افقی خانه. */
@Composable
private fun PosterCard(film: CinemaFilm, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(124.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (film.posterUrl.isNotBlank()) {
                AsyncImage(
                    model = film.posterUrl,
                    contentDescription = film.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.PlayCircleOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = film.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (film.meta.isNotBlank()) {
            Text(
                text = film.meta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** یک فیلم در فهرست‌های عمودی: پوستر کوچک، عنوان، توضیح و دکمه‌ی پخش. */
@Composable
private fun FilmRowCard(film: CinemaFilm, onClick: () -> Unit, onPlay: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(76.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (film.posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = film.posterUrl,
                        contentDescription = film.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.PlayCircleOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = film.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (film.meta.isNotBlank()) {
                    Text(
                        text = film.meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (film.description.isNotBlank()) {
                    Text(
                        text = film.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onPlay) {
                Icon(
                    imageVector = Icons.Outlined.PlayCircleOutline,
                    contentDescription = stringResource(R.string.cinema_play),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

/** یک دسته: آیکن، نام دسته و تعداد فیلم‌هایش. */
@Composable
private fun CategoryCard(name: String, count: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Category,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.cinema_film_count, count.fa()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                imageVector = Icons.Outlined.ChevronLeft,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** میان‌بُر برگشتن از یک دسته به فهرست همه‌ی دسته‌ها. */
@Composable
private fun AllCategoriesChip(onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.ChevronLeft,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(R.string.cinema_all_categories),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String? = null) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** کارت خالی؛ هر تب پیام خودش را دارد. */
@Composable
private fun CinemaEmptyCard(icon: ImageVector, title: String, hint: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 28.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** برگه‌ی جزئیات فیلم: پوستر کوچک، توضیح و دکمه‌ی پخش. */
@Composable
private fun CinemaDetails(film: CinemaFilm, onPlay: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(142.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (film.posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = film.posterUrl,
                        contentDescription = film.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.PlayCircleOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = film.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (film.meta.isNotBlank()) {
                    Text(
                        text = film.meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(onClick = onPlay)
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.cinema_play),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        if (film.description.isNotBlank()) {
            Text(
                text = film.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (film.videoUrl.isBlank()) {
            Text(
                text = stringResource(R.string.cinema_no_link),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/** منوی کناری سینما: بخش‌های سینما و راه برگشت به اپ. */
@Composable
private fun CinemaDrawer(
    name: String,
    photoUrl: String?,
    current: CinemaTab,
    onTab: (CinemaTab) -> Unit,
    onBack: () -> Unit
) {
    val displayName = name.ifBlank { stringResource(R.string.unknown_user) }
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(vertical = 20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Avatar(name = displayName, size = 52.dp, photoUrl = photoUrl)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.cinema_hero_tag),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(6.dp))
        CinemaTab.entries.forEach { tab ->
            DrawerRow(
                icon = tab.icon,
                label = stringResource(tab.label),
                selected = tab == current,
                onClick = { onTab(tab) }
            )
        }
        Spacer(Modifier.weight(1f))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(6.dp))
        DrawerRow(
            icon = Icons.AutoMirrored.Filled.ArrowForward,
            label = stringResource(R.string.cinema_back_to_app),
            selected = false,
            onClick = onBack
        )
    }
}

@Composable
private fun DrawerRow(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface
        )
    }
}
