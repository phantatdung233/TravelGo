package com.travelgo.app.feature.routes.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppSubHeader
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.designsystem.map.MapMode
import com.travelgo.app.core.designsystem.map.TravelGoMap
import com.travelgo.app.core.designsystem.map.rememberSimulationClockMillis
import com.travelgo.app.core.designsystem.map.toMapBusMarkers
import com.travelgo.app.core.designsystem.theme.FavoriteYellow
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.directionTabLabel
import com.travelgo.app.core.model.formatFare
import com.travelgo.app.core.model.formatHeadway
import com.travelgo.app.core.model.formatHours
import com.travelgo.app.feature.routes.domain.DetailVisit

@Composable
fun RouteDetailScreen(
    state: RouteDetailState,
    onBack: () -> Unit,
    onSelect: (Int) -> Unit,
    onStation: (Int) -> Unit,
    onRetry: () -> Unit,
    onToggleSaved: () -> Unit = {},
    onOpenOnMap: ((MapFocusOverlay) -> Unit)? = null,
    nowMillisProvider: () -> Long = System::currentTimeMillis
) {
    val ready = state as? RouteDetailState.Ready

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        AppSubHeader(
            title = if (ready != null) "Tuyến ${ready.route.routeNo}" else "Chi tiết tuyến",
            onBack = onBack,
            titleContent = if (ready != null) {
                {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            contentColor = MaterialTheme.colorScheme.primary,
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text(
                                text = "Tuyến ${ready.route.routeNo}",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(
                                    horizontal = Spacing.sm,
                                    vertical = Spacing.xxs
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                null
            },
            actions = {
                if (ready != null) {
                    IconButton(
                        onClick = onToggleSaved,
                        modifier = Modifier.testTag("route-detail-bookmark")
                    ) {
                        Icon(
                            imageVector = if (ready.isSaved) {
                                Icons.Filled.Bookmark
                            } else {
                                Icons.Outlined.BookmarkBorder
                            },
                            contentDescription = if (ready.isSaved) "Bỏ lưu tuyến" else "Lưu tuyến",
                            tint = if (ready.isSaved) FavoriteYellow else MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            },
            bottomContent = if (ready != null) {
                {
                    val route = ready.route
                    val metaColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                    val metaSummary = "${formatHours(route.operatingHours)} · ${formatFare(route.fareVnd)} · ${formatHeadway(route.headway)}"
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.xxs),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = route.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .basicMarquee(
                                    iterations = 3,
                                    initialDelayMillis = 1200,
                                    repeatDelayMillis = 1500
                                )
                                .testTag("route-detail-title")
                        )
                        Text(
                            text = metaSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = metaColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .basicMarquee(
                                    iterations = 3,
                                    initialDelayMillis = 1200,
                                    repeatDelayMillis = 1500
                                )
                                .testTag("route-detail-meta")
                        )
                    }
                }
            } else {
                null
            }
        )

        when (state) {
            RouteDetailState.Loading -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            RouteDetailState.Empty -> {
                Text(
                    text = "Không tìm thấy thông tin tuyến trên bộ dữ liệu nền",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(Spacing.md)
                )
            }
            RouteDetailState.Error -> {
                Column(
                    modifier = Modifier.padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Text(
                        text = "Không tải được thông tin tuyến.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = onRetry) { Text("Thử lại") }
                }
            }
            is RouteDetailState.Ready -> {
                DirectionContent(
                    state = state,
                    onSelect = onSelect,
                    onStation = onStation,
                    onOpenOnMap = onOpenOnMap,
                    nowMillisProvider = nowMillisProvider
                )
            }
        }
    }
}

@Composable
private fun DirectionContent(
    state: RouteDetailState.Ready,
    onSelect: (Int) -> Unit,
    onStation: (Int) -> Unit,
    onOpenOnMap: ((MapFocusOverlay) -> Unit)?,
    nowMillisProvider: () -> Long
) {
    val direction = state.directions[state.selected]
    val tripMinutesLabel = state.route.timeOfTrip
        .trim()
        .takeIf { it.isNotEmpty() }
        ?.let { "≈ $it phút" }
    val stopsListState = rememberLazyListState()
    LaunchedEffect(state.route.id, state.selected) {
        stopsListState.scrollToItem(0)
    }
    val scrollbarColor = MaterialTheme.colorScheme.outlineVariant

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("route-detail"),
        contentPadding = PaddingValues(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        item(key = "route-map-card") {
            val previewOverlay = remember(state.route, state.selected, direction) {
                direction.toMapFocusOverlay(route = state.route, directionIndex = state.selected)
            }
            val mapTabOverlay = remember(state.route, state.directions, state.selected) {
                toMultiDirectionMapFocusOverlay(
                    route = state.route,
                    directions = state.directions,
                    selectedIndex = state.selected
                )
            }
            val activeDirectionIndex = direction.directionIndex ?: state.selected
            val busNowMillis = rememberSimulationClockMillis(
                enabled = state.busTracker != null,
                nowMillisProvider = nowMillisProvider
            )
            val busMarkers = remember(state.busTracker, state.route.id, activeDirectionIndex, busNowMillis) {
                state.busTracker
                    ?.busesForRoute(
                        routeId = state.route.id,
                        directionIndex = activeDirectionIndex,
                        nowMillis = busNowMillis
                    )
                    ?.toMapBusMarkers()
                    .orEmpty()
            }
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                ) {
                    TravelGoMap(
                        styledMarkers = previewOverlay.markers,
                        busMarkers = busMarkers,
                        cameraPoints = previewOverlay.cameraPoints,
                        polylines = previewOverlay.polylines,
                        mode = MapMode.Full,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (onOpenOnMap != null) {
                        Surface(
                            onClick = { onOpenOnMap(mapTabOverlay) },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f),
                            contentColor = MaterialTheme.colorScheme.primary,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(Spacing.xs)
                                .testTag("route-detail-open-map")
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

        item(key = "direction-selector") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.xxs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    state.directions.forEachIndexed { index, _ ->
                        val isSelected = state.selected == index
                        val label = directionTabLabel(index)
                        Surface(
                            onClick = { onSelect(index) },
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
                                .testTag("route-direction-tab-$index")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = Spacing.sm),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (index == 0) {
                                        Icons.Outlined.DirectionsBus
                                    } else {
                                        Icons.Outlined.SwapHoriz
                                    },
                                    contentDescription = null,
                                    modifier = Modifier
                                        .padding(end = Spacing.xxs)
                                        .size(18.dp)
                                )
                                Text(
                                    text = label,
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

        item(key = "stops-timeline-card") {
            val stopsHeight = (direction.visits.size * 52).coerceIn(144, 276).dp
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${direction.visits.size} trạm",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (tripMinutesLabel != null) {
                            Text(
                                text = tripMinutesLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    LazyColumn(
                        state = stopsListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(stopsHeight)
                            .drawWithContent {
                                drawContent()
                                val layoutInfo = stopsListState.layoutInfo
                                val total = layoutInfo.totalItemsCount
                                val visible = layoutInfo.visibleItemsInfo.size
                                if (total > visible && visible > 0) {
                                    val thumbWidth = 3.dp.toPx()
                                    val thumbHeight = (size.height * (visible.toFloat() / total)).coerceAtLeast(24.dp.toPx())
                                    val maxOffset = (total - visible).coerceAtLeast(1)
                                    val fraction = (stopsListState.firstVisibleItemIndex.toFloat() / maxOffset).coerceIn(0f, 1f)
                                    val top = (size.height - thumbHeight) * fraction
                                    drawRoundRect(
                                        color = scrollbarColor,
                                        topLeft = Offset(size.width - thumbWidth, top),
                                        size = Size(thumbWidth, thumbHeight),
                                        cornerRadius = CornerRadius(thumbWidth, thumbWidth)
                                    )
                                }
                            }
                            .testTag("route-detail-stops-list"),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        itemsIndexed(
                            items = direction.visits,
                            key = { index, visit -> "${state.selected}-$index-${visit.stop.id}" }
                        ) { index, visit ->
                            StopTimelineRow(
                                visit = visit,
                                isFirst = index == 0,
                                isLast = index == direction.visits.lastIndex,
                                onClick = { onStation(visit.stop.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StopTimelineRow(
    visit: DetailVisit,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit
) {
    val lineColor = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = Spacing.minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(end = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(28.dp)
                .fillMaxHeight()
                .drawBehind {
                    val strokePx = 3.5.dp.toPx()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    if (!isFirst) {
                        drawLine(
                            color = lineColor,
                            start = Offset(cx, 0f),
                            end = Offset(cx, cy),
                            strokeWidth = strokePx
                        )
                    }
                    if (!isLast) {
                        drawLine(
                            color = lineColor,
                            start = Offset(cx, cy),
                            end = Offset(cx, size.height),
                            strokeWidth = strokePx
                        )
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            when {
                isFirst -> {
                    Surface(
                        modifier = Modifier.size(28.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.DirectionsBus,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                isLast -> {
                    Surface(
                        modifier = Modifier.size(28.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Flag,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                else -> {
                    Surface(
                        modifier = Modifier.size(16.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(
                            width = 3.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    ) {}
                }
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = Spacing.xs)
        ) {
            Text(
                text = visit.stop.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
