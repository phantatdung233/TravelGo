package com.example.travelgo.ui.routes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.DetailVisit
import com.example.travelgo.domain.computeCameraBounds
import com.example.travelgo.domain.directionTabLabel
import com.example.travelgo.domain.formatFare
import com.example.travelgo.domain.formatHeadway
import com.example.travelgo.domain.formatHours
import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.RouteGroup
import com.example.travelgo.domain.model.Stop
import com.example.travelgo.ui.components.MapLineRole
import com.example.travelgo.ui.components.MapMode
import com.example.travelgo.ui.components.MapPolyline
import com.example.travelgo.ui.components.StitchCard
import com.example.travelgo.ui.components.StitchSubHeader
import com.example.travelgo.ui.components.TravelGoMap
import com.example.travelgo.ui.theme.Spacing

@Composable
fun RouteDetailScreen(
    state: RouteDetailState,
    onBack: () -> Unit,
    onSelect: (Int) -> Unit,
    onIllustrations: (Boolean) -> Unit,
    onStation: (Int) -> Unit,
    onRetry: () -> Unit,
    onToggleSaved: () -> Unit = {},
    onFindRouteToStop: ((Stop) -> Unit)? = null
) {
    val ready = state as? RouteDetailState.Ready

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        StitchSubHeader(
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
                        if (ready.route.group == RouteGroup.SPECIAL) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = "Đặc biệt",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(
                                        horizontal = Spacing.sm,
                                        vertical = Spacing.xxs
                                    )
                                )
                            }
                        }
                    }
                }
            } else null,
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
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            },
            bottomContent = if (ready != null) {
                {
                    val route = ready.route
                    val metaColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                    Column(
                        modifier = Modifier.padding(horizontal = Spacing.xxs),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = route.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Hoạt động: ${formatHours(route.operatingHours)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = metaColor
                        )
                        val fareText = when (val fare = route.fare) {
                            is FareStatus.Normal -> "Giá vé: ${formatFare(fare)}"
                            is FareStatus.FareConflict -> "Giá vé: ${fare.rawText} (chưa thống nhất)"
                            FareStatus.FareMissing -> "Chưa có dữ liệu giá vé"
                        }
                        Text(
                            text = fareText,
                            style = MaterialTheme.typography.labelSmall,
                            color = metaColor
                        )
                        Text(
                            text = if (route.headway == null) {
                                formatHeadway(null)
                            } else {
                                "Giãn cách: ${formatHeadway(route.headway)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = metaColor
                        )
                    }
                }
            } else null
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
                    onIllustrations = onIllustrations,
                    onStation = onStation,
                    onFindRouteToStop = onFindRouteToStop
                )
            }
        }
    }
}

@Composable
private fun DirectionContent(
    state: RouteDetailState.Ready,
    onSelect: (Int) -> Unit,
    onIllustrations: (Boolean) -> Unit,
    onStation: (Int) -> Unit,
    onFindRouteToStop: ((Stop) -> Unit)?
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
            val lines = remember(direction, state.showIllustrativeSegments) {
                direction.segments.mapNotNull { segment ->
                    when {
                        !segment.illustrative -> MapPolyline(segment.points)
                        state.showIllustrativeSegments ->
                            MapPolyline(segment.points, MapLineRole.Illustrative, dashed = true)
                        else -> null
                    }
                }
            }
            val stops = remember(direction) { direction.visits.map { it.stop.location } }
            val frame = remember(direction) {
                val bounds = computeCameraBounds(stops + direction.segments.flatMap { it.points })
                if (bounds == null) stops else listOf(
                    LatLng(bounds.south, bounds.west), LatLng(bounds.north, bounds.east)
                )
            }
            StitchCard(modifier = Modifier.fillMaxWidth()) {
                TravelGoMap(
                    points = listOf(stops.first(), stops.last()).distinct(),
                    cameraPoints = frame,
                    polylines = lines,
                    mode = MapMode.Preview,
                    attributionAlignment = Alignment.BottomEnd,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp)
                )
                if (direction.hasIllustrations) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Hiện đoạn minh hoạ",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Đoạn minh hoạ — chưa có hình dạng đường",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.showIllustrativeSegments,
                            onCheckedChange = onIllustrations,
                            modifier = Modifier
                                .testTag("illustrations")
                                .semantics { contentDescription = "Hiện đoạn minh hoạ" }
                        )
                    }
                }
            }
        }

        item(key = "direction-selector") {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                if (state.directions.size >= 2) {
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
                            state.directions.forEachIndexed { index, dir ->
                                val isSelected = state.selected == index
                                val label = directionTabLabel(
                                    index = index,
                                    total = state.directions.size,
                                    lastStopName = dir.visits.lastOrNull()?.stop?.name
                                )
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
                    Text(
                        text = direction.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Spacing.xs)
                    )
                } else {
                    val onlyDir = state.directions.first()
                    val singleLabel = directionTabLabel(
                        index = 0,
                        total = 1,
                        lastStopName = onlyDir.visits.lastOrNull()?.stop?.name
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .semantics { selected = true }
                                .testTag("route-direction-tab-0")
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = Spacing.md,
                                    vertical = Spacing.xs
                                ),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DirectionsBus,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = singleLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(
                            text = "Chỉ có 1 chiều",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = Spacing.xs)
                        )
                    }
                }
            }
        }

        item(key = "stops-timeline-card") {
            val stopsHeight = (direction.visits.size * 52).coerceIn(144, 276).dp
            StitchCard(modifier = Modifier.fillMaxWidth()) {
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

        if (onFindRouteToStop != null) {
            val terminalStop = direction.visits.lastOrNull()?.stop
            if (terminalStop != null) {
                item(key = "find-route-cta") {
                    Button(
                        onClick = { onFindRouteToStop(terminalStop) },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("route-detail-find-route")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Directions,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = Spacing.xs)
                                .size(20.dp)
                        )
                        Text("Tìm đường")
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
                            color = if (visit.synthesized) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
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
            if (visit.synthesized) {
                Text(
                    text = "* Bổ sung từ chiều ngược",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}
