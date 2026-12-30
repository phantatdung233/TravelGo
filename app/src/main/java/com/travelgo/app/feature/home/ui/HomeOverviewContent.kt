package com.travelgo.app.feature.home.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppSkeletonCard
import com.travelgo.app.core.designsystem.components.RouteBadgePill
import com.travelgo.app.core.designsystem.map.MapMode
import com.travelgo.app.core.designsystem.map.TravelGoMap
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.HOME_LABEL
import com.travelgo.app.core.model.WORK_LABEL
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeOverviewContent(
    state: HomeUiState,
    online: Boolean,
    onOpenMapTab: () -> Unit,
    onOpenRouteSearch: () -> Unit,
    onOpenRoutesTab: () -> Unit,
    onOpenFavorites: () -> Unit,
    onTileError: (Boolean) -> Unit,
    onOpenCommute: (fromId: Long, toId: Long) -> Unit,
    onOpenStation: (stationId: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home-overview-list"),
        contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        item(key = "quick-actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                QuickActionTile(
                    icon = Icons.Outlined.Directions,
                    label = "Tìm đường",
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    onClick = onOpenRouteSearch,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home-route-search-cta")
                )
                QuickActionTile(
                    icon = Icons.Outlined.NearMe,
                    label = "Trạm gần",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = onOpenMapTab,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home-nearby-shortcut")
                )
                QuickActionTile(
                    icon = Icons.AutoMirrored.Outlined.AltRoute,
                    label = "Tuyến xe",
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = onOpenRoutesTab,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home-routes-shortcut")
                )
                QuickActionTile(
                    icon = Icons.Outlined.Bookmarks,
                    label = "Yêu thích",
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    onClick = onOpenFavorites,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home-favorites-shortcut")
                )
            }
        }

        item(key = "map-preview") {
            if (state.initializing) {
                AppCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home-locating-skeleton")
                ) {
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
                                text = "Đang định vị...",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(MaterialTheme.shapes.large)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        )
                    }
                }
            } else {
                AppCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .testTag("home-map-preview")
                        .semantics {
                            onClick(label = "Mở bản đồ") {
                                onOpenMapTab()
                                true
                            }
                        }
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        TravelGoMap(
                            modifier = Modifier.fillMaxSize(),
                            mode = MapMode.Preview,
                            offline = !online,
                            previewCenter = state.previewCenter,
                            tileErrorMessage = if (state.tileError) "Không tải được bản đồ." else null,
                            onTap = { onOpenMapTab() },
                            onTileError = onTileError,
                            attributionAlignment = Alignment.BottomEnd
                        )
                        Surface(
                            onClick = onOpenMapTab,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(Spacing.sm)
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = Spacing.sm,
                                    vertical = Spacing.xxs
                                ),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Mở bản đồ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = Icons.Outlined.NorthEast,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "commute") {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Lộ trình quen thuộc",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(
                        onClick = onOpenFavorites,
                        modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                    ) {
                        Text("Sửa")
                    }
                }
                val commute = state.commutePair
                if (commute != null) {
                    val (home, work) = commute
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        CommuteCard(
                            icon = Icons.Outlined.Home,
                            iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                            fromLabel = HOME_LABEL,
                            toLabel = WORK_LABEL,
                            arrowTint = MaterialTheme.colorScheme.primary,
                            onClick = { onOpenCommute(home.id, work.id) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("commute-home-to-work")
                        )
                        CommuteCard(
                            icon = Icons.Outlined.WorkOutline,
                            iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                            fromLabel = WORK_LABEL,
                            toLabel = HOME_LABEL,
                            arrowTint = MaterialTheme.colorScheme.tertiary,
                            onClick = { onOpenCommute(work.id, home.id) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("commute-work-to-home")
                        )
                    }
                } else {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Text(
                                text = "Gán $HOME_LABEL và $WORK_LABEL để dùng lộ trình quen thuộc.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = onOpenFavorites,
                                modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                            ) {
                                Text("Địa điểm yêu thích")
                            }
                        }
                    }
                }
            }
        }

        if (state.initializing) {
            item(key = "nearest-skeleton") {
                AppSkeletonCard()
            }
        } else {
            state.nearestStop?.let { stop ->
                item(key = "nearest-stop") {
                    AppCard(
                        onClick = { onOpenStation(stop.stationId) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home-nearest-stop")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(Spacing.md),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DirectionsBus,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stop.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${stop.distanceMeters.roundToInt()} m",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (stop.routeNumbers.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                                    ) {
                                        stop.routeNumbers.take(4).forEachIndexed { idx, no ->
                                            RouteBadgePill(
                                                label = no,
                                                useTertiary = idx == 1,
                                                useSecondaryContainer = idx >= 2,
                                                showBusIcon = false
                                            )
                                        }
                                    }
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Xem chi tiết trạm",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
