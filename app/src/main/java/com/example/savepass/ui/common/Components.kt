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
import kotlin.math.abs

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

/** Strength bar + label for the generator and the editor. */
@Composable
fun PasswordStrengthIndicator(
    password: String,
    modifier: Modifier = Modifier,
) {
    val strength = PasswordGenerator.strengthOf(password)
    val fraction = when (strength) {
        PasswordStrength.WEAK -> 0.2f
        PasswordStrength.FAIR -> 0.4f
        PasswordStrength.GOOD -> 0.6f
        PasswordStrength.STRONG -> 0.8f
        PasswordStrength.EXCELLENT -> 1.0f
    }
    val color = when (strength) {
        PasswordStrength.WEAK -> MaterialTheme.colorScheme.error
        PasswordStrength.FAIR -> Color(0xFFE6A700)
        PasswordStrength.GOOD -> Color(0xFF9AA50A)
        PasswordStrength.STRONG, PasswordStrength.EXCELLENT -> Color(0xFF3B8A3E)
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
            color = color,
        )
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(top = 2.dp),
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
