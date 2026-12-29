package com.example.travelgo.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.travelgo.domain.FareTierSummary
import com.example.travelgo.domain.formatFare
import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.ui.components.FarePill
import com.example.travelgo.ui.components.StitchCard
import com.example.travelgo.ui.components.StitchEmptyCard
import com.example.travelgo.ui.components.StitchSubHeader
import com.example.travelgo.ui.theme.Spacing
import kotlin.math.roundToInt

@Composable
fun FareGuideScreen(
    state: FareGuideUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        StitchSubHeader(
            title = "Giá vé & hướng dẫn đi buýt",
            onBack = onBack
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
                    StitchEmptyCard(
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
                val config = summary.config
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("fare-guide-list"),
                    contentPadding = PaddingValues(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    item(key = "fare-tiers") {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Text(
                                text = "Biểu giá trong bộ dữ liệu nền (${summary.totalRoutes} tuyến)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            StitchCard(modifier = Modifier.fillMaxWidth()) {
                                FareTierRow(
                                    title = "Tuyến có trợ giá",
                                    subtitle = "${summary.subsidized.routeCount} tuyến phổ thông · tham gia tìm đường",
                                    tier = summary.subsidized
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                FareTierRow(
                                    title = "Tuyến không trợ giá",
                                    subtitle = "${summary.nonSubsidizedRegular.routeCount} tuyến phổ thông · sân bay / liên tỉnh",
                                    tier = summary.nonSubsidizedRegular
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                FareTierRow(
                                    title = "VinBus",
                                    subtitle = "${summary.vinBus.routeCount} tuyến xe buýt điện",
                                    tier = summary.vinBus
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                FareTierRow(
                                    title = "Tuyến đặc biệt",
                                    subtitle = "${summary.special.routeCount} tuyến (buýt sông, phà, du lịch) · chỉ tra cứu",
                                    tier = summary.special
                                )
                            }
                        }
                    }

                    item(key = "riding-guide") {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Text(
                                text = "Hướng dẫn đi xe buýt TP.HCM",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            StitchCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(Spacing.md),
                                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                                ) {
                                    GuideStep(
                                        step = "1. Đứng đúng chiều tuyến",
                                        detail = "Kiểm tra chiều tuyến và tên trạm cuối trước khi vẫy xe để tránh đi ngược chiều."
                                    )
                                    GuideStep(
                                        step = "2. Chuẩn bị tiền lẻ hoặc vé tập",
                                        detail = "Hầu hết tuyến trợ giá thu vé tiền mặt khi lên xe; một số tuyến có máy quét thẻ hoặc thanh toán không tiền mặt."
                                    )
                                    GuideStep(
                                        step = "3. Nhấn chuông trước khi tới trạm",
                                        detail = "Theo dõi danh sách trạm trên màn hình chi tiết phương án và nhấn nút báo dừng trước trạm cần xuống."
                                    )
                                    GuideStep(
                                        step = "4. Chuyển tuyến tối đa ${config.maxTransfers} lần",
                                        detail = "TravelGo đề xuất lộ trình tối đa ${config.maxTransfers} lần chuyển tuyến với quãng đi bộ chuyển tuyến tối đa ${config.maxTransferWalkMeters} m."
                                    )
                                }
                            }
                        }
                    }

                    item(key = "estimation-rules") {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Text(
                                text = "Cách TravelGo ước tính thời gian",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            StitchCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(Spacing.md),
                                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                                ) {
                                    Text(
                                        text = "Tốc độ xe buýt ước tính trung bình: ${config.speedKmh.roundToInt()} km/h.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Thời gian chờ mặc định khi thiếu giãn cách: ${config.defaultWaitMinutes} phút.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Khoảng cách đi bộ tối đa từ điểm đi/đến tới trạm lên xuống: ${config.maxEndWalkMeters} m (tính theo đường đi bộ thực tế).",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FareTierRow(
    title: String,
    subtitle: String,
    tier: FareTierSummary
) {
    val rangeText = when {
        tier.minFareVnd == null || tier.maxFareVnd == null -> "Chưa rõ giá"
        tier.minFareVnd == tier.maxFareVnd -> formatFare(FareStatus.Normal(tier.minFareVnd))
        else -> "${formatFare(FareStatus.Normal(tier.minFareVnd))} – ${formatFare(FareStatus.Normal(tier.maxFareVnd))}"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        FarePill(text = rangeText)
    }
}

@Composable
private fun GuideStep(step: String, detail: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Text(
            text = step,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
