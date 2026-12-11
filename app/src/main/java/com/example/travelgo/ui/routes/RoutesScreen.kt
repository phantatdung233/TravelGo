package com.example.travelgo.ui.routes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.travelgo.ui.theme.Spacing

@Composable
fun RoutesScreen(state: RoutesUiState, onQuery: (String) -> Unit, onRetry: () -> Unit, onRoute: (RouteRow) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Text("Tuyến", Modifier.padding(Spacing.md), style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = state.query,
            onValueChange = onQuery,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md),
            singleLine = true,
            label = { Text("Tìm số hiệu hoặc tên tuyến") },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Xóa từ khóa")
                    }
                }
            }
        )
        Spacer(Modifier.height(Spacing.xs))
        when {
            state.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error -> Column(Modifier.padding(Spacing.md)) {
                Text("Không tải được danh sách tuyến.")
                TextButton(onClick = onRetry) { Text("Thử lại") }
            }
            state.rows.isEmpty() -> Column(Modifier.padding(Spacing.md)) {
                Text("Không tìm thấy tuyến — thử số khác")
                TextButton(onClick = { onQuery("") }) { Text("Xóa từ khóa") }
            }
            else -> key(state.query) {
                LazyColumn(Modifier.fillMaxSize().testTag("routes-list")) {
                    items(state.rows, key = { it.id }) { route ->
                        ListItem(
                            modifier = Modifier.clickable { onRoute(route) },
                            headlineContent = { Text(route.number, style = MaterialTheme.typography.titleMedium) },
                            supportingContent = {
                                Column {
                                    Text(route.name, style = MaterialTheme.typography.bodyLarge)
                                    if (route.endpoints.isNotEmpty()) {
                                        Text(route.endpoints, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    if (route.special) {
                                        Text("Tuyến đặc biệt — không tham gia tìm đường", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
