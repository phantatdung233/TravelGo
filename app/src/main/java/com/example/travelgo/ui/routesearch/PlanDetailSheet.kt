package com.example.travelgo.ui.routesearch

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
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.OverlayLineKind
import com.example.travelgo.domain.OverlayMarkerKind
import com.example.travelgo.domain.PlanOverlay
import com.example.travelgo.domain.PlanTimeline
import com.example.travelgo.domain.PlanTimelineMapper
import com.example.travelgo.domain.TimelineStep
import com.example.travelgo.domain.formatFare
import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.ui.components.MapLineRole
import com.example.travelgo.ui.components.MapMarker
import com.example.travelgo.ui.components.MapMarkerRole
import com.example.travelgo.ui.components.MapMode
import com.example.travelgo.ui.components.MapPolyline
import com.example.travelgo.ui.components.RouteBadgePill
import com.example.travelgo.ui.components.StitchCard
import com.example.travelgo.ui.components.StitchSubHeader
import com.example.travelgo.ui.components.TravelGoMap
import com.example.travelgo.ui.theme.Spacing
import kotlin.math.roundToInt

/**
 * Màn Xem bản đồ phương án theo bố cục Stitch (`t_m_ng_xem_b_n_travelgo`):
 * Header xanh số tuyến + thời gian, bản đồ lộ trình trên cùng và timeline từng chặng bên dưới.
 */
@Composable
fun PlanMapDetailScreen(
    timeline: PlanTimeline,
    overlay: PlanOverlay,
    myLocation: LatLng?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    planMapContent: (@Composable (PlanOverlay, Modifier) -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .testTag("plan-map-detail-screen")
    ) {
        StitchSubHeader(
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
                StitchCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("route-search-plan-map")
                ) {
                    val mapModifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                    if (planMapContent != null) {
                        planMapContent(overlay, mapModifier)
                    } else {
                        val mapPolylines = overlay.polylines.map { line ->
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
                                OverlayLineKind.BUS_ILLUSTRATIVE -> MapPolyline(
                                    points = line.points,
                                    role = MapLineRole.Illustrative,
                                    dashed = true
                                )
                            }
                        }
                        val mapMarkers = overlay.markers.map { marker ->
                            MapMarker(
                                point = marker.point,
                                role = when (marker.kind) {
                                    OverlayMarkerKind.ORIGIN -> MapMarkerRole.Secondary
                                    OverlayMarkerKind.BOARD -> MapMarkerRole.Primary
                                    OverlayMarkerKind.TRANSFER -> MapMarkerRole.Tertiary
                                    OverlayMarkerKind.ALIGHT -> MapMarkerRole.Error
                                    OverlayMarkerKind.DESTINATION -> MapMarkerRole.Neutral
                                },
                                label = marker.label
                            )
                        }
                        TravelGoMap(
                            polylines = mapPolylines,
                            styledMarkers = mapMarkers,
                            cameraPoints = overlay.cameraPoints,
                            myLocation = myLocation,
                            mode = MapMode.Preview,
                            modifier = mapModifier
                        )
                    }
                    if (overlay.hasIllustrativeSegments || timeline.hasIllustrativeSegments) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = PlanTimelineMapper.ILLUSTRATIVE_CAPTION,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                                .testTag("route-search-map-illustrative-caption")
                        )
                    }
                }
            }

            item(key = "timeline-card") {
                StitchCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        timeline.steps.forEachIndexed { index, step ->
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = Spacing.md),
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                            StitchTimelineRow(step = step)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanDetailSheet(
    timeline: PlanTimeline,
    onDismiss: () -> Unit,
    onShowOnMap: () -> Unit = onDismiss,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = modifier
    ) {
        PlanDetailContent(
            timeline = timeline,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md)
                .padding(bottom = Spacing.lg)
        )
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
        StitchCard(modifier = Modifier.fillMaxWidth()) {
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
                    StitchTimelineRow(step = step)
                }
            }
        }
        if (timeline.hasIllustrativeSegments) {
            Text(
                text = PlanTimelineMapper.ILLUSTRATIVE_CAPTION,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StitchTimelineRow(step: TimelineStep) {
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
                val fareLine = when (step.fare) {
                    is FareStatus.Normal -> "Giá vé ${formatFare(step.fare)}"
                    is FareStatus.FareConflict -> "Giá vé ${step.fare.rawText} (chưa thống nhất)"
                    FareStatus.FareMissing -> "Chưa có dữ liệu giá vé"
                }
                Text(
                    text = fareLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Lên tại ${step.boardStopName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (step.boardSynthesized) {
                    Text(
                        text = "* Bổ sung từ chiều ngược",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                Text(
                    text = "Xuống tại ${step.alightStopName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (step.alightSynthesized) {
                    Text(
                        text = "* Bổ sung từ chiều ngược",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                if (step.hasIllustrativeSegments) {
                    Text(
                        text = PlanTimelineMapper.ILLUSTRATIVE_CAPTION,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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
