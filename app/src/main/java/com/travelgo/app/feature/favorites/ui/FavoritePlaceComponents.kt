package com.travelgo.app.feature.favorites.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppDialog
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.FavoritePlace
import com.travelgo.app.core.model.OTHER_GROUP

@Composable
internal fun PinnedSlotRow(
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
                FavoriteActionsMenu(
                    expanded = menuExpanded,
                    onDismiss = { menuExpanded = false },
                    onEdit = { onEdit(place) },
                    onMoveGroup = { onMoveGroup(place) },
                    onDelete = { onDelete(place) }
                )
            }
        }
    }
}

@Composable
internal fun FavoritePlaceRow(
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
            FavoriteActionsMenu(
                expanded = menuExpanded,
                onDismiss = { menuExpanded = false },
                onEdit = onEdit,
                onMoveGroup = onMoveGroup,
                onDelete = onDelete
            )
        }
    }
}

@Composable
internal fun FavoriteActionsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onMoveGroup: () -> Unit,
    onDelete: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            text = { Text("Sửa tên hoặc nhãn", style = MaterialTheme.typography.bodyLarge) },
            onClick = {
                onDismiss()
                onEdit()
            }
        )
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.DriveFileMove,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
            },
            text = { Text("Chuyển nhóm", style = MaterialTheme.typography.bodyLarge) },
            onClick = {
                onDismiss()
                onMoveGroup()
            }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            text = {
                Text(
                    text = "Xoá",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error
                )
            },
            onClick = {
                onDismiss()
                onDelete()
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MoveGroupDialog(
    place: FavoritePlace,
    groupSuggestions: List<String>,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var groupInput by rememberSaveable(place.id, place.group) {
        mutableStateOf(place.group.orEmpty())
    }

    AppDialog(
        title = "Chuyển nhóm",
        icon = Icons.AutoMirrored.Outlined.DriveFileMove,
        onDismiss = onDismiss,
        confirmLabel = "Lưu",
        onConfirm = { onConfirm(groupInput.trim().ifEmpty { null }) },
        dismissLabel = "Huỷ"
    ) {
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
}
