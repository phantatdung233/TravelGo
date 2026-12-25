package com.example.travelgo.ui.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.travelgo.ui.theme.Spacing
import java.text.NumberFormat
import java.util.Locale

@Composable
fun MoreScreen(
    onDataVersion: () -> Unit,
    onFavorites: () -> Unit = {}
) {
    var information by remember { mutableStateOf<String?>(null) }
    LazyColumn {
        item { Text("Thêm", Modifier.padding(Spacing.md), style = MaterialTheme.typography.headlineSmall) }
        item {
            ListItem(
                headlineContent = { Text("Địa điểm yêu thích") },
                supportingContent = { Text("Quản lý Nhà, Nơi làm việc và nhãn tuỳ chỉnh") },
                modifier = Modifier.clickable(onClick = onFavorites)
            )
            HorizontalDivider()
        }
        item {
            ListItem(headlineContent = { Text("Giới thiệu TravelGo") },
                modifier = Modifier.clickable {
                    information = "Ứng dụng tra cứu giao thông công cộng TravelGo. Bản đồ và dữ liệu địa chỉ từ © OpenStreetMap contributors."
                })
            HorizontalDivider()
        }
        item {
            ListItem(headlineContent = { Text("Nguồn dữ liệu") },
                modifier = Modifier.clickable { information = "Bộ dữ liệu nền được đóng gói cùng ứng dụng. Chưa rõ ngày thu thập gốc." })
            HorizontalDivider()
        }
        item {
            ListItem(headlineContent = { Text("Phiên bản dữ liệu") }, modifier = Modifier.clickable(onClick = onDataVersion))
            HorizontalDivider()
        }
        item {
            ListItem(headlineContent = { Text("Ghi công OpenStreetMap") },
                supportingContent = { Text("© OpenStreetMap contributors") },
                modifier = Modifier.clickable { information = "© OpenStreetMap contributors · https://www.openstreetmap.org/copyright" })
        }
    }
    information?.let { message ->
        AlertDialog(onDismissRequest = { information = null }, text = { Text(message) },
            confirmButton = { TextButton(onClick = { information = null }) { Text("Đóng") } })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataVersionScreen(state: DataVersionUiState, onRetry: () -> Unit, onBack: () -> Unit) {
    Scaffold(topBar = {
        TopAppBar(title = { Text("Phiên bản dữ liệu") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại") }
        })
    }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            when (state) {
                DataVersionUiState.Loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                DataVersionUiState.Empty -> item { Text("Chưa có dữ liệu nền")
                    Text("Quay lại mục Thêm và mở lại Phiên bản dữ liệu để tải lại.") }
                DataVersionUiState.Error -> item {
                    Text("Không đọc được bộ dữ liệu nền")
                    TextButton(onClick = onRetry) { Text("Thử lại") }
                }
                is DataVersionUiState.Success -> item {
                    val manifest = state.manifest
                    val numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"))
                    Card(shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            Text("Phiên bản ${manifest.version}", style = MaterialTheme.typography.titleMedium)
                            Text("Ngày phát hành ${manifest.releasedAt}")
                            Text("Kích thước ${numbers.format(manifest.sizeBytes)} byte")
                            Text("Bản nhúng sẵn")
                            Text(manifest.collectedAt?.takeUnless { it.isBlank() } ?: "Chưa rõ ngày thu thập gốc")
                            HorizontalDivider()
                            Text("${numbers.format(manifest.counts.routes)} Tuyến")
                            Text("${numbers.format(manifest.counts.directions)} Chiều tuyến")
                            Text("${numbers.format(manifest.counts.stops)} Trạm")
                            Text("${numbers.format(manifest.counts.stopVisits)} Lượt trạm")
                        }
                    }
                }
            }
            item { Text("© OpenStreetMap contributors", style = MaterialTheme.typography.labelSmall) }
        }
    }
}
