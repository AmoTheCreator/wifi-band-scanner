package com.amothecreator.wifibandscanner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.amothecreator.wifibandscanner.ui.theme.SignalExcellent
import com.amothecreator.wifibandscanner.ui.theme.SignalFair
import com.amothecreator.wifibandscanner.ui.theme.SignalGood
import com.amothecreator.wifibandscanner.ui.theme.SignalWeak
import com.amothecreator.wifibandscanner.wifi.ChannelRating

@Composable
fun ChannelRatingRow(rating: ChannelRating, modifier: Modifier = Modifier) {
    val accent = ratingColor(rating.stars)
    val starsText = buildString {
        repeat(rating.stars) { append('★') }
        repeat(5 - rating.stars) { append('☆') }
    }
    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        border = if (rating.isRecommended) BorderStroke(2.dp, SignalExcellent) else CardDefaults.outlinedCardBorder(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Ch ${rating.channel}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "${rating.frequencyMhz} MHz",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (rating.isRecommended) {
                    Spacer(Modifier.width(8.dp))
                    SmallPill("Best", SignalExcellent)
                }
                if (rating.isDfs) {
                    Spacer(Modifier.width(6.dp))
                    SmallPill("DFS", MaterialTheme.colorScheme.tertiary)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    starsText,
                    style = MaterialTheme.typography.titleMedium,
                    color = accent,
                )
            }

            // Congestion bar
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth((rating.congestionPercent / 100f).coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(accent, MaterialTheme.shapes.small),
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val overlapText = when (rating.overlappingCount) {
                    0 -> "Clear — no routers"
                    1 -> "1 router (${rating.coChannelCount} co-channel)"
                    else -> "${rating.overlappingCount} routers (${rating.coChannelCount} co-channel)"
                }
                Text(
                    overlapText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val peakText = rating.strongestInterfererDbm?.let { "Peak $it dBm" } ?: "0% load"
                Text(
                    "$peakText · ${rating.congestionPercent}%",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SmallPill(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = MaterialTheme.shapes.extraSmall,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

private fun ratingColor(stars: Int): Color = when {
    stars >= 5 -> SignalExcellent
    stars == 4 -> SignalGood
    stars == 3 -> SignalFair
    else -> SignalWeak
}
