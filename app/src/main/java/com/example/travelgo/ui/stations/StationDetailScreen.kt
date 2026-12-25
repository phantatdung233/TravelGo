package com.example.travelgo.ui.stations

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.travelgo.domain.model.Stop
import com.example.travelgo.ui.theme.Spacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationDetailScreen(
    id: Int?,
    onBack: () -> Unit,
    onRoute: (Int) -> Unit,
    model: StationsViewModel,
    onSaveStop: ((Stop) -> Unit)? = null
) {
    val state by model.state.collectAsState()
    val index = state.index
    val stop = index?.stops?.get(id)
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Chi tiết trạm") },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại") }
            },
            actions = {
                if (stop != null && onSaveStop != null) {
                    IconButton(onClick = { onSaveStop(stop) }) {
                        Icon(Icons.Outlined.BookmarkAdd, contentDescription = "Lưu địa điểm")
                    }
                }
            }
        )
    }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            when {
                state.failed -> item { TextButton(onClick = model::load) { Text("Thử lại") } }
                index == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                stop == null -> item { Text("Không tìm thấy trạm.", Modifier.padding(Spacing.md)) }
                else -> {
                    item {
                        Column(Modifier.padding(Spacing.md)) {
                            Text(stop.name, style = MaterialTheme.typography.headlineSmall)
                            if (stop.address.isNotBlank()) Text(stop.address)
                        }
                    }
                    items(index.services(stop.id), key = { it.route.id }) { service ->
                        ListItem(
                            headlineContent = { Text("Tuyến ${service.route.routeNo}", style = MaterialTheme.typography.titleMedium) },
                            supportingContent = { Column { service.directions.forEach { Text(it) } } },
                            modifier = Modifier.clickable { onRoute(service.route.id) }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
