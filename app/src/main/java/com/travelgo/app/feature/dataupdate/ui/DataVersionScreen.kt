package com.travelgo.app.feature.dataupdate.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.travelgo.app.BuildConfig
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppRetryCard
import com.travelgo.app.core.designsystem.components.AppSubHeader
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.ActiveDataSource
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.formatActiveDataSourceLabel
import com.travelgo.app.core.model.formatVietnamDateTime
import com.travelgo.app.core.model.toUserMessage
import java.text.NumberFormat
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy")

@Composable
fun DataVersionScreen(
    state: DataVersionUiState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onCheckForUpdates: () -> Unit = {},
    onCancelUpdateCheck: () -> Unit = {},
    onDismissUpdateFeedback: () -> Unit = {},
    isDebugBuild: Boolean = BuildConfig.DEBUG,
    serverEndpointState: DebugServerEndpointUiState? = null,
    onSaveServerUrl: (String) -> Unit = {},
    onResetServerUrl: () -> Unit = {},
    modifier: Modifier = Modifier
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
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            AppSubHeader(
                title = "Phiên bản dữ liệu",
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                when (state) {
                    DataVersionUiState.Loading -> item {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(Spacing.xxs)
                        )
                    }
                    DataVersionUiState.Empty -> item {
                        DataVersionEmptyCard()
                    }
                    DataVersionUiState.Error -> item {
                        AppRetryCard(
                            message = "Không đọc được bộ dữ liệu nền",
                            onRetry = onRetry
                        )
                    }
                    is DataVersionUiState.Success -> {
                        dataVersionSuccessItems(
                            state = state,
                            onCheckForUpdates = onCheckForUpdates,
                            onCancelUpdateCheck = onCancelUpdateCheck
                        )
                    }
                }

                if (isDebugBuild && serverEndpointState != null) {
                    item(key = "debug-server-endpoint-card") {
                        DebugServerEndpointCard(
                            currentBaseUrl = serverEndpointState.currentBaseUrl,
                            defaultBaseUrl = serverEndpointState.defaultBaseUrl,
                            errorMessage = serverEndpointState.errorMessage,
                            savedMessage = serverEndpointState.savedMessage,
                            saveLabel = "Lưu địa chỉ",
                            onSave = onSaveServerUrl,
                            onReset = onResetServerUrl
                        )
                    }
                }
            }
        }
    }
}

private fun LazyListScope.dataVersionSuccessItems(
    state: DataVersionUiState.Success,
    onCheckForUpdates: () -> Unit,
    onCancelUpdateCheck: () -> Unit
) {
    val isChecking = state.updateStatus is UpdateCheckStatus.Checking

    if (isChecking) {
        item(key = "checking-card") {
            UpdateCheckingCard(onCancel = onCancelUpdateCheck)
        }
    }

    if (state.updateStatus is UpdateCheckStatus.Error) {
        item(key = "error-card") {
            UpdateFailureCard(
                currentVersion = state.manifest.version,
                error = state.updateStatus,
                onRetry = onCheckForUpdates
            )
        }
    }

    item(key = "version-summary-card") {
        DataVersionSummaryCard(
            manifest = state.manifest,
            source = state.source
        )
    }

    item(key = "metadata-card") {
        DataVersionMetadataCard(
            manifest = state.manifest,
            source = state.source,
            shortSha256 = state.shortSha256,
            lastCheckedAtEpochMillis = state.lastCheckedAtEpochMillis
        )
    }

    item(key = "check-update-button") {
        Button(
            onClick = onCheckForUpdates,
            enabled = !isChecking,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Spacing.minTouchTarget)
        ) {
            Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = null,
                modifier = Modifier.padding(end = Spacing.xs)
            )
            Text("Kiểm tra cập nhật")
        }
    }
}

@Composable
private fun DataVersionEmptyCard() {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Text("Chưa có dữ liệu nền", style = MaterialTheme.typography.titleMedium)
            Text(
                "Quay lại mục Cài đặt và mở lại Phiên bản dữ liệu để tải lại.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun UpdateCheckingCard(onCancel: () -> Unit) {
    AppCard(
        selected = true,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Đang kiểm tra...",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                FilledTonalButton(
                    onClick = onCancel,
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                ) {
                    Text("Huỷ")
                }
            }
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Spacing.xxs)
            )
        }
    }
}

@Composable
private fun UpdateFailureCard(
    currentVersion: String,
    error: UpdateCheckStatus.Error,
    onRetry: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                    Text(
                        text = "Cập nhật thất bại",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = "Giữ nguyên bản v$currentVersion",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = error.detailMessage ?: error.reason.toUserMessage(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            OutlinedButton(
                onClick = onRetry,
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Spacing.minTouchTarget)
            ) {
                Text("Thử lại")
            }
        }
    }
}

@Composable
private fun DataVersionSummaryCard(
    manifest: DatasetManifest,
    source: ActiveDataSource
) {
    val numbers = remember { NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")) }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Phiên bản ${manifest.version}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ) {
                    Text(
                        text = formatActiveDataSourceLabel(source),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(
                            horizontal = Spacing.sm,
                            vertical = Spacing.xxs
                        )
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DatasetCountMetric(
                    value = numbers.format(manifest.counts.routes),
                    label = "Tuyến xe",
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(44.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                DatasetCountMetric(
                    value = numbers.format(manifest.counts.stops),
                    label = "Trạm dừng",
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = "${numbers.format(manifest.counts.directions)} Chiều tuyến · ${numbers.format(manifest.counts.stopVisits)} Lượt trạm",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun DatasetCountMetric(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DataVersionMetadataCard(
    manifest: DatasetManifest,
    source: ActiveDataSource,
    shortSha256: String?,
    lastCheckedAtEpochMillis: Long?
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            MetadataRow("Phát hành", formatReleasedAt(manifest.releasedAt))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            MetadataRow("Dung lượng", formatMegabytes(manifest.sizeBytes))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            MetadataRow("Kiểm tra gần nhất", formatLastChecked(lastCheckedAtEpochMillis))
            shortSha256?.let { shortHash ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val hashLabel = if (source is ActiveDataSource.Remote) {
                    "Mã SHA-256 (gói)"
                } else {
                    "Mã SHA-256"
                }
                MetadataRow(hashLabel, shortHash)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            MetadataRow(
                "Thu thập gốc",
                manifest.collectedAt?.takeUnless { it.isBlank() } ?: "Chưa rõ ngày thu thập gốc"
            )
        }
    }
}

@Composable
private fun MetadataRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.38f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.62f)
        )
    }
}

internal fun formatReleasedAt(
    raw: String,
    zoneId: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")
): String {
    return try {
        val instant = OffsetDateTime.parse(raw).toInstant()
        DATE_FORMATTER.format(instant.atZone(zoneId).toLocalDate())
    } catch (_: Exception) {
        raw.take(10)
    }
}

private fun formatMegabytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return "%.2f MB".format(Locale.ROOT, mb).replace('.', ',')
}

private fun formatLastChecked(epochMillis: Long?): String {
    if (epochMillis == null) return "Chưa kiểm tra"
    return formatVietnamDateTime(epochMillis)
}
