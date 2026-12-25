package com.example.travelgo.ui.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.travelgo.domain.ActiveDataSource
import com.example.travelgo.domain.DataUpdateFailureReason
import com.example.travelgo.domain.formatActiveDataSourceLabel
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
fun DataVersionScreen(
    state: DataVersionUiState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onCheckForUpdates: () -> Unit = {},
    onCancelUpdateCheck: () -> Unit = {},
    onDismissUpdateFeedback: () -> Unit = {}
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val updateStatus = (state as? DataVersionUiState.Success)?.updateStatus

    LaunchedEffect(updateStatus) {
        when (updateStatus) {
            UpdateCheckStatus.UpToDate -> {
                snackbarHostState.showSnackbar("Đang dùng phiên bản dữ liệu mới nhất")
                onDismissUpdateFeedback()
            }
            is UpdateCheckStatus.Updated -> {
                snackbarHostState.showSnackbar("Đã cập nhật dữ liệu phiên bản ${updateStatus.version}")
                onDismissUpdateFeedback()
            }
            else -> Unit
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Phiên bản dữ liệu") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        val isChecking = (state as? DataVersionUiState.Success)?.updateStatus is UpdateCheckStatus.Checking
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (isChecking) {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(Spacing.xxs))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Đang kiểm tra cập nhật dữ liệu...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onCancelUpdateCheck) {
                        Text("Huỷ")
                    }
                }
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                when (state) {
                    DataVersionUiState.Loading -> item {
                        LinearProgressIndicator(Modifier.fillMaxWidth().height(Spacing.xxs))
                    }
                    DataVersionUiState.Empty -> item {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Text("Chưa có dữ liệu nền", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Quay lại mục Thêm và mở lại Phiên bản dữ liệu để tải lại.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    DataVersionUiState.Error -> item {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Text("Không đọc được bộ dữ liệu nền", style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = onRetry) { Text("Thử lại") }
                        }
                    }
                    is DataVersionUiState.Success -> {
                        val manifest = state.manifest
                        val numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"))

                        item {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                )
                            ) {
                                val itemColors = ListItemDefaults.colors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                )
                                Column(
                                    Modifier.padding(vertical = Spacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                                ) {
                                    ListItem(
                                        headlineContent = {
                                            Text(
                                                "Phiên bản ${manifest.version}",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                        },
                                        supportingContent = {
                                            Text(
                                                formatActiveDataSourceLabel(state.source),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        colors = itemColors
                                    )
                                    Column(
                                        Modifier.padding(horizontal = Spacing.md),
                                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                                    ) {
                                        Text(
                                            "Ngày phát hành ${manifest.releasedAt}",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            "Kích thước ${numbers.format(manifest.sizeBytes)} byte",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        state.shortSha256?.let { shortHash ->
                                            val hashLabel = if (state.source is ActiveDataSource.Remote) {
                                                "Mã kiểm tra gói (SHA-256) $shortHash"
                                            } else {
                                                "Mã kiểm tra bộ tệp (SHA-256) $shortHash"
                                            }
                                            Text(
                                                hashLabel,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            manifest.collectedAt?.takeUnless { it.isBlank() }
                                                ?: "Chưa rõ ngày thu thập gốc",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        HorizontalDivider(Modifier.padding(vertical = Spacing.xxs))
                                        Text(
                                            "${numbers.format(manifest.counts.routes)} Tuyến",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            "${numbers.format(manifest.counts.directions)} Chiều tuyến",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            "${numbers.format(manifest.counts.stops)} Trạm",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            "${numbers.format(manifest.counts.stopVisits)} Lượt trạm",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Spacer(Modifier.height(Spacing.xs))
                                    }
                                }
                            }
                        }

                        if (state.updateStatus is UpdateCheckStatus.Error) {
                            item {
                                Card(
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                ) {
                                    Column(
                                        Modifier.fillMaxWidth().padding(Spacing.md),
                                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                                    ) {
                                        Text(
                                            text = updateFailureMessage(state.updateStatus.reason),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        TextButton(
                                            onClick = onCheckForUpdates,
                                            colors = ButtonDefaults.textButtonColors(
                                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        ) {
                                            Text("Thử lại")
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Button(
                                onClick = onCheckForUpdates,
                                enabled = !isChecking,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = Spacing.minTouchTarget)
                            ) {
                                Text("Kiểm tra cập nhật")
                            }
                        }
                    }
                }
                item {
                    Text(
                        "© OpenStreetMap contributors",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun updateFailureMessage(reason: DataUpdateFailureReason): String = when (reason) {
    DataUpdateFailureReason.NETWORK_OR_TIMEOUT ->
        "Không thể kiểm tra cập nhật do mất mạng hoặc quá thời gian chờ. Đang giữ nguyên bản dữ liệu hiện tại."
    DataUpdateFailureReason.INVALID_METADATA ->
        "Thông tin phiên bản dữ liệu trên máy chủ không hợp lệ. Đang giữ nguyên bản dữ liệu hiện tại."
    DataUpdateFailureReason.DOWNLOAD_FAILED ->
        "Không tải được gói dữ liệu mới. Đang giữ nguyên bản dữ liệu hiện tại."
    DataUpdateFailureReason.CHECKSUM_MISMATCH ->
        "Mã kiểm tra SHA-256 không khớp. Đã từ chối gói mới và giữ nguyên bản dữ liệu hiện tại."
    DataUpdateFailureReason.EXTRACT_FAILED ->
        "Gói nén dữ liệu bị lỗi khi giải nén. Đang giữ nguyên bản dữ liệu hiện tại."
    DataUpdateFailureReason.VALIDATION_FAILED ->
        "Gói dữ liệu mới thiếu tệp hoặc không hợp lệ. Đang giữ nguyên bản dữ liệu hiện tại."
    DataUpdateFailureReason.ACTIVATION_FAILED ->
        "Không thể chuyển sang bản dữ liệu mới. Đang giữ nguyên bản dữ liệu hiện tại."
}
