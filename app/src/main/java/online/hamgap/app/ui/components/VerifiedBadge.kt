package online.hamgap.app.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import online.hamgap.app.R

/** رنگ تیک آبی حساب‌های تأییدشده. */
val VerifiedBlue = Color(0xFF1D9BF0)

/**
 * تیک آبی کنار نام حساب تأییدشده.
 *
 * فقط اپ مدیریت می‌تواند این وضعیت را روی `users/{uid}.verified` بگذارد؛ خود کاربر
 * نمی‌تواند. قوانین Firestore همین را تضمین می‌کنند.
 */
@Composable
fun VerifiedBadge(size: Dp = 15.dp, modifier: Modifier = Modifier) {
    Icon(
        imageVector = Icons.Filled.Verified,
        contentDescription = stringResource(R.string.verified_account),
        tint = VerifiedBlue,
        modifier = modifier.size(size)
    )
}
