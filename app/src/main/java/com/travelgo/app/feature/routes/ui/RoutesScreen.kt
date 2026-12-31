package com.travelgo.app.feature.routes.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppEmptyCard
import com.travelgo.app.core.designsystem.components.AppHeader
import com.travelgo.app.core.designsystem.components.AppPillSearchField
import com.travelgo.app.core.designsystem.components.FarePill
import com.travelgo.app.core.designsystem.components.KeyboardDismissContainer
import com.travelgo.app.core.designsystem.components.RouteBadgePill
import com.travelgo.app.core.designsystem.components.rememberKeyboardDismissController
import com.travelgo.app.core.designsystem.theme.FavoriteYellow
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.formatFareCompact
import com.travelgo.app.core.model.formatHours

@Composable
fun RoutesScreen(
    state: RoutesUiState,
    onQuery: (String) -> Unit,
    onRetry: () -> Unit,
    onToggleSaved: (Int) -> Unit = {},
    onOpenMap: () -> Unit = {},
    onRoute: (RouteRow) -> Unit
) {
    val isSearching = state.query.isNotBlank()
    val listState = rememberLazyListState()
    LaunchedEffect(state.query) {
        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
            listState.scrollToItem(0)
        }
    }
    val subtitle = when {
        state.loading -> "Đang tải danh sách tuyến..."
        isSearching -> "${state.rows.size} tuyến phù hợp"
        else -> "${state.totalCount.takeIf { it > 0 } ?: state.rows.size} tuyến tại TP.HCM"
    }

    KeyboardDismissContainer(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        val keyboardDismiss = rememberKeyboardDismissController()

        Column(modifier = Modifier.fillMaxSize()) {
        AppHeader {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tuyến xe buýt",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                    )
                }
                Surface(
                    onClick = {
                        keyboardDismiss.dismiss()
                        onOpenMap()
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("routes-header-icon"),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f),
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.NearMe,
                            contentDescription = "Mở bản đồ",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            AppPillSearchField(
                value = state.query,
                onValueChange = onQuery,
                placeholder = "Tìm tuyến...",
                inputTag = "routes-search-input",
                clearTag = "routes-search-clear",
                clearContentDescription = "Xóa từ khóa"
            )
        }

        when {
            state.loading -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            state.error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Text(
                        text = "Không tải được danh sách tuyến.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = onRetry) { Text("Thử lại") }
                }
            }
            state.rows.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Spacing.md, vertical = Spacing.md)
                ) {
                    AppEmptyCard(
                        icon = Icons.Outlined.SearchOff,
                        title = "Không có tuyến phù hợp",
                        subtitle = "Thử số hiệu hoặc tên trạm khác.",
                        actionLabel = "Xoá từ khoá",
                        onAction = { onQuery("") },
                        modifier = Modifier.testTag("routes-empty")
                    )
                }
            }
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("routes-list"),
                    contentPadding = PaddingValues(
                        start = Spacing.md,
                        top = Spacing.sm,
                        end = Spacing.md,
                        bottom = Spacing.lg
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    itemsIndexed(state.rows, key = { _, row -> row.id }) { _, route ->
                        RouteListCard(
                            route = route,
                            onClick = {
                                keyboardDismiss.dismiss()
                                onRoute(route)
                            },
                            onToggleSaved = {
                                keyboardDismiss.dismiss()
                                onToggleSaved(route.id)
                            }
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun RouteListCard(
    route: RouteRow,
    onClick: () -> Unit,
    onToggleSaved: () -> Unit
) {
    val hoursText = formatHours(route.operatingHours)
    AppCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("route-card-${route.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(
                    start = Spacing.md,
                    top = Spacing.sm,
                    end = Spacing.sm,
                    bottom = Spacing.sm
                ),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RouteBadgePill(
                        label = "Tuyến ${route.number}"
                    )
                    FarePill(text = formatFareCompact(route.fareVnd))
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = route.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = hoursText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Column(
                modifier = Modifier
                    .width(40.dp)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onToggleSaved,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("route-bookmark-${route.id}")
                ) {
                    Icon(
                        imageVector = if (route.saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (route.saved) {
                            "Bỏ lưu tuyến ${route.number}"
                        } else {
                            "Lưu tuyến ${route.number}"
                        },
                        tint = if (route.saved) {
                            FavoriteYellow
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 28.dp)
                        .testTag("route-chevron-${route.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
