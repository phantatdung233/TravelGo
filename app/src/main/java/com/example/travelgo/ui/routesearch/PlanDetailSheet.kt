package com.example.travelgo.ui.routesearch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.FormattedPlanFare
import com.example.travelgo.domain.PlanTimeline
import com.example.travelgo.domain.PlanTimelineMapper
import com.example.travelgo.domain.TimelineStep
import com.example.travelgo.ui.theme.Spacing

/**
 * Chi tiết phương án (`TASK-10B`): dùng `ModalBottomSheet` chuẩn M3 (`Shapes.extraLarge`,
 * `surfaceContainerHigh`) và không đặt nút `Button` filled để tránh trùng Primary CTA.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanDetailSheet(
    timeline: PlanTimeline,
    onDismiss: () -> Unit,
    onShowOnMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        PlanDetailContent(
            timeline = timeline,
            onDismiss = onDismiss,
            onShowOnMap = onShowOnMap,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanDetailContent(
    timeline: PlanTimeline,
    onDismiss: () -> Unit,
    onShowOnMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .padding(horizontal = Spacing.md)
            .padding(bottom = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Text(
            text = "Chi tiết phương án",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
            ) {
                Text(
                    text = timeline.routeSummary,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                ) {
                    Text(
                        text = timeline.totalDurationLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = timeline.transfersLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = timeline.walkLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                when (val fare = timeline.fare) {
                    is FormattedPlanFare.Normal -> {
                        Text(
                            text = "Giá vé · ${fare.text}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    is FormattedPlanFare.Missing -> {
                        Text(
                            text = fare.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is FormattedPlanFare.Conflict -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text(
                                text = fare.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(
                                    horizontal = Spacing.xs,
                                    vertical = Spacing.xxs
                                )
                            )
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

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .testTag("plan-detail-list"),
            contentPadding = PaddingValues(vertical = Spacing.xs)
        ) {
            itemsIndexed(timeline.steps) { index, step ->
                TimelineStepRow(step = step)
                if (index < timeline.steps.lastIndex) {
                    HorizontalDivider()
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            OutlinedButton(
                onClick = onShowOnMap,
                modifier = Modifier
                    .heightIn(min = Spacing.minTouchTarget)
                    .testTag("plan-detail-show-map")
            ) {
                Text("Xem trên bản đồ")
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = Spacing.minTouchTarget)
                    .testTag("plan-detail-close")
            ) {
                Text("Đóng")
            }
        }
    }
}

@Composable
private fun TimelineStepRow(step: TimelineStep) {
    val itemColors = ListItemDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
    when (step) {
        is TimelineStep.AtStop -> {
            ListItem(
                colors = itemColors,
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                headlineContent = {
                    Text(step.headline, style = MaterialTheme.typography.titleMedium)
                }
            )
        }
        is TimelineStep.Walk -> {
            ListItem(
                colors = itemColors,
                leadingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.DirectionsWalk,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                },
                headlineContent = {
                    Text(step.headline, style = MaterialTheme.typography.titleMedium)
                },
                supportingContent = {
                    val target = if (step.isOriginWalk) {
                        "Đến trạm ${step.targetName}"
                    } else {
                        "Đến ${step.targetName}"
                    }
                    Text(
                        text = target,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
        }
        is TimelineStep.Ride -> {
            ListItem(
                colors = itemColors,
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.DirectionsBus,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                headlineContent = {
                    Text(
                        text = "Tuyến ${step.routeNo} · ${step.directionTitle}",
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                        Text(
                            text = "Lên tại: ${step.boardStopName}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Xuống tại: ${step.alightStopName}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${step.stopCount} trạm · ${step.durationLabel}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (step.hasIllustrativeSegments) {
                            Text(
                                text = PlanTimelineMapper.ILLUSTRATIVE_CAPTION,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            )
        }
        is TimelineStep.TransferSameStop -> {
            ListItem(
                colors = itemColors,
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.SyncAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                },
                headlineContent = {
                    Text(step.headline, style = MaterialTheme.typography.titleMedium)
                }
            )
        }
        is TimelineStep.TransferWalk -> {
            ListItem(
                colors = itemColors,
                leadingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.DirectionsWalk,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                },
                headlineContent = {
                    Text(step.headline, style = MaterialTheme.typography.titleMedium)
                },
                supportingContent = {
                    Text(
                        text = "Từ trạm ${step.fromStopName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
        }
    }
}
