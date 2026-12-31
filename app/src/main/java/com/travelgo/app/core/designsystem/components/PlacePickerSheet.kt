package com.travelgo.app.core.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.core.model.Stop

/**
 * Bộ chọn điểm đi / điểm đến: hỗ trợ vị trí hiện tại, tìm kiếm địa chỉ và các trạm đã lưu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacePickerSheet(
    title: String,
    savedStops: List<Stop>,
    currentLocation: LatLng?,
    onPick: (PlacePoint) -> Unit,
    onDismiss: () -> Unit,
    onPickCurrentLocation: (() -> Unit)? = null,
    onSearchAddress: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = AppSheetTopShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        dragHandle = { AppSheetDragHandle() }
    ) {
        PlacePickerContent(
            title = title,
            savedStops = savedStops,
            currentLocation = currentLocation,
            onPick = onPick,
            onPickCurrentLocation = onPickCurrentLocation,
            onSearchAddress = onSearchAddress,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .imePadding()
        )
    }
}

@Composable
fun PlacePickerContent(
    title: String,
    savedStops: List<Stop>,
    currentLocation: LatLng?,
    onPick: (PlacePoint) -> Unit,
    modifier: Modifier = Modifier,
    onPickCurrentLocation: (() -> Unit)? = null,
    onSearchAddress: (() -> Unit)? = null
) {
    val itemColors = ListItemDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    )

    Column(
        modifier = modifier
            .padding(horizontal = Spacing.md)
            .padding(bottom = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (onPickCurrentLocation != null || currentLocation != null) {
            ListItem(
                colors = itemColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (onPickCurrentLocation != null) {
                            onPickCurrentLocation()
                        } else if (currentLocation != null) {
                            onPick(
                                PlacePoint(
                                    name = "Vị trí hiện tại",
                                    lat = currentLocation.latitude,
                                    lng = currentLocation.longitude,
                                    source = PlaceSource.CurrentLocation
                                )
                            )
                        }
                    }
                    .testTag("place-picker-current-location"),
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.MyLocation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                headlineContent = {
                    Text("Vị trí hiện tại", style = MaterialTheme.typography.titleMedium)
                }
            )
        }

        if (onSearchAddress != null) {
            ListItem(
                colors = itemColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSearchAddress)
                    .testTag("place-picker-search-address"),
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                headlineContent = {
                    Text("Tìm địa chỉ", style = MaterialTheme.typography.titleMedium)
                },
                trailingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text(
            text = "Trạm đã lưu",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = Spacing.xs)
        )

        if (savedStops.isEmpty()) {
            Text(
                text = "Chưa có trạm đã lưu.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(vertical = Spacing.md)
                    .testTag("place-picker-saved-stops-empty")
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .testTag("place-picker-saved-stops"),
                contentPadding = PaddingValues(bottom = Spacing.xs)
            ) {
                items(savedStops, key = { it.id }) { stop ->
                    ListItem(
                        colors = itemColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onPick(
                                    PlacePoint(
                                        name = stop.name,
                                        lat = stop.location.latitude,
                                        lng = stop.location.longitude,
                                        source = PlaceSource.Station
                                    )
                                )
                            }
                            .testTag("place-picker-saved-stop-${stop.id}"),
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Outlined.DirectionsBus,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        headlineContent = {
                            Text(
                                text = stop.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        supportingContent = if (stop.address.isNotBlank()) {
                            {
                                Text(
                                    text = stop.address,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            null
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}
