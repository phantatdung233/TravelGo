package com.travelgo.app.feature.journey.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppSubHeader
import com.travelgo.app.core.designsystem.components.RouteBadgePill
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.designsystem.map.MapLineRole
import com.travelgo.app.core.designsystem.map.MapMarker
import com.travelgo.app.core.designsystem.map.MapMarkerRole
import com.travelgo.app.core.designsystem.map.MapMode
import com.travelgo.app.core.designsystem.map.MapPolyline
import com.travelgo.app.core.designsystem.map.TravelGoMap
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.formatFare
import com.travelgo.app.feature.journey.domain.OverlayLineKind
import com.travelgo.app.feature.journey.domain.OverlayMarkerKind
import com.travelgo.app.feature.journey.domain.PlanOverlay
import com.travelgo.app.feature.journey.domain.PlanTimeline
import com.travelgo.app.feature.journey.domain.TimelineStep
import kotlin.math.roundToInt

fun PlanOverlay.toMapFocusOverlay(timeline: PlanTimeline): MapFocusOverlay {
    val mapPolylines = polylines.map { line ->
        when (line.kind) {
            OverlayLineKind.WALK -> MapPolyline(
                points = line.points,
                role = MapLineRole.Walking,
                dashed = true
            )
            OverlayLineKind.BUS_SOLID -> MapPolyline(
                points = line.points,
                role = MapLineRole.Primary,
                dashed = false
            )
        }
    }
    val mapMarkers = markers.map { marker ->
        MapMarker(
            point = marker.point,
            role = when (marker.kind) {
                OverlayMarkerKind.INTERMEDIATE -> MapMarkerRole.Intermediate
                OverlayMarkerKind.ORIGIN -> MapMarkerRole.Secondary
                OverlayMarkerKind.BOARD -> MapMarkerRole.Primary
                OverlayMarkerKind.TRANSFER -> MapMarkerRole.Tertiary
                OverlayMarkerKind.ALIGHT -> MapMarkerRole.Error
                OverlayMarkerKind.DESTINATION -> MapMarkerRole.Neutral
            },
            label = marker.label
        )
    }
    val subtitle = listOf(timeline.totalDurationApproxLabel, timeline.fareLabel)
        .filter { it.isNotBlank() }
        .joinToString(" · ")
    return MapFocusOverlay(
        title = timeline.routeSummary,
        subtitle = subtitle,
        polylines = mapPolylines,
        markers = mapMarkers,
        cameraPoints = cameraPoints
    )
}

/**
 * Màn Xem bản đồ phương án: Header xanh số tuyến + thời gian, bản đồ lộ trình trên cùng
 * và danh sách từng chặng bên dưới.
 */
@Composable
fun PlanMapDetailScreen(
    timeline: PlanTimeline,
    overlay: PlanOverlay,
    myLocation: LatLng?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenOnMap: ((MapFocusOverlay) -> Unit)? = null,
    planMapContent: (@Composable (PlanOverlay, Modifier) -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .testTag("plan-map-detail-screen")
    ) {
        AppSubHeader(
            title = timeline.routeSummary,
            onBack = onBack,
            titleContent = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val numbers = timeline.routeNumbers
                    if (numbers.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            contentColor = MaterialTheme.colorScheme.primary,
                            shape = CircleShape
                        ) {
                            Text(
                                text = numbers.joinToString(" → "),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(
                                    horizontal = Spacing.sm,
                                    vertical = Spacing.xxs
                                )
                            )
                        }
                    }
                    Text(
                        text = timeline.totalDurationApproxLabel,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("plan-detail-list"),
            contentPadding = PaddingValues(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            item(key = "plan-map") {
                val focusOverlay = remember(overlay, timeline) {
                    overlay.toMapFocusOverlay(timeline)
                }
                AppCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("route-search-plan-map")
                ) {
                    val mapModifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                    Box(modifier = mapModifier) {
                        if (planMapContent != null) {
                            planMapContent(overlay, Modifier.fillMaxSize())
                        } else {
                            TravelGoMap(
                                polylines = focusOverlay.polylines,
                                styledMarkers = focusOverlay.markers,
                                cameraPoints = focusOverlay.cameraPoints,
                                myLocation = myLocation,
                                mode = MapMode.Full,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (onOpenOnMap != null) {
                            Surface(
                                onClick = { onOpenOnMap(focusOverlay) },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f),
                                contentColor = MaterialTheme.colorScheme.primary,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(Spacing.xs)
                                    .testTag("plan-detail-open-map")
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        horizontal = Spacing.sm,
                                        vertical = Spacing.xs
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)
                                ) {
                                    Text(
                                        text = "Mở bản đồ",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    Icon(
                                        imageVector = Icons.Outlined.NorthEast,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "timeline-card") {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        timeline.steps.forEachIndexed { index, step ->
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = Spacing.md),
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                            PlanTimelineRow(step = step)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlanDetailContent(
    timeline: PlanTimeline,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = timeline.routeSummary,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = timeline.totalDurationApproxLabel,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        AppCard(modifier = Modifier.fillMaxWidth()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("plan-detail-list")
            ) {
                itemsIndexed(timeline.steps) { index, step ->
                    if (index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = Spacing.md),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                    PlanTimelineRow(step = step)
                }
            }
        }
    }
}

@Composable
private fun PlanTimelineRow(step: TimelineStep) {
    when (step) {
        is TimelineStep.AtStop -> {
            TimelineItemFrame(
                icon = Icons.Outlined.LocationOn,
                iconContainer = MaterialTheme.colorScheme.surfaceContainer,
                iconTint = MaterialTheme.colorScheme.primary,
                trailingText = null
            ) {
                Text(
                    text = step.headline,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        is TimelineStep.Walk -> {
            val mins = (step.seconds / 60.0).roundToInt().coerceAtLeast(1)
            TimelineItemFrame(
                icon = if (step.isOriginWalk) {
                    Icons.AutoMirrored.Outlined.DirectionsWalk
                } else {
                    Icons.Outlined.Flag
                },
                iconContainer = MaterialTheme.colorScheme.surfaceContainer,
                iconTint = MaterialTheme.colorScheme.tertiary,
                trailingText = "≈ $mins phút"
            ) {
                Text(
                    text = "Đi bộ ${step.meters} m",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Đến ${step.targetName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        is TimelineStep.Ride -> {
            TimelineItemFrame(
                icon = Icons.Outlined.DirectionsBus,
                iconContainer = MaterialTheme.colorScheme.primary,
                iconTint = MaterialTheme.colorScheme.onPrimary,
                trailingText = "≈ ${step.durationMinutes} phút",
                trailingColor = MaterialTheme.colorScheme.primary
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RouteBadgePill(
                        label = "Tuyến ${step.routeNo}",
                        showBusIcon = false
                    )
                    Text(
                        text = "${step.stopCount} trạm",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "Giá vé ${formatFare(step.fareVnd)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Lên tại ${step.boardStopName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Xuống tại ${step.alightStopName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        is TimelineStep.TransferSameStop -> {
            TimelineItemFrame(
                icon = Icons.Outlined.SyncAlt,
                iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                trailingText = null
            ) {
                Text(
                    text = step.headline,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        is TimelineStep.TransferWalk -> {
            val mins = (step.seconds / 60.0).roundToInt().coerceAtLeast(1)
            TimelineItemFrame(
                icon = Icons.AutoMirrored.Outlined.DirectionsWalk,
                iconContainer = MaterialTheme.colorScheme.surfaceContainer,
                iconTint = MaterialTheme.colorScheme.tertiary,
                trailingText = "≈ $mins phút"
            ) {
                Text(
                    text = "Đi bộ ${step.meters} m sang trạm ${step.toStopName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Từ trạm ${step.fromStopName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TimelineItemFrame(
    icon: ImageVector,
    iconContainer: Color,
    iconTint: Color,
    trailingText: String?,
    trailingColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    content: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = CircleShape,
            color = iconContainer,
            contentColor = iconTint
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            content()
        }
        if (trailingText != null) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelSmall,
                color = trailingColor
            )
        }
    }
}
