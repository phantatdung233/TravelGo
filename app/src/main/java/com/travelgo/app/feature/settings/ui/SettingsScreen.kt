package com.travelgo.app.feature.settings.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppDialog
import com.travelgo.app.core.designsystem.components.AppHeader
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.DataUpdateSummary
import com.travelgo.app.core.model.ThemeMode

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
fun SettingsScreen(
    onDataVersion: () -> Unit,
    onFavorites: () -> Unit = {},
    onSearchHistory: () -> Unit = {},
    onFareGuide: () -> Unit = {},
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {},
    dataVersionSummary: DataUpdateSummary = DataUpdateSummary(
        version = "1.0.0",
        datasetSummary = "118 tuyến, 4.279 trạm"
    ),
    modifier: Modifier = Modifier
) {
    var information by remember { mutableStateOf<SettingsInfoDialog?>(null) }
    var showThemeDialog by remember { mutableStateOf(false) }

    val datasetSummaryText = dataVersionSummary.datasetSummary ?: "Đang tải dữ liệu nền..."
    val datasetVersionText = dataVersionSummary.version?.let { "v$it" } ?: "—"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        AppHeader {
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
                AppCard(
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
                                text = datasetSummaryText,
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
                                text = datasetVersionText,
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
                AppCard(modifier = Modifier.fillMaxWidth()) {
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
                AppCard(modifier = Modifier.fillMaxWidth()) {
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
                                message = "Bộ dữ liệu nền ($datasetSummaryText) được đồng bộ từ máy chủ TravelGo và lưu cục bộ để tra cứu ngoại tuyến."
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
                    text = "TravelGo $datasetVersionText - Dữ liệu bản đồ © OpenStreetMap contributors",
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
        AppDialog(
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
        AppDialog(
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
