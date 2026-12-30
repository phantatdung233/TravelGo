package com.example.travelgo.ui.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Copyright
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.ActiveDataSource
import com.example.travelgo.domain.DataUpdateFailureReason
import com.example.travelgo.domain.ThemeMode
import com.example.travelgo.domain.formatActiveDataSourceLabel
import com.example.travelgo.ui.components.StitchCard
import com.example.travelgo.ui.components.StitchDialog
import com.example.travelgo.ui.components.StitchHeader
import com.example.travelgo.ui.components.StitchSubHeader
import com.example.travelgo.ui.theme.Spacing
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val DATETIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm · dd/MM/yyyy")

internal fun formatVietnamDateTime(epochMillis: Long): String =
    DATETIME_FORMATTER.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

fun ThemeMode.displayLabel(): String = when (this) {
    ThemeMode.SYSTEM -> "Theo hệ thống"
    ThemeMode.LIGHT -> "Sáng"
    ThemeMode.DARK -> "Tối"
}

private data class SettingsInfoDialog(
    val icon: ImageVector,
    val title: String,
    val message: String
)

private fun ThemeMode.icon(): ImageVector = when (this) {
    ThemeMode.SYSTEM -> Icons.Outlined.BrightnessAuto
    ThemeMode.LIGHT -> Icons.Outlined.LightMode
    ThemeMode.DARK -> Icons.Outlined.DarkMode
}

@Composable
fun MoreScreen(
    onDataVersion: () -> Unit,
    onFavorites: () -> Unit = {},
    onSearchHistory: () -> Unit = {},
    onFareGuide: () -> Unit = {},
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {},
    datasetSummary: String = "118 tuyến, 4.279 trạm",
    datasetVersion: String = "v1.0.0"
) {
    var information by remember { mutableStateOf<SettingsInfoDialog?>(null) }
    var showThemeDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        StitchHeader {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cài đặt",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("settings-list"),
            contentPadding = PaddingValues(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            item(key = "offline-data-card") {
                StitchCard(
                    onClick = onDataVersion,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings-data-version")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Spacing.md),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(44.dp),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Storage,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Dữ liệu tuyến ngoại tuyến",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = datasetSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ) {
                            Text(
                                text = datasetVersion,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(
                                    horizontal = Spacing.xs,
                                    vertical = Spacing.xxs
                                )
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            item(key = "shortcuts-card") {
                StitchCard(modifier = Modifier.fillMaxWidth()) {
                    SettingsRow(
                        icon = Icons.Outlined.Bookmarks,
                        iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                        title = "Địa điểm yêu thích",
                        subtitle = "Nhà, nơi làm và trạm đã lưu",
                        onClick = onFavorites,
                        modifier = Modifier.testTag("settings-favorites")
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow(
                        icon = Icons.Outlined.History,
                        iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
                        iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                        title = "Lịch sử tìm đường",
                        onClick = onSearchHistory,
                        modifier = Modifier.testTag("settings-search-history")
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow(
                        icon = Icons.Outlined.ConfirmationNumber,
                        iconContainer = MaterialTheme.colorScheme.surfaceContainerHigh,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Giá vé & hướng dẫn đi buýt",
                        onClick = onFareGuide,
                        modifier = Modifier.testTag("settings-fare-guide")
                    )
                }
            }

            item(key = "preferences-and-info-card") {
                StitchCard(modifier = Modifier.fillMaxWidth()) {
                    SettingsRow(
                        icon = Icons.Outlined.Contrast,
                        iconContainer = MaterialTheme.colorScheme.surfaceContainer,
                        iconTint = MaterialTheme.colorScheme.onSurface,
                        title = "Giao diện",
                        trailingValue = themeMode.displayLabel(),
                        showChevron = false,
                        onClick = { showThemeDialog = true },
                        modifier = Modifier.testTag("settings-theme")
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow(
                        icon = Icons.Outlined.Info,
                        iconContainer = MaterialTheme.colorScheme.surfaceContainer,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        title = "Giới thiệu TravelGo",
                        onClick = {
                            information = SettingsInfoDialog(
                                icon = Icons.Outlined.DirectionsBus,
                                title = "Giới thiệu TravelGo",
                                message = "Ứng dụng tra cứu giao thông công cộng TravelGo. Bản đồ và dữ liệu địa chỉ từ © OpenStreetMap contributors."
                            )
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow(
                        icon = Icons.Outlined.Storage,
                        iconContainer = MaterialTheme.colorScheme.surfaceContainer,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        title = "Nguồn dữ liệu",
                        onClick = {
                            information = SettingsInfoDialog(
                                icon = Icons.Outlined.Storage,
                                title = "Nguồn dữ liệu",
                                message = "Bộ dữ liệu nền ($datasetSummary) được đóng gói sẵn trong ứng dụng để tra cứu ngoại tuyến."
                            )
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow(
                        icon = Icons.Outlined.Copyright,
                        iconContainer = MaterialTheme.colorScheme.surfaceContainer,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        title = "Ghi công OpenStreetMap",
                        subtitle = "© OpenStreetMap contributors",
                        onClick = {
                            information = SettingsInfoDialog(
                                icon = Icons.Outlined.Copyright,
                                title = "Ghi công OpenStreetMap",
                                message = "© OpenStreetMap contributors · https://www.openstreetmap.org/copyright"
                            )
                        }
                    )
                }
            }

            item(key = "footer") {
                Text(
                    text = "TravelGo $datasetVersion - Dữ liệu bản đồ © OpenStreetMap contributors",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Spacing.xs)
                )
            }
        }
    }

    if (showThemeDialog) {
        StitchDialog(
            title = "Chọn giao diện",
            icon = Icons.Outlined.Contrast,
            onDismiss = { showThemeDialog = false },
            confirmLabel = "Đóng",
            onConfirm = { showThemeDialog = false }
        ) {
            ThemeMode.entries.forEach { mode ->
                val isSelected = themeMode == mode
                Surface(
                    onClick = {
                        onThemeModeChange(mode)
                        showThemeDialog = false
                    },
                    shape = MaterialTheme.shapes.large,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Spacing.minTouchTarget)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Icon(
                            imageVector = mode.icon(),
                            contentDescription = null,
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = mode.displayLabel(),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    information?.let { info ->
        StitchDialog(
            title = info.title,
            icon = info.icon,
            onDismiss = { information = null },
            confirmLabel = "Đóng",
            onConfirm = { information = null }
        ) {
            Text(
                text = info.message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    iconContainer: Color,
    iconTint: Color,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailingValue: String? = null,
    showChevron: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Spacing.minTouchTarget)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = MaterialTheme.shapes.medium,
            color = iconContainer,
            contentColor = iconTint
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailingValue != null) {
            Text(
                text = trailingValue,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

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
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        val isChecking = (state as? DataVersionUiState.Success)?.updateStatus is UpdateCheckStatus.Checking
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            StitchSubHeader(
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
                        StitchCard(modifier = Modifier.fillMaxWidth()) {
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
                    DataVersionUiState.Error -> item {
                        StitchCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(Spacing.md),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Text(
                                    "Không đọc được bộ dữ liệu nền",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                TextButton(onClick = onRetry) { Text("Thử lại") }
                            }
                        }
                    }
                    is DataVersionUiState.Success -> {
                        val manifest = state.manifest
                        val numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"))

                        if (isChecking) {
                            item(key = "checking-card") {
                                StitchCard(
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
                                                onClick = onCancelUpdateCheck,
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
                        }

                        if (state.updateStatus is UpdateCheckStatus.Error) {
                            item(key = "error-card") {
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
                                                    text = "Giữ nguyên bản v${manifest.version}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                                Text(
                                                    text = updateFailureMessage(state.updateStatus.reason),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = onCheckForUpdates,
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
                        }

                        item(key = "version-summary-card") {
                            StitchCard(modifier = Modifier.fillMaxWidth()) {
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
                                                text = formatActiveDataSourceLabel(state.source),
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
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                                        ) {
                                            Text(
                                                text = numbers.format(manifest.counts.routes),
                                                style = MaterialTheme.typography.headlineSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "Tuyến xe",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(44.dp)
                                                .background(MaterialTheme.colorScheme.outlineVariant)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                                        ) {
                                            Text(
                                                text = numbers.format(manifest.counts.stops),
                                                style = MaterialTheme.typography.headlineSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "Trạm dừng",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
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

                        item(key = "metadata-card") {
                            StitchCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    MetadataRow("Phát hành", formatReleasedAt(manifest.releasedAt))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    MetadataRow("Dung lượng", formatMegabytes(manifest.sizeBytes))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    MetadataRow(
                                        "Kiểm tra gần nhất",
                                        formatLastChecked(state.lastCheckedAtEpochMillis)
                                    )
                                    state.shortSha256?.let { shortHash ->
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        val hashLabel = if (state.source is ActiveDataSource.Remote) {
                                            "Mã SHA-256 (gói)"
                                        } else {
                                            "Mã SHA-256"
                                        }
                                        MetadataRow(hashLabel, shortHash)
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    MetadataRow(
                                        "Thu thập gốc",
                                        manifest.collectedAt?.takeUnless { it.isBlank() }
                                            ?: "Chưa rõ ngày thu thập gốc"
                                    )
                                }
                            }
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
                }

                item(key = "osm-footer") {
                    Text(
                        text = "© OpenStreetMap contributors",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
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

private fun formatReleasedAt(raw: String): String {
    return try {
        val instant = Instant.parse(raw)
        DATE_FORMATTER.format(instant.atZone(ZoneId.systemDefault()).toLocalDate())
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

private fun updateFailureMessage(reason: DataUpdateFailureReason): String = when (reason) {
    DataUpdateFailureReason.NETWORK_OR_TIMEOUT ->
        "Không thể kiểm tra cập nhật do mất mạng hoặc quá thời gian chờ."
    DataUpdateFailureReason.INVALID_METADATA ->
        "Thông tin phiên bản dữ liệu trên máy chủ không hợp lệ."
    DataUpdateFailureReason.DOWNLOAD_FAILED ->
        "Không tải được gói dữ liệu mới."
    DataUpdateFailureReason.CHECKSUM_MISMATCH ->
        "Mã kiểm tra SHA-256 không khớp. Đã từ chối gói mới."
    DataUpdateFailureReason.EXTRACT_FAILED ->
        "Gói nén dữ liệu bị lỗi khi giải nén."
    DataUpdateFailureReason.VALIDATION_FAILED ->
        "Gói dữ liệu mới thiếu tệp hoặc không hợp lệ."
    DataUpdateFailureReason.ACTIVATION_FAILED ->
        "Không thể chuyển sang bản dữ liệu mới."
}
