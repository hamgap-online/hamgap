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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import online.hamgap.app.data.CinemaFilm
import online.hamgap.app.ui.chat.VideoPlayerScreen

/**
 * صفحه‌ی سینما.
 *
 * بنری که در پنل مدیریت مقصدش «سینما» ست شده باشد، همین صفحه را باز می‌کند؛ نه
 * وب‌ویو، نه مرورگر. تم عمداً تیره و سینمایی است (مستقل از تم روشن/تاریک اپ) تا
 * پوسترها بدرخشند: یک فیلم شاخص بالای صفحه، ردیف افقی بقیه و یک برگه‌ی جزئیات با
 * دکمه‌ی پخش. پخش هم داخل خود اپ است ([VideoPlayerScreen]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CinemaScreen(onBack: () -> Unit) {
    val viewModel: CinemaViewModel = viewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()

    var playing by remember { mutableStateOf<CinemaFilm?>(null) }
    var detail by remember { mutableStateOf<CinemaFilm?>(null) }

    BackHandler { onBack() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF08080D), Color(0xFF141021), Color(0xFF08080D))
                )
            )
    ) {
        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
            }

            state.films.isEmpty() -> EmptyCinema()

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                state.featured?.let { film ->
                    item(key = "hero") {
                        Hero(film = film, onPlay = { playing = film }, onDetails = { detail = film })
                    }
                }
                if (state.rest.isNotEmpty()) {
                    item(key = "row") {
                        FilmRow(
                            films = state.rest,
                            onOpen = { detail = it },
                            onPlay = { playing = it }
                        )
                    }
                }
            }
        }

        // دکمه‌ی برگشت روی خود تصویر می‌نشیند تا هدر جداگانه، حس سینما را نگیرد.
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .statusBarsPadding()
                .padding(8.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "بازگشت",
                tint = Color.White
            )
        }
    }

    detail?.let { film ->
        ModalBottomSheet(
            onDismissRequest = { detail = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF15121F),
            contentColor = Color.White
        ) {
            FilmDetails(
                film = film,
                onPlay = {
                    detail = null
                    if (film.videoUrl.isNotBlank()) playing = film
                }
            )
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

/** فیلم شاخص: پوستر بزرگ با محوشدگی پایین و دکمه‌های پخش و جزئیات. */
@Composable
private fun Hero(film: CinemaFilm, onPlay: () -> Unit, onDetails: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(430.dp)
            .clickable(onClick = onDetails)
    ) {
        if (film.posterUrl.isNotBlank()) {
            AsyncImage(
                model = film.posterUrl,
                contentDescription = film.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to Color(0xFF08080D).copy(alpha = 0.35f),
                        1f to Color(0xFF08080D)
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "سینمای هم‌گپ",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFE7C873),
                fontWeight = FontWeight.Bold
            )
            Text(
                text = film.title,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (film.meta.isNotBlank()) {
                Text(
                    text = film.meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .clickable(onClick = onPlay)
                        .padding(horizontal = 22.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFF08080D),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "پخش",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF08080D),
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "جزئیات",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(onClick = onDetails)
                        .padding(horizontal = 18.dp, vertical = 11.dp)
                )
            }
        }
    }
}

/** ردیف افقی پوسترها. */
@Composable
private fun FilmRow(films: List<CinemaFilm>, onOpen: (CinemaFilm) -> Unit, onPlay: (CinemaFilm) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "فیلم‌ها",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items = films, key = { it.id }) { film ->
                Column(
                    modifier = Modifier
                        .width(132.dp)
                        .clickable { onOpen(film) },
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(196.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                    ) {
                        if (film.posterUrl.isNotBlank()) {
                            AsyncImage(
                                model = film.posterUrl,
                                contentDescription = film.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .clickable { onPlay(film) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "پخش ${film.title}",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = film.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (film.meta.isNotBlank()) {
                        Text(
                            text = film.meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/** برگه‌ی جزئیات فیلم: پوستر کوچک، توضیح و دکمه‌ی پخش. */
@Composable
private fun FilmDetails(film: CinemaFilm, onPlay: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(142.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.08f))
            ) {
                if (film.posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = film.posterUrl,
                        contentDescription = film.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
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
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                if (film.meta.isNotBlank()) {
                    Text(
                        text = film.meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .clickable(onClick = onPlay)
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFF08080D),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "پخش",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF08080D),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        if (film.description.isNotBlank()) {
            Text(
                text = film.description,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f)
            )
        }
        if (film.videoUrl.isBlank()) {
            Text(
                text = "لینک پخش این فیلم هنوز ثبت نشده است.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFE7C873)
            )
        }
    }
}

@Composable
private fun EmptyCinema() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 40.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.size(46.dp)
            )
            Text(
                text = "سینما هنوز خالی است",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "فیلم‌ها از پنل مدیریت اضافه می‌شوند و همین‌جا نمایش داده می‌شوند.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.65f)
            )
        }
    }
}
