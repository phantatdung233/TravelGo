package com.travelgo.app.feature.map.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.RouteBadgePill
import com.travelgo.app.core.designsystem.map.rememberSimulationClockMillis
import com.travelgo.app.core.designsystem.theme.FavoriteYellow
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.domain.NearbyStop
import com.travelgo.app.core.domain.SimulatedBusTracker
import com.travelgo.app.core.domain.StationRoute
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.formatFareCompact
import com.travelgo.app.core.model.formatSimulatedEtaCompact
import kotlin.math.roundToInt

@Composable
internal fun StationBottomSheetBody(
    state: MapUiState,
    location: LatLng?,
    focusedStop: NearbyStop?,
    services: List<StationRoute>,
    busTracker: SimulatedBusTracker? = null,
    etaClockEnabled: Boolean = true,
    nowMillisProvider: () -> Long = System::currentTimeMillis,
    isOffline: Boolean,
    needsPermission: Boolean,
    isStopCollapsed: Boolean,
    maxSheetHeight: Dp,
    onRetry: () -> Unit,
    onRequestPermission: () -> Unit,
    onExpand: () -> Unit,
    onOpenStopDetail: (Int) -> Unit,
    onRouteClick: (Int) -> Unit,
    onToggleSavedStop: ((Int) -> Unit)?,
    onFindRoute: ((Stop?) -> Unit)?
) {
    val index = state.index
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxSheetHeight)
            .testTag("stations")
    ) {
        when {
            state.stationsFailed -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Text(
                        text = "Không tải được dữ liệu trạm.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = onRetry) { Text("Thử lại") }
                }
            }

            needsPermission -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Surface(
                        modifier = Modifier.size(52.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.GpsFixed,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Text(
                        text = "Bật vị trí để xem trạm gần",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Hoặc tìm tên trạm ở ô phía trên.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onRequestPermission,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = Spacing.xxs, bottom = Spacing.sm)
                            .heightIn(min = Spacing.minTouchTarget)
                            .testTag("map-grant-location")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.padding(end = Spacing.xs)
                        )
                        Text("Cấp quyền vị trí")
                    }
                }
            }

            index == null -> {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.md)
                )
            }

            focusedStop == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    if (state.locationUnavailable) {
                        Text(
                            text = "Chưa lấy được vị trí hiện tại. Hãy tìm tên trạm ở ô phía trên.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (location == null) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "Đang xác định vị trí...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "Không có trạm gần vị trí này. Hãy tìm tên trạm ở ô phía trên.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            isStopCollapsed -> {
                FocusedStopCollapsedBar(
                    stop = focusedStop.stop,
                    distanceMeters = if (location != null) focusedStop.meters else null,
                    routeCount = services.size,
                    isOffline = isOffline,
                    isSaved = focusedStop.stop.id in state.savedStopIds,
                    onExpand = onExpand,
                    onToggleSavedStop = onToggleSavedStop?.let { cb -> { cb(focusedStop.stop.id) } }
                )
            }

            else -> {
                FocusedStopSheetContent(
                    stop = focusedStop.stop,
                    distanceMeters = if (location != null) focusedStop.meters else null,
                    services = services,
                    busTracker = busTracker,
                    etaClockEnabled = etaClockEnabled,
                    nowMillisProvider = nowMillisProvider,
                    isOffline = isOffline,
                    isSaved = focusedStop.stop.id in state.savedStopIds,
                    onOpenStopDetail = { onOpenStopDetail(focusedStop.stop.id) },
                    onRouteClick = onRouteClick,
                    onToggleSavedStop = onToggleSavedStop?.let { cb -> { cb(focusedStop.stop.id) } },
                    onFindRoute = onFindRoute?.let { cb -> { cb(focusedStop.stop) } }
                )
            }
        }
    }
}

@Composable
internal fun FocusedStopSheetContent(
    stop: Stop,
    distanceMeters: Double?,
    services: List<StationRoute>,
    busTracker: SimulatedBusTracker? = null,
    etaClockEnabled: Boolean = true,
    nowMillisProvider: () -> Long = System::currentTimeMillis,
    isOffline: Boolean,
    isSaved: Boolean,
    onOpenStopDetail: () -> Unit,
    onRouteClick: (Int) -> Unit,
    onToggleSavedStop: (() -> Unit)?,
    onFindRoute: (() -> Unit)?
) {
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.35f)
    val threeRoutesMaxHeight = (148f * fontScale).dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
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
                        imageVector = Icons.Outlined.DirectionsBus,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = Spacing.minTouchTarget)
                    .clickable(onClick = onOpenStopDetail),
                verticalArrangement = Arrangement.Center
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
                        .testTag("map-stop-title")
                )
                if (distanceMeters != null) {
                    Text(
                        text = "Cách bạn ${distanceMeters.roundToInt()} m",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (stop.address.isNotBlank()) {
                    Text(
                        text = stop.address,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isOffline) {
                    Text(
                        text = "Dữ liệu ngoại tuyến",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isOffline) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Text(
                            text = "Offline",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(
                                horizontal = Spacing.sm,
                                vertical = Spacing.xxs
                            )
                        )
                    }
                }
                if (onToggleSavedStop != null) {
                    IconButton(
                        onClick = onToggleSavedStop,
                        modifier = Modifier
                            .size(Spacing.minTouchTarget)
                            .testTag("map-stop-bookmark")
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
            }
        }

        if (services.isNotEmpty()) {
            Text(
                text = "Tuyến đi qua",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            FocusedStopRoutesFrame(
                stopId = stop.id,
                services = services,
                busTracker = busTracker,
                etaClockEnabled = etaClockEnabled,
                nowMillisProvider = nowMillisProvider,
                maxListHeight = threeRoutesMaxHeight,
                onRouteClick = onRouteClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            )
        }

        if (onFindRoute != null) {
            Button(
                onClick = onFindRoute,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Spacing.minTouchTarget)
                    .testTag("map-find-route-cta")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Directions,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = Spacing.xs)
                        .size(20.dp)
                )
                Text("Chỉ đường")
            }
        }
    }
}

@Composable
private fun FocusedStopRoutesFrame(
    stopId: Int,
    services: List<StationRoute>,
    busTracker: SimulatedBusTracker?,
    etaClockEnabled: Boolean,
    nowMillisProvider: () -> Long,
    maxListHeight: Dp,
    onRouteClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val routesListState = rememberLazyListState()
    LaunchedEffect(stopId) {
        routesListState.scrollToItem(0)
    }
    val scrollbarColor = MaterialTheme.colorScheme.outlineVariant
    val etaClockMillis = rememberSimulationClockMillis(
        enabled = etaClockEnabled && busTracker != null,
        nowMillisProvider = nowMillisProvider
    )
    val stopEtas = remember(busTracker, stopId, etaClockMillis) {
        if (busTracker != null) {
            busTracker.nextEtasForStop(stopId, etaClockMillis)
        } else {
            emptyMap()
        }
    }

    Surface(
        modifier = modifier.testTag("map-stop-routes-frame"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        LazyColumn(
            state = routesListState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxListHeight)
                .drawWithContent {
                    drawContent()
                    val layoutInfo = routesListState.layoutInfo
                    val total = layoutInfo.totalItemsCount
                    val visible = layoutInfo.visibleItemsInfo.size
                    if (total > visible && visible > 0) {
                        val thumbWidth = 3.dp.toPx()
                        val insetY = 8.dp.toPx()
                        val trackHeight = (size.height - insetY * 2).coerceAtLeast(1f)
                        val thumbHeight = (trackHeight * (visible.toFloat() / total))
                            .coerceAtLeast(24.dp.toPx())
                            .coerceAtMost(trackHeight)
                        val maxOffset = (total - visible).coerceAtLeast(1)
                        val fraction = (routesListState.firstVisibleItemIndex.toFloat() / maxOffset)
                            .coerceIn(0f, 1f)
                        val top = insetY + (trackHeight - thumbHeight) * fraction
                        drawRoundRect(
                            color = scrollbarColor,
                            topLeft = Offset(size.width - thumbWidth - 3.dp.toPx(), top),
                            size = Size(thumbWidth, thumbHeight),
                            cornerRadius = CornerRadius(thumbWidth, thumbWidth)
                        )
                    }
                }
                .testTag("map-stop-sheet-list")
        ) {
            itemsIndexed(services, key = { _, service -> service.route.id }) { idx, service ->
                val route = service.route
                val eta = stopEtas[route.id]
                val trailingText = if (eta != null) {
                    formatSimulatedEtaCompact(eta.secondsUntilArrival)
                } else {
                    formatFareCompact(route.fareVnd)
                }
                val isArrivingSoon = eta?.isArrivingSoon == true
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Spacing.minTouchTarget)
                        .clickable { onRouteClick(route.id) }
                        .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
                        .testTag("map-stop-route-${route.id}"),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RouteBadgePill(
                        label = route.routeNo,
                        showBusIcon = false,
                        modifier = Modifier.widthIn(min = 52.dp)
                    )
                    Text(
                        text = route.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = trailingText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isArrivingSoon) FontWeight.SemiBold else null,
                        color = if (eta != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.testTag("map-stop-route-eta-${route.id}")
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
                if (idx < services.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = Spacing.sm),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}
