package com.travelgo.app.feature.map.ui

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.theme.FavoriteYellow
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.formatDistance

@Composable
internal fun FocusedStopCollapsedBar(
    stop: Stop,
    distanceMeters: Double?,
    routeCount: Int,
    isOffline: Boolean,
    isSaved: Boolean,
    onExpand: () -> Unit,
    onToggleSavedStop: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val summaryParts = buildList {
        if (distanceMeters != null) {
            add("Cách bạn ${formatDistance(distanceMeters)}")
        } else if (stop.address.isNotBlank()) {
            add(stop.address)
        }
        if (routeCount > 0) {
            add("$routeCount tuyến")
        }
    }
    val summaryText = summaryParts.joinToString(" · ").ifBlank { "Trạm xe buýt" }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onExpand)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            .testTag("map-stop-collapsed-bar"),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.DirectionsBus,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = stop.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(
                        iterations = 3,
                        initialDelayMillis = 1200,
                        repeatDelayMillis = 1500
                    )
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isOffline) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Text(
                            text = "Offline",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = Spacing.xs, vertical = 2.dp)
                        )
                    }
                }
            }
        }
        if (onToggleSavedStop != null) {
            IconButton(
                onClick = onToggleSavedStop,
                modifier = Modifier
                    .size(Spacing.minTouchTarget)
                    .testTag("map-stop-collapsed-bookmark")
            ) {
                Icon(
                    imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (isSaved) "Bỏ lưu ${stop.name}" else "Lưu ${stop.name}",
                    tint = if (isSaved) {
                        FavoriteYellow
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Icon(
            imageVector = Icons.Default.KeyboardArrowUp,
            contentDescription = "Mở rộng thẻ trạm đang chọn",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}
