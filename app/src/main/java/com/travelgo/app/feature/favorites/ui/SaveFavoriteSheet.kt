package com.travelgo.app.feature.favorites.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppDialog
import com.travelgo.app.core.designsystem.components.AppSheetDragHandle
import com.travelgo.app.core.designsystem.components.AppSheetTopShape
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.HOME_LABEL
import com.travelgo.app.core.model.RESERVED_FAVORITE_LABELS
import com.travelgo.app.core.model.WORK_LABEL
import com.travelgo.app.core.model.normalizeFavoriteLabel
import com.travelgo.app.core.model.resolveFavoriteName
import java.util.Locale

private enum class LabelOption { NONE, HOME, WORK, CUSTOM }

data class SaveFavoriteRequest(
    val placeId: Long? = null,
    val defaultName: String,
    val initialName: String = defaultName,
    val initialLabel: String? = null,
    val initialGroup: String? = null,
    val lat: Double,
    val lng: Double
) {
    val isEditing: Boolean get() = placeId != null
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SaveFavoriteSheet(
    request: SaveFavoriteRequest,
    existingCustomLabels: List<String> = emptyList(),
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onSave: (name: String, label: String?, group: String?) -> Unit
) {
    val normalizedInitialLabel = normalizeFavoriteLabel(request.initialLabel)
    val initialOption = when (normalizedInitialLabel) {
        HOME_LABEL -> LabelOption.HOME
        WORK_LABEL -> LabelOption.WORK
        null -> LabelOption.NONE
        else -> LabelOption.CUSTOM
    }

    var nameInput by rememberSaveable(request.placeId, request.defaultName, request.lat, request.lng) {
        mutableStateOf(request.initialName)
    }
    var selectedOption by rememberSaveable(request.placeId, request.initialLabel) {
        mutableStateOf(initialOption)
    }
    var customLabelInput by rememberSaveable(request.placeId, request.initialLabel) {
        mutableStateOf(
            if (initialOption == LabelOption.CUSTOM) normalizedInitialLabel.orEmpty() else ""
        )
    }
    var groupInput by rememberSaveable(request.placeId, request.initialGroup) {
        mutableStateOf(request.initialGroup.orEmpty())
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coordinatesText = String.format(Locale.US, "%.5f, %.5f", request.lat, request.lng)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = AppSheetTopShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        dragHandle = { AppSheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = Spacing.md)
                .padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Text(
                text = if (request.isEditing) "Sửa địa điểm" else "Lưu địa điểm",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Toạ độ: $coordinatesText",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save-favorite-name"),
                label = { Text("Tên địa điểm") },
                supportingText = {
                    val fallback = resolveFavoriteName("", request.defaultName, request.lat, request.lng)
                    Text("Để trống sẽ dùng \"$fallback\".")
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium
            )

            Text(
                text = "Nhãn",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
            ) {
                FilterChip(
                    selected = selectedOption == LabelOption.NONE,
                    onClick = { selectedOption = LabelOption.NONE },
                    label = { Text("Không gắn") }
                )
                FilterChip(
                    selected = selectedOption == LabelOption.HOME,
                    onClick = { selectedOption = LabelOption.HOME },
                    label = { Text(HOME_LABEL) }
                )
                FilterChip(
                    selected = selectedOption == LabelOption.WORK,
                    onClick = { selectedOption = LabelOption.WORK },
                    label = { Text(WORK_LABEL) }
                )
                FilterChip(
                    selected = selectedOption == LabelOption.CUSTOM,
                    onClick = { selectedOption = LabelOption.CUSTOM },
                    label = { Text("Tuỳ chỉnh") }
                )
            }

            if (selectedOption == LabelOption.CUSTOM) {
                OutlinedTextField(
                    value = customLabelInput,
                    onValueChange = { customLabelInput = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save-favorite-custom-label"),
                    label = { Text("Nhãn tuỳ chỉnh") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium
                )
                val suggestions = existingCustomLabels
                    .filter { it !in RESERVED_FAVORITE_LABELS }
                    .distinct()
                if (suggestions.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                    ) {
                        suggestions.forEach { suggestion ->
                            FilterChip(
                                selected = customLabelInput.trim() == suggestion,
                                onClick = { customLabelInput = suggestion },
                                label = { Text(suggestion) }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = groupInput,
                onValueChange = { groupInput = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save-favorite-group"),
                label = { Text("Nhóm (tuỳ chọn)") },
                supportingText = {
                    Text("Để trống sẽ xếp theo nhãn hoặc vào nhóm Khác.")
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                ) {
                    Text("Huỷ")
                }
                Button(
                    onClick = {
                        val chosenLabel = when (selectedOption) {
                            LabelOption.NONE -> null
                            LabelOption.HOME -> HOME_LABEL
                            LabelOption.WORK -> WORK_LABEL
                            LabelOption.CUSTOM -> normalizeFavoriteLabel(customLabelInput)
                        }
                        val resolvedName = resolveFavoriteName(
                            inputName = nameInput,
                            defaultName = request.defaultName,
                            lat = request.lat,
                            lng = request.lng
                        )
                        onSave(resolvedName, chosenLabel, groupInput.trim().ifEmpty { null })
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("save-favorite-submit")
                ) {
                    Text("Lưu")
                }
            }
        }
    }
}

@Composable
fun ReservedLabelConflictDialog(
    conflict: LabelConflict,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AppDialog(
        title = "Chuyển nhãn dành riêng",
        icon = Icons.Outlined.SwapHoriz,
        onDismiss = onDismiss,
        confirmLabel = "Chuyển nhãn",
        onConfirm = onConfirm,
        dismissLabel = "Huỷ"
    ) {
        Text(
            text = "Nhãn '${conflict.label}' đang gắn cho ${conflict.existingPlaceName}. " +
                "Chuyển sang ${conflict.newPlaceName}?",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun DeleteFavoriteDialog(
    placeName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AppDialog(
        title = "Xoá địa điểm yêu thích",
        icon = Icons.Outlined.DeleteOutline,
        onDismiss = onDismiss,
        confirmLabel = "Xoá",
        onConfirm = onConfirm,
        dismissLabel = "Huỷ",
        isDestructive = true
    ) {
        Text(
            text = "Bạn có chắc muốn xoá \"$placeName\"?",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
