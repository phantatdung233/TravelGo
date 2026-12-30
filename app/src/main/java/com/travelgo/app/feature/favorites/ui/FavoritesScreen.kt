package com.travelgo.app.feature.favorites.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppEmptyCard
import com.travelgo.app.core.designsystem.components.AppSubHeader
import com.travelgo.app.core.designsystem.components.FarePill
import com.travelgo.app.core.designsystem.components.RouteBadgePill
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.FavoritePlace
import com.travelgo.app.core.model.HOME_LABEL
import com.travelgo.app.core.model.OTHER_GROUP
import com.travelgo.app.core.model.WORK_LABEL
import com.travelgo.app.core.model.formatFareCompact
import com.travelgo.app.core.model.formatHours

@Composable
fun FavoritesScreen(
    state: FavoritesScreenState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSaveEdit: (place: FavoritePlace, name: String, label: String?, group: String?) -> Unit,
    onMoveToGroup: (place: FavoritePlace, group: String?) -> Unit,
    onDelete: (Long) -> Unit,
    onConfirmConflict: () -> Unit,
    onDismissConflict: () -> Unit,
    onClearActionError: () -> Unit = {},
    onSelectPlace: ((FavoritePlace) -> Unit)? = null,
    onAddPlace: ((presetLabel: String?) -> Unit)? = null,
    onOpenRoute: ((routeId: Int) -> Unit)? = null,
    onToggleSavedRoute: ((routeId: Int) -> Unit)? = null
) {
    var editingPlace by remember { mutableStateOf<FavoritePlace?>(null) }
    var movingGroupPlace by remember { mutableStateOf<FavoritePlace?>(null) }
    var deletingPlace by remember { mutableStateOf<FavoritePlace?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        AppSubHeader(
            title = "Địa điểm yêu thích",
            onBack = onBack,
            actions = {
                if (onAddPlace != null) {
                    IconButton(
                        onClick = { onAddPlace(null) },
                        modifier = Modifier.testTag("favorites-add-top")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Thêm địa điểm",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        )

        if (!state.actionError.isNullOrBlank()) {
            ListItem(
                headlineContent = {
                    Text(
                        text = state.actionError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                },
                trailingContent = {
                    TextButton(onClick = onClearActionError) {
                        Text("Đóng")
                    }
                }
            )
        }

        when (val status = state.status) {
            FavoritesUiState.Loading -> {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(Spacing.xxs)
                        .testTag("favorites-loading")
                )
            }

            is FavoritesUiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Text(
                        text = status.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = onRetry) {
                        Text("Thử lại")
                    }
                }
            }

            FavoritesUiState.Empty,
            is FavoritesUiState.Success -> {
                val successGroups = (status as? FavoritesUiState.Success)?.groups.orEmpty()
                val availableGroupSuggestions = remember(successGroups) {
                    successGroups
                        .map { it.title }
                        .filter { it != HOME_LABEL && it != WORK_LABEL && it != OTHER_GROUP }
                        .distinct()
                }
                val otherGroups = remember(successGroups) {
                    successGroups.filter { it.title != HOME_LABEL && it.title != WORK_LABEL }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("favorites-list"),
                    contentPadding = PaddingValues(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    item(key = "section-pinned") {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Text(
                                text = "Cố định",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            AppCard(modifier = Modifier.fillMaxWidth()) {
                                PinnedSlotRow(
                                    slotLabel = HOME_LABEL,
                                    icon = Icons.Outlined.Home,
                                    iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                                    iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    place = state.homePlace,
                                    onAdd = { onAddPlace?.invoke(HOME_LABEL) },
                                    onEdit = { editingPlace = it },
                                    onMoveGroup = { movingGroupPlace = it },
                                    onDelete = { deletingPlace = it },
                                    onClick = { place ->
                                        if (onSelectPlace != null) onSelectPlace(place)
                                        else editingPlace = place
                                    },
                                    modifier = Modifier.testTag("favorites-slot-home")
                                )
                            }
                            AppCard(modifier = Modifier.fillMaxWidth()) {
                                PinnedSlotRow(
                                    slotLabel = WORK_LABEL,
                                    icon = Icons.Outlined.WorkOutline,
                                    iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
                                    iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    place = state.workPlace,
                                    onAdd = { onAddPlace?.invoke(WORK_LABEL) },
                                    onEdit = { editingPlace = it },
                                    onMoveGroup = { movingGroupPlace = it },
                                    onDelete = { deletingPlace = it },
                                    onClick = { place ->
                                        if (onSelectPlace != null) onSelectPlace(place)
                                        else editingPlace = place
                                    },
                                    modifier = Modifier.testTag("favorites-slot-work")
                                )
                            }
                        }
                    }

                    if (otherGroups.isNotEmpty()) {
                        item(key = "section-saved-header") {
                            Text(
                                text = "Đã lưu",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        otherGroups.forEach { group ->
                            item(key = "group_${group.title}") {
                                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                    Text(
                                        text = group.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    AppCard(modifier = Modifier.fillMaxWidth()) {
                                        group.items.forEachIndexed { idx, place ->
                                            if (idx > 0) {
                                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            }
                                            FavoritePlaceRow(
                                                place = place,
                                                groupTitle = group.title,
                                                onClick = {
                                                    if (onSelectPlace != null) onSelectPlace(place)
                                                    else editingPlace = place
                                                },
                                                onEdit = { editingPlace = place },
                                                onMoveGroup = { movingGroupPlace = place },
                                                onDelete = { deletingPlace = place }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (state.places.isEmpty() && state.savedRoutes.isEmpty()) {
                        item(key = "empty-card") {
                            AppEmptyCard(
                                icon = Icons.Outlined.Bookmark,
                                title = "Chưa có địa điểm",
                                subtitle = "Lưu trạm hoặc địa chỉ hay đi.",
                                modifier = Modifier.testTag("favorites-empty")
                            )
                        }
                    }

                    if (state.savedRoutes.isNotEmpty()) {
                        item(key = "section-saved-routes") {
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                Text(
                                    text = "Tuyến đã lưu",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                AppCard(modifier = Modifier.fillMaxWidth()) {
                                    state.savedRoutes.forEachIndexed { idx, route ->
                                        if (idx > 0) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenRoute?.invoke(route.routeId) }
                                                .padding(horizontal = Spacing.md, vertical = Spacing.sm)
                                                .testTag("saved-route-${route.routeId}"),
                                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                                            ) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    RouteBadgePill(
                                                        label = "Tuyến ${route.routeNo}"
                                                    )
                                                    FarePill(text = formatFareCompact(route.fareVnd))
                                                }
                                                Text(
                                                    text = route.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = formatHours(route.operatingHours),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (onToggleSavedRoute != null) {
                                                IconButton(
                                                    onClick = { onToggleSavedRoute(route.routeId) }
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Bookmark,
                                                        contentDescription = "Bỏ lưu tuyến ${route.routeNo}",
                                                        tint = MaterialTheme.colorScheme.tertiary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (onAddPlace != null) {
                        item(key = "add-button") {
                            Button(
                                onClick = { onAddPlace(null) },
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = Spacing.minTouchTarget)
                                    .testTag("favorites-add-button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AddLocationAlt,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = Spacing.xs)
                                )
                                Text("Thêm địa điểm")
                            }
                        }
                    }
                }

                movingGroupPlace?.let { place ->
                    MoveGroupDialog(
                        place = place,
                        groupSuggestions = availableGroupSuggestions,
                        onConfirm = { newGroup ->
                            movingGroupPlace = null
                            onMoveToGroup(place, newGroup)
                        },
                        onDismiss = { movingGroupPlace = null }
                    )
                }
            }
        }
    }

    editingPlace?.let { place ->
        SaveFavoriteSheet(
            request = SaveFavoriteRequest(
                placeId = place.id,
                defaultName = place.name,
                initialName = place.name,
                initialLabel = place.label,
                initialGroup = place.group,
                lat = place.lat,
                lng = place.lng
            ),
            existingCustomLabels = state.customLabels,
            onDismiss = { editingPlace = null },
            onSave = { name, label, group ->
                editingPlace = null
                onSaveEdit(place, name, label, group)
            }
        )
    }

    deletingPlace?.let { place ->
        DeleteFavoriteDialog(
            placeName = place.name,
            onConfirm = {
                val id = place.id
                deletingPlace = null
                onDelete(id)
            },
            onDismiss = { deletingPlace = null }
        )
    }

    state.pendingConflict?.let { conflict ->
        ReservedLabelConflictDialog(
            conflict = conflict,
            onConfirm = onConfirmConflict,
            onDismiss = onDismissConflict
        )
    }
}
