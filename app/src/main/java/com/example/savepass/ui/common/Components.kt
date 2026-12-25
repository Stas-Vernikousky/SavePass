package com.example.savepass.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.savepass.R
import com.example.savepass.domain.security.PasswordGenerator
import com.example.savepass.domain.security.PasswordStrength
import com.example.savepass.ui.theme.AvatarPalette
import com.example.savepass.ui.theme.StrengthFair
import com.example.savepass.ui.theme.StrengthGood
import com.example.savepass.ui.theme.StrengthStrong
import com.example.savepass.ui.theme.StrengthWeak
import kotlin.math.abs
import kotlin.math.roundToInt
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Colored circle with the first letter of the service name — the "logo". */
@Composable
fun LetterAvatar(
    title: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    val letter = title.trim().firstOrNull()?.uppercase() ?: "?"
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(avatarColorFor(title)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

fun avatarColorFor(title: String): Color =
    AvatarPalette[abs(title.hashCode()) % AvatarPalette.size]

/**
 * Service icon: the stored favicon when available, the letter avatar
 * as a fallback (missing file / never fetched).
 */
@Composable
fun VaultIcon(
    title: String,
    iconPath: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    if (iconPath != null) {
        val bitmap by produceState<android.graphics.Bitmap?>(
            initialValue = null,
            key1 = iconPath,
        ) { value =
            withContext(Dispatchers.IO) {
                val file = File(iconPath)
                if (file.exists()) BitmapFactory.decodeFile(iconPath) else null
            }
        }
        val decoded = bitmap
        if (decoded != null) {
            Image(
                bitmap = decoded.asImageBitmap(),
                contentDescription = null,
                modifier = modifier
                    .size(size)
                    .clip(RoundedCornerShape(12.dp)),
            )
            return
        }
    }
    LetterAvatar(title, modifier, size)
}

/**
 * Strength bar + label, concept-style: «Надёжный · 96 бит».
 * Bar color stays semantic (red → emerald) so weak passwords are obvious.
 */
@Composable
fun PasswordStrengthIndicator(
    password: String,
    modifier: Modifier = Modifier,
    showBits: Boolean = true,
) {
    val strength = PasswordGenerator.strengthOf(password)
    val bits = remember(password) { PasswordGenerator.entropyBits(password).roundToInt() }
    val fraction = when (strength) {
        PasswordStrength.WEAK -> 0.2f
        PasswordStrength.FAIR -> 0.4f
        PasswordStrength.GOOD -> 0.6f
        PasswordStrength.STRONG -> 0.8f
        PasswordStrength.EXCELLENT -> 1.0f
    }
    val barColor = when (strength) {
        PasswordStrength.WEAK -> StrengthWeak
        PasswordStrength.FAIR -> StrengthFair
        PasswordStrength.GOOD -> StrengthGood
        PasswordStrength.STRONG, PasswordStrength.EXCELLENT -> StrengthStrong
    }
    val label = when (strength) {
        PasswordStrength.WEAK -> R.string.gen_strength_weak
        PasswordStrength.FAIR -> R.string.gen_strength_fair
        PasswordStrength.GOOD -> R.string.gen_strength_good
        PasswordStrength.STRONG -> R.string.gen_strength_strong
        PasswordStrength.EXCELLENT -> R.string.gen_strength_excellent
    }
    Column(modifier = modifier) {
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        Text(
            text = if (showBits) {
                stringResource(R.string.detail_strength_bits, stringResource(label), bits)
            } else {
                stringResource(label)
            },
            style = MaterialTheme.typography.labelSmall,
            color = barColor,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Friendly empty state for the home list. */
@Composable
fun EmptyState(title: String, text: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
