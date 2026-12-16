package online.hamgap.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest

private val palette = listOf(
    Color(0xFF0F766E), Color(0xFF2563EB), Color(0xFF7C3AED), Color(0xFFDB2777),
    Color(0xFFEA580C), Color(0xFF4D7C0F), Color(0xFF0891B2), Color(0xFFB45309)
)

/** Round avatar: the photo when there is one, otherwise the first letter on a stable color. */
@Composable
fun Avatar(
    name: String,
    size: Dp = 46.dp,
    photoUrl: String? = null,
    online: Boolean = false,
    modifier: Modifier = Modifier
) {
    val initial = remember(name) {
        name.trim().firstOrNull()?.toString()?.uppercase() ?: "؟"
    }
    val color = remember(name) { palette[(name.hashCode() and 0x7fffffff) % palette.size] }
    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(color),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initial,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.42f).sp
            )
            if (!photoUrl.isNullOrBlank()) {
                val context = LocalContext.current
                val request = remember(photoUrl) {
                    ImageRequest.Builder(context).data(photoUrl).crossfade(true).build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(size).clip(CircleShape)
                )
            }
        }
        if (online) {
            val dot = size * 0.26f
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(dot)
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                    .background(Color(0xFF22C55E), CircleShape)
            )
        }
    }
}
