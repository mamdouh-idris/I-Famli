package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.AvatarColor
import com.example.ui.theme.AvatarAmber
import com.example.ui.theme.AvatarCoral
import com.example.ui.theme.AvatarIndigo
import com.example.ui.theme.AvatarTeal

fun AvatarColor.toComposeColor(): Color = when (this) {
    AvatarColor.TEAL -> AvatarTeal
    AvatarColor.AMBER -> AvatarAmber
    AvatarColor.CORAL -> AvatarCoral
    AvatarColor.INDIGO -> AvatarIndigo
}

@Composable
fun ChildAvatar(
    name: String,
    color: AvatarColor,
    size: Dp = 48.dp,
    online: Boolean = false,
) {
    Box(modifier = Modifier.size(size)) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(color.toComposeColor()),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.trim().firstOrNull()?.toString() ?: "؟",
                style = if (size >= 52.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
        if (online) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .align(Alignment.BottomStart)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF16A34A)),
            )
        }
    }
}

@Composable
fun TelemetryPill(
    icon: ImageVector,
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

fun formatMinutesArabic(totalMinutes: Long): String {
    val safe = totalMinutes.coerceAtLeast(0L)
    val hours = safe / 60
    val mins = safe % 60
    return when {
        hours == 0L -> "$mins د"
        mins == 0L -> "$hours س"
        else -> "$hours س $mins د"
    }
}
