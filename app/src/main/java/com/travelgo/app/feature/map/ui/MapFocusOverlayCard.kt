package com.travelgo.app.feature.map.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.map.MapFocusLayer
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.designsystem.map.MapLineRole
import com.travelgo.app.core.designsystem.theme.RouteOutboundBlue
import com.travelgo.app.core.designsystem.theme.RouteReturnYellow
import com.travelgo.app.core.designsystem.theme.Spacing

@Composable
internal fun MapFocusOverlayCard(
    overlay: MapFocusOverlay,
    onSelectLayer: (Int) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            .testTag("map-focus-overlay-card"),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                        imageVector = Icons.Outlined.Route,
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
                    text = overlay.title,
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
                if (overlay.subtitle.isNotBlank()) {
                    Text(
                        text = overlay.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                }
            }
            Surface(
                onClick = onClose,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(Spacing.minTouchTarget)
                    .testTag("map-clear-focus-overlay")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Đóng xem lộ trình trên bản đồ",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (overlay.layers.size > 1) {
            FocusOverlayLayerSelector(
                layers = overlay.layers,
                activeLayerIndex = overlay.activeLayerIndex,
                onSelectLayer = onSelectLayer
            )
        }
    }
}

@Composable
private fun FocusOverlayLayerSelector(
    layers: List<MapFocusLayer>,
    activeLayerIndex: Int,
    onSelectLayer: (Int) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("map-focus-layer-selector"),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.xxs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            layers.forEachIndexed { index, layer ->
                val isSelected = activeLayerIndex == index
                Surface(
                    onClick = { onSelectLayer(index) },
                    shape = CircleShape,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Spacing.minTouchTarget)
                        .semantics(mergeDescendants = true) {
                            this.selected = isSelected
                        }
                        .testTag("map-focus-layer-$index")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.xxs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LayerDirectionIndicator(
                            role = layer.indicatorRole,
                            isSelected = isSelected
                        )
                        Text(
                            text = layer.label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LayerDirectionIndicator(
    role: MapLineRole?,
    isSelected: Boolean
) {
    val dotBorderColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    when (role) {
        MapLineRole.Outbound -> {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .background(RouteOutboundBlue, CircleShape)
                    .border(1.dp, dotBorderColor, CircleShape)
            )
        }
        MapLineRole.Return -> {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .background(RouteReturnYellow, CircleShape)
                    .border(1.dp, dotBorderColor, CircleShape)
            )
        }
        null -> {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(RouteOutboundBlue, CircleShape)
                        .border(1.dp, dotBorderColor, CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(RouteReturnYellow, CircleShape)
                        .border(1.dp, dotBorderColor, CircleShape)
                )
            }
        }
        else -> Unit
    }
}
