package com.example.travelgo.ui.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.FavoritePlace
import com.example.travelgo.domain.HOME_LABEL
import com.example.travelgo.domain.OTHER_GROUP
import com.example.travelgo.domain.WORK_LABEL
import com.example.travelgo.domain.formatFareCompact
import com.example.travelgo.domain.formatHours
import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.ui.components.FarePill
import com.example.travelgo.ui.components.RouteBadgePill
import com.example.travelgo.ui.components.StitchCard
import com.example.travelgo.ui.components.StitchEmptyCard
import com.example.travelgo.ui.components.StitchSubHeader
import com.example.travelgo.ui.theme.Spacing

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
        StitchSubHeader(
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
                            StitchCard(modifier = Modifier.fillMaxWidth()) {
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
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
                                    StitchCard(modifier = Modifier.fillMaxWidth()) {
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
                            StitchEmptyCard(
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
                                StitchCard(modifier = Modifier.fillMaxWidth()) {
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
                                                        label = "Tuyến ${route.routeNo}",
                                                        useTertiary = route.special
                                                    )
                                                    FarePill(
                                                        text = formatFareCompact(route.fare),
                                                        isConflict = route.fare is FareStatus.FareConflict
                                                    )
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

@Composable
private fun PinnedSlotRow(
    slotLabel: String,
    icon: ImageVector,
    iconContainer: Color,
    iconTint: Color,
    place: FavoritePlace?,
    onAdd: () -> Unit,
    onEdit: (FavoritePlace) -> Unit,
    onMoveGroup: (FavoritePlace) -> Unit,
    onDelete: (FavoritePlace) -> Unit,
    onClick: (FavoritePlace) -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                if (place != null) onClick(place) else onAdd()
            }
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(44.dp),
            shape = MaterialTheme.shapes.medium,
            color = iconContainer,
            contentColor = iconTint
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(imageVector = icon, contentDescription = null)
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            Text(
                text = slotLabel,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (place != null) {
                Text(
                    text = place.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = "Chưa gán",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (place == null) {
            IconButton(onClick = onAdd) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Gán $slotLabel",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        } else {
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Tuỳ chọn cho ${place.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Sửa tên hoặc nhãn") },
                        onClick = {
                            menuExpanded = false
                            onEdit(place)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Chuyển nhóm") },
                        onClick = {
                            menuExpanded = false
                            onMoveGroup(place)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Xoá", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuExpanded = false
                            onDelete(place)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoritePlaceRow(
    place: FavoritePlace,
    groupTitle: String,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onMoveGroup: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(44.dp),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Place,
                    contentDescription = place.label ?: "Địa điểm yêu thích"
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            Text(
                text = place.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!place.label.isNullOrBlank() && place.label != groupTitle) {
                Text(
                    text = "Nhãn: ${place.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = place.formattedCoordinates(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Tuỳ chọn cho ${place.name}"
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Sửa tên hoặc nhãn") },
                    onClick = {
                        menuExpanded = false
                        onEdit()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Chuyển nhóm") },
                    onClick = {
                        menuExpanded = false
                        onMoveGroup()
                    }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Xoá",
                            color = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoveGroupDialog(
    place: FavoritePlace,
    groupSuggestions: List<String>,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var groupInput by rememberSaveable(place.id, place.group) {
        mutableStateOf(place.group.orEmpty())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chuyển nhóm") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = "Chọn nhóm cho \"${place.name}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = groupInput,
                    onValueChange = { groupInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Tên nhóm") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium
                )
                if (groupSuggestions.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                    ) {
                        FilterChip(
                            selected = groupInput.isBlank(),
                            onClick = { groupInput = "" },
                            label = { Text(OTHER_GROUP) }
                        )
                        groupSuggestions.forEach { suggestion ->
                            FilterChip(
                                selected = groupInput.trim() == suggestion,
                                onClick = { groupInput = suggestion },
                                label = { Text(suggestion) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(groupInput.trim().ifEmpty { null }) }) {
                Text("Lưu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Huỷ")
            }
        },
        shape = MaterialTheme.shapes.extraLarge
    )
}
