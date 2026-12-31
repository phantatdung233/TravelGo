package com.travelgo.app.feature.map.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppSubHeader
import com.travelgo.app.core.designsystem.components.FarePill
import com.travelgo.app.core.designsystem.components.RouteBadgePill
import com.travelgo.app.core.designsystem.map.rememberSimulationClockMillis
import com.travelgo.app.core.designsystem.theme.FavoriteYellow
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.formatFareCompact
import com.travelgo.app.core.model.formatHeadwayPerTrip
import com.travelgo.app.core.model.formatSimulatedEtaDetailed

@Composable
fun StationDetailScreen(
    id: Int?,
    onBack: () -> Unit,
    onRoute: (Int) -> Unit,
    model: MapViewModel,
    onFindRouteToStop: ((Stop) -> Unit)? = null,
    nowMillisProvider: () -> Long = System::currentTimeMillis
) {
    val state by model.state.collectAsState()
    StationDetailScreen(
        id = id,
        state = state,
        onRetry = model::load,
        onBack = onBack,
        onRoute = onRoute,
        onToggleSavedStop = model::toggleSavedStop,
        onFindRouteToStop = onFindRouteToStop,
        nowMillisProvider = nowMillisProvider
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StationDetailScreen(
    id: Int?,
    state: MapUiState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onRoute: (Int) -> Unit,
    onToggleSavedStop: ((Int) -> Unit)? = null,
    onFindRouteToStop: ((Stop) -> Unit)? = null,
    nowMillisProvider: () -> Long = System::currentTimeMillis
) {
    val index = state.index
    val stop = index?.stops?.get(id)
    val isSaved = stop != null && stop.id in state.savedStopIds
    val etaClockMillis = rememberSimulationClockMillis(
        enabled = stop != null && state.busTracker != null,
        nowMillisProvider = nowMillisProvider
    )
    val stopEtas = remember(state.busTracker, stop?.id, etaClockMillis) {
        if (stop != null && state.busTracker != null) {
            state.busTracker.nextEtasForStop(stop.id, etaClockMillis)
        } else {
            emptyMap()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        AppSubHeader(
            title = "Chi tiết trạm",
            onBack = onBack,
            actions = {
                if (stop != null && onToggleSavedStop != null) {
                    IconButton(
                        onClick = { onToggleSavedStop(stop.id) },
                        modifier = Modifier.testTag("station-detail-bookmark")
                    ) {
                        Icon(
                            imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = if (isSaved) "Bỏ lưu trạm" else "Lưu trạm",
                            tint = if (isSaved) FavoriteYellow else MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            },
            bottomContent = if (stop != null) {
                {
                    val metaColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.xxs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                    ) {
                        Text(
                            text = stop.name,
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
                                .testTag("station-detail-title")
                        )
                        if (stop.address.isNotBlank()) {
                            Text(
                                text = stop.address,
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
                                    .testTag("station-detail-address")
                            )
                        }
                    }
                }
            } else {
                null
            }
        )

        when {
            state.stationsFailed -> {
                Column(modifier = Modifier.padding(Spacing.md)) {
                    Text(
                        text = "Không tải được thông tin trạm.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = onRetry) { Text("Thử lại") }
                }
            }
            index == null -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            stop == null -> {
                Text(
                    text = "Không tìm thấy trạm.",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(Spacing.md)
                )
            }
            else -> {
                val services = index.services(stop.id)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    if (onFindRouteToStop != null) {
                        item(key = "find-route-to-stop") {
                            Button(
                                onClick = { onFindRouteToStop(stop) },
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = Spacing.minTouchTarget)
                                    .testTag("station-detail-find-route")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Directions,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = Spacing.xs)
                                )
                                Text("Tìm đường")
                            }
                        }
                    }
                    item(key = "section-header") {
                        Text(
                            text = "Tuyến đi qua",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    itemsIndexed(services, key = { _, s -> s.route.id }) { idx, service ->
                        val route = service.route
                        val eta = stopEtas[route.id]
                        val trailingText = if (eta != null) {
                            formatSimulatedEtaDetailed(eta.secondsUntilArrival)
                        } else {
                            formatHeadwayPerTrip(route.headway)
                        }
                        val isArrivingSoon = eta != null && eta.secondsUntilArrival < 60
                        AppCard(
                            onClick = { onRoute(route.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(Spacing.md),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                                    itemVerticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.padding(end = Spacing.xs),
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RouteBadgePill(
                                            label = "Tuyến ${route.routeNo}"
                                        )
                                        FarePill(text = formatFareCompact(route.fareVnd))
                                    }
                                    Text(
                                        text = trailingText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isArrivingSoon) FontWeight.SemiBold else null,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.testTag("station-detail-route-eta-${route.id}")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = route.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        service.directions.forEach { dir ->
                                            Text(
                                                text = dir,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
