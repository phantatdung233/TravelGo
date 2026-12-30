package com.travelgo.app.core.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.FavoritePlace
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.matchesWordPrefix
import com.travelgo.app.core.model.normalizeQuery

private enum class PlacePickerTab(val label: String) {
    FAVORITES("Yêu thích"),
    STATIONS("Trạm"),
    ADDRESS("Địa chỉ")
}

/**
 * Bộ chọn địa điểm dùng lại (TASK-06, TASK-07, TASK-10A, TASK-11):
 * trả về [PlacePoint] từ vị trí hiện tại, ghim bản đồ, địa điểm yêu thích, trạm hoặc địa chỉ.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacePickerSheet(
    title: String,
    favorites: List<FavoritePlace>,
    stations: List<Stop>,
    currentLocation: LatLng?,
    onPick: (PlacePoint) -> Unit,
    onDismiss: () -> Unit,
    onPickOnMap: (() -> Unit)? = null,
    onPickCurrentLocation: (() -> Unit)? = null,
    onSearchAddress: (() -> Unit)? = null,
    addressContent: (@Composable () -> Unit)? = null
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
            favorites = favorites,
            stations = stations,
            currentLocation = currentLocation,
            onPick = onPick,
            onPickOnMap = onPickOnMap,
            onPickCurrentLocation = onPickCurrentLocation,
            onSearchAddress = onSearchAddress,
            addressContent = addressContent,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .imePadding()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlacePickerContent(
    title: String,
    favorites: List<FavoritePlace>,
    stations: List<Stop>,
    currentLocation: LatLng?,
    onPick: (PlacePoint) -> Unit,
    modifier: Modifier = Modifier,
    onPickOnMap: (() -> Unit)? = null,
    onPickCurrentLocation: (() -> Unit)? = null,
    onSearchAddress: (() -> Unit)? = null,
    addressContent: (@Composable () -> Unit)? = null
) {
    var activeTab by rememberSaveable { mutableStateOf(PlacePickerTab.FAVORITES) }
    var stationQuery by rememberSaveable { mutableStateOf("") }

    val filteredStations = remember(stations, stationQuery) {
        val normalized = normalizeQuery(stationQuery)
        if (normalized.isEmpty()) {
            stations.take(30)
        } else {
            stations.filter { stop ->
                val name = normalizeQuery(stop.name)
                val address = normalizeQuery(stop.address)
                matchesWordPrefix(name, normalized) || matchesWordPrefix(address, normalized)
            }.take(50)
        }
    }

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
                    },
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.MyLocation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                headlineContent = { Text("Vị trí hiện tại", style = MaterialTheme.typography.titleMedium) }
            )
        }

        if (onPickOnMap != null) {
            ListItem(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onPickOnMap),
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                headlineContent = { Text("Chọn trên bản đồ", style = MaterialTheme.typography.titleMedium) }
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            FilterChip(
                selected = activeTab == PlacePickerTab.FAVORITES,
                onClick = { activeTab = PlacePickerTab.FAVORITES },
                label = { Text(PlacePickerTab.FAVORITES.label) }
            )
            FilterChip(
                selected = activeTab == PlacePickerTab.STATIONS,
                onClick = { activeTab = PlacePickerTab.STATIONS },
                label = { Text(PlacePickerTab.STATIONS.label) }
            )
            if (onSearchAddress != null || addressContent != null) {
                FilterChip(
                    selected = activeTab == PlacePickerTab.ADDRESS,
                    onClick = {
                        activeTab = PlacePickerTab.ADDRESS
                        onSearchAddress?.invoke()
                    },
                    label = { Text(PlacePickerTab.ADDRESS.label) }
                )
            }
        }

        when (activeTab) {
            PlacePickerTab.FAVORITES -> {
                if (favorites.isEmpty()) {
                    Text(
                        text = "Chưa có địa điểm yêu thích để chọn.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = Spacing.md)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .testTag("place-picker-favorites"),
                        contentPadding = PaddingValues(bottom = Spacing.xs)
                    ) {
                        items(favorites, key = { it.id }) { place ->
                            ListItem(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onPick(
                                            PlacePoint(
                                                name = place.name,
                                                lat = place.lat,
                                                lng = place.lng,
                                                source = PlaceSource.Favorite
                                            )
                                        )
                                    },
                                leadingContent = {
                                    Icon(
                                        imageVector = Icons.Outlined.Bookmark,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                headlineContent = {
                                    Text(place.name, style = MaterialTheme.typography.titleMedium)
                                },
                                supportingContent = {
                                    val detail = if (!place.label.isNullOrBlank()) {
                                        "${place.label} · ${place.formattedCoordinates()}"
                                    } else {
                                        place.formattedCoordinates()
                                    }
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }

            PlacePickerTab.STATIONS -> {
                OutlinedTextField(
                    value = stationQuery,
                    onValueChange = { stationQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("place-picker-station-query"),
                    label = { Text("Tìm trạm") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (stationQuery.isNotEmpty()) {
                            IconButton(onClick = { stationQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Xoá từ khoá")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium
                )
                if (filteredStations.isEmpty()) {
                    Text(
                        text = "Không tìm thấy trạm phù hợp.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = Spacing.md)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .testTag("place-picker-stations"),
                        contentPadding = PaddingValues(bottom = Spacing.xs)
                    ) {
                        items(filteredStations, key = { it.id }) { stop ->
                            ListItem(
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
                                    },
                                leadingContent = {
                                    Icon(
                                        imageVector = Icons.Outlined.DirectionsBus,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                headlineContent = {
                                    Text(stop.name, style = MaterialTheme.typography.titleMedium)
                                },
                                supportingContent = if (stop.address.isNotBlank()) {
                                    {
                                        Text(
                                            text = stop.address,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    null
                                }
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }

            PlacePickerTab.ADDRESS -> {
                if (addressContent != null) {
                    addressContent()
                } else {
                    Text(
                        text = "Tính năng tìm địa chỉ sẽ được mở ở bước tiếp theo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = Spacing.md)
                    )
                }
            }
        }
    }
}
