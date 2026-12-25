package com.example.travelgo.ui.stations

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.*
import com.example.travelgo.domain.model.*
import com.example.travelgo.ui.map.LOCATION_PERMISSION_MESSAGE
import com.example.travelgo.ui.map.MapScreen
import com.example.travelgo.ui.map.MapUiState
import com.example.travelgo.ui.theme.Spacing
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationMap(
    state: MapUiState,
    onTap: (LatLng) -> Unit,
    onOpenSettings: () -> Unit,
    onRetryTiles: () -> Unit,
    onTileError: (Boolean) -> Unit,
    onStation: (Int) -> Unit,
    data: StationsState,
    onRadius: (Int) -> Unit,
    onRetry: () -> Unit,
    onSaveStop: ((Stop) -> Unit)? = null,
    onSavePoint: ((LatLng) -> Unit)? = null
) {
    val index = data.index
    val radius = data.radius
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(index, query) { index?.search(query) }
    val searching = results != null
    val needsPermission = !searching && state.permission != LocationPermissionState.Granted
    val location = state.myLocation.takeIf { state.permission == LocationPermissionState.Granted }
    val nearby = remember(index, location, radius) {
        if (index == null || location == null || radius == null) emptyList()
        else nearbyStops(index.stops.values, location, radius)
    }
    val list = rememberLazyListState()
    val sheet = rememberBottomSheetScaffoldState()
    val scope = rememberCoroutineScope()
    // Keep focus off the text field when opening the map or selecting a marker.
    val sheetFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { sheetFocus.requestFocus() }
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val active = nearby.indexOfFirst { it.stop.id == selected }
    val points = remember(nearby) { nearby.map { it.stop.location } }

    fun changeQuery(value: String) {
        query = value
        scope.launch {
            list.scrollToItem(0)
            if (value.isNotEmpty()) sheet.bottomSheetState.expand()
        }
    }

    fun select(i: Int) {
        selected = nearby[i].stop.id
        sheetFocus.requestFocus()
        scope.launch {
            list.scrollToItem(i)
            // Near the end, the list cannot always align this row at the top.
            if (list.firstVisibleItemIndex == i) sheet.bottomSheetState.partialExpand()
            else sheet.bottomSheetState.expand()
        }
    }

    fun LazyListScope.stationRows() {
        when {
            data.failed -> item {
                Text("Không tải được dữ liệu trạm.", Modifier.padding(Spacing.md))
                TextButton(onClick = onRetry) { Text("Thử lại") }
            }
            needsPermission -> item {
                Card(Modifier.fillMaxWidth().padding(horizontal = Spacing.md)) {
                    Column(Modifier.padding(Spacing.sm)) {
                        Text(LOCATION_PERMISSION_MESSAGE, style = MaterialTheme.typography.bodyMedium)
                        FilledTonalButton(onClick = onOpenSettings) { Text("Mở cài đặt") }
                    }
                }
            }
            index == null || radius == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            results != null -> {
                if (results.isEmpty()) item { Text("Không tìm thấy trạm.", Modifier.padding(Spacing.md)) }
                items(results, key = { it.id }) { stop ->
                    ListItem(
                        headlineContent = { Text(stop.name, style = MaterialTheme.typography.titleMedium) },
                        supportingContent = if (stop.address.isBlank()) null else ({ Text(stop.address) }),
                        trailingContent = if (onSaveStop != null) {
                            {
                                IconButton(onClick = { onSaveStop(stop) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.BookmarkAdd,
                                        contentDescription = "Lưu ${stop.name}"
                                    )
                                }
                            }
                        } else null,
                        modifier = Modifier.clickable { onStation(stop.id) }
                    )
                }
            }
            state.locationUnavailable -> item { Text("Hãy bật dịch vụ vị trí.", Modifier.padding(Spacing.md)) }
            location == null -> item {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(Spacing.xxs))
                Text("Đang xác định vị trí...", Modifier.padding(Spacing.md))
            }
            nearby.isEmpty() -> item {
                Text("Không có trạm nào trong bán kính $radius m quanh bạn.", Modifier.padding(Spacing.md))
                radii.firstOrNull { it > radius }?.let { next ->
                    TextButton(onClick = { onRadius(next) }) { Text("Tăng lên $next m") }
                }
            }
            else -> nearbyRows(nearby, index, active, ::select, onStation)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val peek = if (needsPermission) minOf(300.dp, maxHeight * 0.6f)
            else minOf(252.dp, maxHeight * 0.46f)
        val sheetHeight = maxHeight * 0.9f
        BottomSheetScaffold(
            scaffoldState = sheet,
            sheetPeekHeight = peek,
            sheetContent = {
                Column(Modifier.fillMaxWidth().heightIn(max = sheetHeight).imePadding()) {
                    Row(Modifier.fillMaxWidth().focusRequester(sheetFocus).focusable().padding(horizontal = Spacing.md),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = ::changeQuery,
                            modifier = Modifier.weight(1f),
                            label = { Text("Tìm trạm") },
                            singleLine = true,
                            trailingIcon = {
                                if (query.isNotEmpty()) IconButton(onClick = { changeQuery("") }) {
                                    Icon(Icons.Default.Close, "Xóa tìm trạm")
                                }
                            }
                        )
                        if (radius != null && !searching) RadiusMenu(radius) {
                            selected = null
                            scope.launch { list.scrollToItem(0) }
                            onRadius(it)
                        }
                    }
                    if (data.saveFailed) Text("Không lưu được bán kính.", Modifier.padding(horizontal = Spacing.md))
                    LazyColumn(
                        state = list,
                        modifier = Modifier.fillMaxWidth().weight(1f).testTag("stations")
                    ) { stationRows() }
                }
            }
        ) { padding ->
            Box(Modifier.padding(padding)) {
                MapScreen(state, onTap, onRetryTiles, onTileError,
                    stationPoints = if (searching) emptyList() else points,
                    selectedStation = if (searching) -1 else active, onMarker = ::select)
                val pickedPoint = state.selectedPoint
                if (pickedPoint != null && onSavePoint != null) {
                    FilledTonalButton(
                        onClick = { onSavePoint(pickedPoint) },
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = Spacing.md, bottom = Spacing.minTouchTarget)
                            .testTag("map-save-picked-point")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkAdd,
                            contentDescription = null,
                            modifier = Modifier.padding(end = Spacing.xs)
                        )
                        Text("Lưu điểm đã chọn")
                    }
                }
            }
        }
    }
}

private fun LazyListScope.nearbyRows(
    nearby: List<NearbyStop>,
    index: StationIndex,
    active: Int,
    onSelect: (Int) -> Unit,
    onStation: (Int) -> Unit
) {
    itemsIndexed(nearby, key = { _, row -> row.stop.id }) { i, row ->
        ListItem(
            headlineContent = { Text(row.stop.name, style = MaterialTheme.typography.titleMedium) },
            supportingContent = {
                Text("${index.routeCount(row.stop.id)} tuyến · Cách ${row.meters.roundToInt()} m (chim bay)")
            },
            trailingContent = { TextButton(onClick = { onStation(row.stop.id) }) { Text("Chi tiết") } },
            colors = ListItemDefaults.colors(containerColor = if (i == active)
                MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.clickable { onSelect(i) }
        )
        HorizontalDivider()
    }
    item {
        Text("Khoảng cách là chim bay; khi đưa vào hành trình, app sẽ kiểm tra lại bằng đường đi bộ thực tế.",
            Modifier.padding(Spacing.md), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun RadiusMenu(radius: Int, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(selected = true, onClick = { open = true }, label = { Text("$radius m") })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            radii.forEach { value ->
                DropdownMenuItem(text = { Text("$value m") }, onClick = {
                    open = false
                    onChange(value)
                })
            }
        }
    }
}
