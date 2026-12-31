package com.travelgo.app.feature.fareguide.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Commute
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TransferWithinAStation
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.AppEmptyCard
import com.travelgo.app.core.designsystem.components.AppSubHeader
import com.travelgo.app.core.designsystem.components.FarePill
import com.travelgo.app.core.designsystem.theme.FavoriteYellow
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.formatFare
import com.travelgo.app.feature.fareguide.domain.FareGuideRoutingRules
import com.travelgo.app.feature.fareguide.domain.FareGuideSummary
import com.travelgo.app.feature.fareguide.domain.FareTierSummary
import kotlin.math.roundToInt

private enum class GuideSectionFilter(
    val label: String,
    val tag: String
) {
    ALL("Tất cả", "fare-guide-filter-all"),
    FARES("Giá vé", "fare-guide-filter-fares"),
    RIDING("Đi buýt", "fare-guide-filter-riding"),
    APP("Tính năng", "fare-guide-filter-app")
}

@Composable
fun FareGuideScreen(
    state: FareGuideUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val success = state as? FareGuideUiState.Success
    var activeFilter by rememberSaveable { mutableStateOf(GuideSectionFilter.ALL) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        AppSubHeader(
            title = "Hướng dẫn sử dụng",
            onBack = onBack,
            bottomContent = if (success != null) {
                {
                    Text(
                        text = "Cẩm nang xe buýt TP.HCM · ${success.summary.totalRoutes} tuyến",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.90f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = Spacing.xxs)
                    )
                }
            } else {
                null
            }
        )

        when (state) {
            FareGuideUiState.Loading -> {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(Spacing.xxs)
                        .testTag("fare-guide-loading")
                )
            }
            FareGuideUiState.Empty -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(Spacing.md)
                ) {
                    AppEmptyCard(
                        icon = Icons.Outlined.ConfirmationNumber,
                        title = "Chưa có dữ liệu biểu giá",
                        subtitle = "Không tìm thấy thông tin tuyến trên bộ dữ liệu nền."
                    )
                }
            }
            FareGuideUiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Text(
                        text = "Không tải được biểu giá từ bộ dữ liệu nền.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = onRetry) { Text("Thử lại") }
                }
            }
            is FareGuideUiState.Success -> {
                val summary = state.summary
                val rules = summary.routingRules
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("fare-guide-list"),
                    contentPadding = PaddingValues(vertical = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    item(key = "filter-chips") {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("fare-guide-filter-row"),
                            contentPadding = PaddingValues(horizontal = Spacing.md),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            items(GuideSectionFilter.entries, key = { it.name }) { filter ->
                                val isSelected = activeFilter == filter
                                Surface(
                                    onClick = { activeFilter = filter },
                                    shape = CircleShape,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLowest
                                    },
                                    contentColor = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    border = if (isSelected) {
                                        null
                                    } else {
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 40.dp)
                                        .semantics(mergeDescendants = true) {
                                            this.selected = isSelected
                                        }
                                        .testTag(filter.tag)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(
                                            horizontal = Spacing.md,
                                            vertical = Spacing.xs
                                        )
                                    ) {
                                        Text(
                                            text = filter.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (activeFilter == GuideSectionFilter.ALL || activeFilter == GuideSectionFilter.FARES) {
                        item(key = "quick-overview") {
                            QuickOverviewStrip(
                                summary = summary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.md)
                                    .testTag("fare-guide-overview")
                            )
                        }

                        item(key = "fare-tiers") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.md),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                GuideSectionHeader(
                                    title = "Biểu giá vé xe buýt",
                                    badgeText = "${summary.totalRoutes} tuyến"
                                )
                                AppCard(modifier = Modifier.fillMaxWidth()) {
                                    FareTierRow(
                                        icon = Icons.Outlined.DirectionsBus,
                                        iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        title = "Tuyến có trợ giá",
                                        subtitle = "${summary.subsidized.routeCount} tuyến phổ thông",
                                        tier = summary.subsidized
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    FareTierRow(
                                        icon = Icons.Outlined.Commute,
                                        iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
                                        iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        title = "Tuyến không trợ giá",
                                        subtitle = "${summary.nonSubsidized.routeCount} tuyến sân bay · liên tỉnh",
                                        tier = summary.nonSubsidized
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    FareTierRow(
                                        icon = Icons.Outlined.Bolt,
                                        iconContainer = MaterialTheme.colorScheme.primaryContainer,
                                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        title = "VinBus",
                                        subtitle = "${summary.vinBus.routeCount} tuyến xe buýt điện",
                                        tier = summary.vinBus
                                    )
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(
                                                    horizontal = Spacing.md,
                                                    vertical = Spacing.sm
                                                ),
                                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Info,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Học sinh, sinh viên có thể dùng vé tập trợ giá hoặc xuất trình thẻ theo quy định từng tuyến.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (activeFilter == GuideSectionFilter.ALL || activeFilter == GuideSectionFilter.RIDING) {
                        item(key = "riding-guide") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.md)
                                    .testTag("fare-guide-riding-section"),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                GuideSectionHeader(
                                    title = "4 bước đi xe buýt dễ dàng",
                                    badgeText = "TP.HCM"
                                )
                                AppCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(Spacing.md),
                                        verticalArrangement = Arrangement.spacedBy(0.dp)
                                    ) {
                                        val steps = listOf(
                                            "Đứng đúng chiều tuyến" to
                                                "Kiểm tra chiều đi/về và tên trạm cuối trước khi vẫy xe để tránh lên nhầm chiều.",
                                            "Chuẩn bị tiền lẻ hoặc thẻ" to
                                                "Đa số tuyến trợ giá thu tiền mặt khi lên xe; VinBus và nhiều tuyến hỗ trợ quẹt thẻ/QR.",
                                            "Theo dõi trạm & nhấn chuông" to
                                                "Mở chi tiết phương án để xem các trạm sắp qua và nhấn nút báo dừng trước trạm cần xuống.",
                                            "Chuyển tuyến tối đa ${rules.maxTransfers} lần" to
                                                "TravelGo đề xuất lộ trình tối đa ${rules.maxTransfers} lần chuyển tuyến với quãng đi bộ chuyển trạm tối đa ${rules.maxTransferWalkMeters} m."
                                        )
                                        steps.forEachIndexed { index, (title, detail) ->
                                            GuideTimelineStep(
                                                number = index + 1,
                                                title = title,
                                                detail = detail,
                                                isFirst = index == 0,
                                                isLast = index == steps.lastIndex
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (activeFilter == GuideSectionFilter.ALL || activeFilter == GuideSectionFilter.APP) {
                        item(key = "app-tips") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.md)
                                    .testTag("fare-guide-app-section"),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                GuideSectionHeader(
                                    title = "Mẹo dùng TravelGo hiệu quả",
                                    badgeText = "Ứng dụng"
                                )
                                AppCard(modifier = Modifier.fillMaxWidth()) {
                                    AppFeatureTipRow(
                                        icon = Icons.Outlined.Directions,
                                        iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        title = "Tìm đường nhanh & chủ động",
                                        detail = "Chọn điểm từ vị trí hiện tại, trạm đã lưu hoặc tìm địa chỉ; tuỳ chọn tối đa 1–3 tuyến trước khi tìm."
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    AppFeatureTipRow(
                                        icon = Icons.Outlined.Map,
                                        iconContainer = MaterialTheme.colorScheme.primaryContainer,
                                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        title = "Xem bản đồ 2 chiều trực quan",
                                        detail = "Chạm trạm để xem tuyến đi qua; khi mở bản đồ tuyến có thể xem chiều đi (xanh dương), chiều về (vàng) hoặc cả hai."
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    AppFeatureTipRow(
                                        icon = Icons.Filled.Bookmark,
                                        iconContainer = MaterialTheme.colorScheme.surfaceContainerLow,
                                        iconTint = FavoriteYellow,
                                        title = "Lưu trạm & tuyến quen thuộc",
                                        detail = "Nhấn biểu tượng lưu để xem nhanh trong tab Yêu thích và mục Gần đây ở Trang chủ."
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    AppFeatureTipRow(
                                        icon = Icons.Outlined.OfflinePin,
                                        iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        title = "Tra cứu mượt ngay cả khi ngoại tuyến",
                                        detail = "Dữ liệu tuyến và trạm nằm sẵn trên máy; chỉ cần mạng khi tải nền bản đồ và tìm địa chỉ mới."
                                    )
                                }
                            }
                        }

                        item(key = "estimation-rules") {
                            EstimationRulesSection(
                                rules = rules,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.md)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickOverviewStrip(
    summary: FareGuideSummary,
    modifier: Modifier = Modifier
) {
    val minFare = listOfNotNull(
        summary.subsidized.minFareVnd,
        summary.nonSubsidized.minFareVnd,
        summary.vinBus.minFareVnd
    ).minOrNull()

    AppCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OverviewStatItem(
                icon = Icons.Outlined.DirectionsBus,
                iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                value = "${summary.totalRoutes} tuyến",
                label = "Tại TP.HCM",
                modifier = Modifier.weight(1f)
            )
            VerticalDivider(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(vertical = Spacing.xxs),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            OverviewStatItem(
                icon = Icons.Outlined.ConfirmationNumber,
                iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
                iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                value = if (minFare != null) "Từ ${formatFare(minFare)}" else "Đang cập nhật",
                label = "Vé phổ thông",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun OverviewStatItem(
    icon: ImageVector,
    iconContainer: Color,
    iconTint: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(horizontal = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(36.dp),
            shape = MaterialTheme.shapes.medium,
            color = iconContainer,
            contentColor = iconTint
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GuideSectionHeader(
    title: String,
    badgeText: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 3.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FareTierRow(
    icon: ImageVector,
    iconContainer: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    tier: FareTierSummary
) {
    val rangeText = when {
        tier.minFareVnd == null || tier.maxFareVnd == null -> "Chưa có tuyến"
        tier.minFareVnd == tier.maxFareVnd -> formatFare(tier.minFareVnd)
        else -> "${formatFare(tier.minFareVnd)} – ${formatFare(tier.maxFareVnd)}"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(38.dp),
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
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = Spacing.xs)
                )
                FarePill(text = rangeText)
            }
        }
    }
}

@Composable
private fun GuideTimelineStep(
    number: Int,
    title: String,
    detail: String,
    isFirst: Boolean,
    isLast: Boolean
) {
    val lineColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Box(
            modifier = Modifier
                .width(28.dp)
                .fillMaxHeight()
                .drawBehind {
                    val strokePx = 2.dp.toPx()
                    val cx = size.width / 2f
                    val badgeCenterY = 14.dp.toPx()
                    if (!isFirst) {
                        drawLine(
                            color = lineColor,
                            start = Offset(cx, 0f),
                            end = Offset(cx, badgeCenterY),
                            strokeWidth = strokePx
                        )
                    }
                    if (!isLast) {
                        drawLine(
                            color = lineColor,
                            start = Offset(cx, badgeCenterY),
                            end = Offset(cx, size.height),
                            strokeWidth = strokePx
                        )
                    }
                },
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                modifier = Modifier.size(28.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = number.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (isLast) 0.dp else Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AppFeatureTipRow(
    icon: ImageVector,
    iconContainer: Color,
    iconTint: Color,
    title: String,
    detail: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(38.dp),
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
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EstimationRulesSection(
    rules: FareGuideRoutingRules,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        GuideSectionHeader(
            title = "Cách TravelGo ước tính lộ trình",
            badgeText = "Thuật toán"
        )
        AppCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    MetricChipCard(
                        icon = Icons.Outlined.Speed,
                        value = "${rules.speedKmh.roundToInt()} km/h",
                        label = "Tốc độ buýt",
                        modifier = Modifier.weight(1f)
                    )
                    MetricChipCard(
                        icon = Icons.AutoMirrored.Outlined.DirectionsWalk,
                        value = "≤ ${rules.maxEndWalkMeters} m",
                        label = "Tới trạm",
                        modifier = Modifier.weight(1f)
                    )
                    MetricChipCard(
                        icon = Icons.Outlined.TransferWithinAStation,
                        value = "≤ ${rules.maxTransferWalkMeters} m",
                        label = "Đổi tuyến",
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Khoảng cách đi bộ từ điểm đi/đến tới trạm lên xuống và giữa các trạm chuyển tuyến được tính theo đường đi bộ thực tế.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MetricChipCard(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.xs, vertical = Spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
