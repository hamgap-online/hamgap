package online.hamgap.app.ui.discover

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import online.hamgap.app.R
import online.hamgap.app.data.DiscoverBanner
import online.hamgap.app.data.DiscoverItem
import online.hamgap.app.ui.components.Avatar
import online.hamgap.app.ui.nav.Routes
import online.hamgap.app.util.fa

/**
 * تب کشف: کارت تبلیغاتی، مینی‌اپلیکیشن‌های دسته‌بندی‌شده و بخش «محبوب‌ترین‌ها».
 *
 * محتوا از پنل مدیریت هم‌گپ می‌آید (بنرها و آیتم‌های Firestore)؛ تا وقتی چیزی آن‌جا
 * ساخته نشده، فهرست پیش‌فرض خود اپ نشان داده می‌شود. هر کارت یا آیکن یا به یک بخش
 * داخلی اپ می‌رود یا لینک بیرونی را در مرورگر باز می‌کند.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    myName: String = "",
    myPhoto: String? = null,
    onOpenRoute: (String) -> Unit = {},
    viewModel: DiscoverViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbar = remember { SnackbarHostState() }
    val cannotOpen = stringResource(R.string.discover_cannot_open)

    fun openTarget(target: String, external: Boolean) {
        val clean = target.trim()
        if (clean.isEmpty()) return
        val route = DiscoverTargets.routeOf(clean)
        if (!external && route != null) {
            onOpenRoute(route)
            return
        }
        if (openLink(context, clean)) return
        if (route != null) {
            onOpenRoute(route)
            return
        }
        scope.launch { snackbar.showSnackbar(cannotOpen) }
    }

    fun openMenu() {
        scope.launch { drawerState.open() }
    }

    fun goFromMenu(route: String) {
        scope.launch { drawerState.close() }
        onOpenRoute(route)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface
            ) {
                DiscoverDrawer(
                    name = myName,
                    photoUrl = myPhoto,
                    onNavigate = ::goFromMenu
                )
            }
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                DiscoverTopBar(
                    query = state.query,
                    searchActive = state.searchActive,
                    onQueryChange = viewModel::onQueryChange,
                    onOpenSearch = viewModel::openSearch,
                    onCloseSearch = viewModel::closeSearch,
                    onOpenMenu = ::openMenu
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (state.searchActive) {
                    searchSection(
                        state = state,
                        onOpen = { item -> openTarget(item.target, item.isExternal) }
                    )
                } else {
                    contentSections(
                        state = state,
                        onOpenBanner = { banner -> openTarget(banner.link, external = false) },
                        onOpenItem = { item -> openTarget(item.target, item.isExternal) },
                        onInvite = { onOpenRoute(Routes.INVITE) }
                    )
                }
            }
        }
    }
}

/** بنر، دسته‌ها و محبوب‌ترین‌ها؛ حالت عادی صفحه. */
private fun androidx.compose.foundation.lazy.LazyListScope.contentSections(
    state: DiscoverUiState,
    onOpenBanner: (DiscoverBanner) -> Unit,
    onOpenItem: (DiscoverItem) -> Unit,
    onInvite: () -> Unit
) {
    item(key = "banner") {
        if (state.banners.isNotEmpty()) {
            BannerPager(banners = state.banners, onOpen = onOpenBanner)
        } else {
            DiscoverHeroCard(onClick = onInvite)
        }
    }

    if (state.groups.isNotEmpty()) {
        item(key = "mini-title") {
            SectionHeader(
                title = stringResource(R.string.discover_miniapps),
                subtitle = stringResource(R.string.discover_miniapps_hint)
            )
        }
        state.groups.forEach { group ->
            if (state.hasCategories && group.category.isNotBlank()) {
                item(key = "cat-${group.category}") {
                    CategoryLabel(text = group.category)
                }
            }
            items(items = group.items.chunked(4), key = { row -> "row-${row.firstOrNull()?.id}" }) { row ->
                MiniAppRow(row = row, onOpen = onOpenItem)
            }
        }
    }

    if (state.popular.isNotEmpty()) {
        item(key = "popular-title") {
            SectionHeader(
                title = stringResource(R.string.discover_popular),
                subtitle = stringResource(R.string.discover_popular_hint)
            )
        }
        items(items = state.popular.chunked(2), key = { row -> "pop-${row.firstOrNull()?.id}" }) { row ->
            PopularRow(row = row, onOpen = onOpenItem)
        }
    }
}

/** فهرست تخت نتایج جست‌وجو. */
private fun androidx.compose.foundation.lazy.LazyListScope.searchSection(
    state: DiscoverUiState,
    onOpen: (DiscoverItem) -> Unit
) {
    item(key = "search-title") {
        SectionHeader(
            title = stringResource(R.string.discover_results),
            subtitle = if (state.results.isEmpty()) null else {
                stringResource(R.string.discover_results_count, state.results.size.fa())
            }
        )
    }
    if (state.results.isEmpty()) {
        item(key = "search-empty") { SearchEmptyCard() }
    } else {
        items(items = state.results) { item ->
            SearchResultRow(item = item, onOpen = onOpen)
        }
    }
}

/**
 * نوار بالا: جست‌وجو در سمت چپ، منوی سه‌خط در سمت راست.
 *
 * چیدمان عمداً Ltr است تا «چپ» و «راست» دقیقاً همان باشد که در طرح خواسته شده،
 * هرچند کل اپ راست‌به‌چپ است.
 */
@Composable
private fun DiscoverTopBar(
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
                DiscoverSearchField(
                    query = query,
                    onQueryChange = onQueryChange,
                    onClose = onCloseSearch,
                    modifier = Modifier.weight(1f)
                )
            } else {
                IconButton(onClick = onOpenSearch) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = stringResource(R.string.discover_search_open),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.discover),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onOpenMenu) {
                    Icon(
                        imageVector = Icons.Outlined.Menu,
                        contentDescription = stringResource(R.string.discover_menu),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverSearchField(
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
        placeholder = { Text(stringResource(R.string.discover_search_hint)) },
        leadingIcon = {
            Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(20.dp))
        },
        trailingIcon = {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.discover_search_close),
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
    )
}

/** کارت تبلیغاتی: تصویر پنل مدیریت، لینک اختصاصی و نقطه‌های صفحه‌بندی. */
@Composable
private fun BannerPager(
    banners: List<DiscoverBanner>,
    onOpen: (DiscoverBanner) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { banners.size })

    LaunchedEffect(banners.size) {
        if (banners.size < 2) return@LaunchedEffect
        while (true) {
            delay(BANNER_INTERVAL_MS)
            if (!pagerState.isScrollInProgress) {
                val next = (pagerState.currentPage + 1) % banners.size
                pagerState.animateScrollToPage(next)
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 10.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            BannerCard(banner = banners[page], onClick = { onOpen(banners[page]) })
        }
        if (banners.size > 1) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                banners.indices.forEach { index ->
                    val active = index == pagerState.currentPage
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(6.dp)
                            .width(if (active) 18.dp else 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun BannerCard(banner: DiscoverBanner, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(172.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick)
    ) {
        if (banner.imageUrl.isNotBlank()) {
            AsyncImage(
                model = banner.imageUrl,
                contentDescription = banner.title.ifBlank { null },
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
        // پرده‌ی تیره‌ی پایین کارت تا متن روی هر تصویری خوانا بماند.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xE6000000))
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            if (banner.title.isNotBlank()) {
                Text(
                    text = banner.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (banner.subtitle.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = banner.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** کارت خوش‌آمد؛ وقتی مدیر هنوز بنری نساخته، جای بنر را پر می‌کند. */
@Composable
private fun DiscoverHeroCard(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(172.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.secondary
                    )
                )
            )
            .clickable(onClick = onClick)
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.discover_hero_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = stringResource(R.string.discover_hero_body),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.9f)
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White
            ) {
                Text(
                    text = stringResource(R.string.discover_hero_action),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                )
            }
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

@Composable
private fun CategoryLabel(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun MiniAppRow(items: List<DiscoverItem>, onOpen: (DiscoverItem) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { item ->
            MiniAppTile(
                item = item,
                modifier = Modifier.weight(1f),
                onClick = { onOpen(item) }
            )
        }
        repeat((COLUMNS - items.size).coerceAtLeast(0)) {
            Spacer(Modifier.weight(1f))
        }
    }
}

/** یک مینی‌اپ: کاشی مربعی با گوشه‌های گرد، آیکن و نام. */
@Composable
private fun MiniAppTile(item: DiscoverItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tint = discoverColor(item.colorHex, MaterialTheme.colorScheme.primary)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(19.dp))
                .background(tint.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            if (item.iconUrl.isNotBlank()) {
                AsyncImage(
                    model = item.iconUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = discoverIcon(item.iconKey),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = item.name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PopularRow(items: List<DiscoverItem>, onOpen: (DiscoverItem) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.forEach { item ->
            PopularCard(
                item = item,
                modifier = Modifier.weight(1f),
                onClick = { onOpen(item) }
            )
        }
        repeat((POPULAR_COLUMNS - items.size).coerceAtLeast(0)) {
            Spacer(Modifier.weight(1f))
        }
    }
}

/** کارت «محبوب‌ترین‌ها»: آیکن، عنوان، توضیح کوتاه و ورود به همان بخش. */
@Composable
private fun PopularCard(item: DiscoverItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tint = discoverColor(item.colorHex, MaterialTheme.colorScheme.primary)
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(tint.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                if (item.iconUrl.isNotBlank()) {
                    AsyncImage(
                        model = item.iconUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = discoverIcon(item.iconKey),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.description.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SearchResultRow(item: DiscoverItem, onOpen: (DiscoverItem) -> Unit) {
    val tint = discoverColor(item.colorHex, MaterialTheme.colorScheme.primary)
    val hint = item.category.ifBlank {
        if (item.isPopular) stringResource(R.string.discover_popular) else stringResource(R.string.discover_miniapps)
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onOpen(item) },
        shape = RoundedCornerShape(18.dp),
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
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(tint.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                if (item.iconUrl.isNotBlank()) {
                    AsyncImage(
                        model = item.iconUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = discoverIcon(item.iconKey),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.description.ifBlank { hint },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SearchEmptyCard() {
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
                imageVector = Icons.Outlined.SearchOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.discover_no_result),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.discover_no_result_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** منوی کناری: حساب کاربر و میان‌بُرهای بخش‌های اصلی اپ. */
@Composable
private fun DiscoverDrawer(name: String, photoUrl: String?, onNavigate: (String) -> Unit) {
    val displayName = name.ifBlank { stringResource(R.string.unknown_user) }
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.discover_menu_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(6.dp))
        DrawerRow(Icons.Outlined.Person, stringResource(R.string.profile)) {
            onNavigate(Routes.PROFILE)
        }
        DrawerRow(Icons.Outlined.People, stringResource(R.string.contacts)) {
            onNavigate(Routes.CONTACTS)
        }
        DrawerRow(Icons.Outlined.PersonAdd, stringResource(R.string.invite_friends)) {
            onNavigate(Routes.INVITE)
        }
        DrawerRow(Icons.Outlined.Settings, stringResource(R.string.settings)) {
            onNavigate(Routes.SETTINGS)
        }
    }
}

@Composable
private fun DrawerRow(icon: ImageVector, label: String, onClick: () -> Unit) {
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
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * باز کردن یک لینک بیرونی. آدرس بدون پروتکل با https باز می‌شود؛ اگر هیچ اپی
 * نتواند بازش کند `false` برمی‌گردد تا صفحه پیام مناسب نشان دهد.
 */
private fun openLink(context: Context, raw: String): Boolean {
    val link = raw.trim()
    if (link.isEmpty()) return false
    val normalized = when {
        link.startsWith("http://") || link.startsWith("https://") -> link
        link.startsWith("tg://") || link.startsWith("mailto:") || link.startsWith("tel:") -> link
        else -> "https://$link"
    }
    return runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized)))
    }.isSuccess
}

/** چند مینی‌اپ در هر ردیف. */
private const val COLUMNS = 4

/** چند کارت محبوب در هر ردیف. */
private const val POPULAR_COLUMNS = 2

/** فاصله‌ی خودکار رفتن بنر به بعدی. */
private const val BANNER_INTERVAL_MS = 5_000L
