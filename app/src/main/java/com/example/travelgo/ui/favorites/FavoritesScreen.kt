package com.example.travelgo.ui.favorites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.travelgo.domain.FavoritePlace
import com.example.travelgo.domain.HOME_LABEL
import com.example.travelgo.domain.OTHER_GROUP
import com.example.travelgo.domain.WORK_LABEL
import com.example.travelgo.ui.theme.Spacing

@OptIn(ExperimentalMaterial3Api::class)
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
    onSelectPlace: ((FavoritePlace) -> Unit)? = null
) {
    var editingPlace by remember { mutableStateOf<FavoritePlace?>(null) }
    var movingGroupPlace by remember { mutableStateOf<FavoritePlace?>(null) }
    var deletingPlace by remember { mutableStateOf<FavoritePlace?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text("Địa điểm yêu thích") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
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

                FavoritesUiState.Empty -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Text(
                            text = "Chưa có địa điểm yêu thích. Lưu một trạm hoặc địa chỉ để dùng lại.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Bạn có thể lưu từ kết quả tìm kiếm trạm, trang chi tiết trạm hoặc điểm chọn trên bản đồ.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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

                is FavoritesUiState.Success -> {
                    val availableGroupSuggestions = remember(status.groups) {
                        status.groups
                            .map { it.title }
                            .filter { it != HOME_LABEL && it != WORK_LABEL && it != OTHER_GROUP }
                            .distinct()
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("favorites-list"),
                        contentPadding = PaddingValues(bottom = Spacing.lg)
                    ) {
                        status.groups.forEach { group ->
                            item(key = "header_${group.title}") {
                                Text(
                                    text = group.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(
                                        start = Spacing.md,
                                        end = Spacing.md,
                                        top = Spacing.md,
                                        bottom = Spacing.xs
                                    )
                                )
                            }
                            items(
                                items = group.items,
                                key = { place -> "place_${place.id}" }
                            ) { place ->
                                FavoritePlaceRow(
                                    place = place,
                                    groupTitle = group.title,
                                    onClick = {
                                        if (onSelectPlace != null) {
                                            onSelectPlace(place)
                                        } else {
                                            editingPlace = place
                                        }
                                    },
                                    onEdit = { editingPlace = place },
                                    onMoveGroup = { movingGroupPlace = place },
                                    onDelete = { deletingPlace = place }
                                )
                                HorizontalDivider()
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
private fun FavoritePlaceRow(
    place: FavoritePlace,
    groupTitle: String,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onMoveGroup: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val leadingIcon = when (place.label) {
        HOME_LABEL -> Icons.Outlined.Home
        WORK_LABEL -> Icons.Outlined.WorkOutline
        else -> Icons.Outlined.Bookmark
    }

    ListItem(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        leadingContent = {
            Icon(
                imageVector = leadingIcon,
                contentDescription = place.label ?: "Địa điểm yêu thích",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        headlineContent = {
            Text(
                text = place.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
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
        },
        trailingContent = {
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
    )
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
