package com.travelgo.app.feature.placesearch.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import com.travelgo.app.core.designsystem.components.AppSheetDragHandle
import com.travelgo.app.core.designsystem.components.AppSheetTopShape
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.GeocodeErrorKind
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.PlacePoint

/**
 * Sheet tìm địa chỉ qua Nominatim (`ADR-0006`):
 * chỉ gửi truy vấn mạng khi người dùng bấm nút `"Tìm"`, không gợi ý tự động khi gõ.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceSearchSheet(
    state: PlaceSearchUiState,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelect: (PlacePoint) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = AppSheetTopShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        dragHandle = { AppSheetDragHandle() },
        modifier = modifier
    ) {
        PlaceSearchContent(
            state = state,
            onQueryChange = onQueryChange,
            onSearch = onSearch,
            onSelect = onSelect,
            onCancel = onCancel,
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
        )
    }
}

@Composable
fun PlaceSearchContent(
    state: PlaceSearchUiState,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelect: (PlacePoint) -> Unit,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    fun triggerSearch() {
        if (!state.canSubmit) return
        keyboardController?.hide()
        focusManager.clearFocus()
        onSearch()
    }

    Column(
        modifier = modifier
            .padding(horizontal = Spacing.md)
            .padding(bottom = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Text(
            text = "Tìm địa chỉ",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .testTag("place-search-input"),
                label = { Text("Nhập địa chỉ") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.testTag("place-search-clear")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Xoá từ khoá")
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { triggerSearch() })
            )
            Button(
                onClick = ::triggerSearch,
                enabled = state.canSubmit,
                shape = CircleShape,
                modifier = Modifier
                    .heightIn(min = Spacing.minTouchTarget)
                    .testTag("place-search-submit")
            ) {
                Text("Tìm")
            }
        }

        when (val status = state.status) {
            PlaceSearchStatus.Idle -> {
                Text(
                    text = "Nhập địa chỉ rồi bấm Tìm (không tự động tìm khi gõ).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Spacing.xs)
                )
            }

            PlaceSearchStatus.Loading -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .weight(1f)
                            .height(Spacing.xxs)
                            .testTag("place-search-loading")
                    )
                    if (onCancel != null) {
                        TextButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .heightIn(min = Spacing.minTouchTarget)
                                .testTag("place-search-cancel")
                        ) {
                            Text("Huỷ")
                        }
                    }
                }
            }

            PlaceSearchStatus.Empty -> {
                Column(
                    modifier = Modifier
                        .padding(vertical = Spacing.md)
                        .testTag("place-search-empty"),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                ) {
                    Text(
                        text = "Không tìm thấy địa chỉ phù hợp",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Thử từ khoá khác hoặc chọn trực tiếp trên bản đồ.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            is PlaceSearchStatus.Error -> {
                val message = when (status.kind) {
                    GeocodeErrorKind.Network -> "Tìm địa chỉ cần kết nối mạng"
                    GeocodeErrorKind.Server,
                    GeocodeErrorKind.Timeout -> "Dịch vụ tìm địa chỉ đang bận, thử lại sau ít giây"
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        OutlinedButton(
                            onClick = ::triggerSearch,
                            modifier = Modifier
                                .heightIn(min = Spacing.minTouchTarget)
                                .testTag("place-search-retry")
                        ) {
                            Text("Thử lại")
                        }
                    }
                }
                if (state.showStaleResults && state.lastSuccessItems.isNotEmpty()) {
                    Text(
                        text = "Đang dùng kết quả đã lưu",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("place-search-stale-banner")
                    )
                    GeocodeResultsList(
                        items = state.lastSuccessItems,
                        onSelect = onSelect,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                    )
                }
            }

            is PlaceSearchStatus.Success -> {
                GeocodeResultsList(
                    items = status.items,
                    onSelect = onSelect,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                )
            }
        }

        Text(
            text = "Địa chỉ từ OpenStreetMap",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = Spacing.xs)
                .testTag("place-search-osm-attribution")
        )
    }
}

@Composable
private fun GeocodeResultsList(
    items: List<GeocodePlace>,
    onSelect: (PlacePoint) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.testTag("place-search-results"),
        contentPadding = PaddingValues(vertical = Spacing.xxs)
    ) {
        itemsIndexed(items) { index, place ->
            ListItem(
                colors = ListItemDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(place.toPlacePoint()) }
                    .testTag("place-search-result-$index"),
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                headlineContent = {
                    Text(
                        text = place.shortName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                        if (place.secondaryAddress.isNotBlank()) {
                            Text(
                                text = place.secondaryAddress,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (place.outOfServiceArea) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Text(
                                    text = "Ngoài phạm vi dữ liệu tuyến",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(
                                        horizontal = Spacing.xs,
                                        vertical = Spacing.xxs
                                    )
                                )
                            }
                        }
                    }
                }
            )
            if (index < items.lastIndex) {
                HorizontalDivider()
            }
        }
    }
}
