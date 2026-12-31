package com.travelgo.app.feature.fareguide.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppEmptyCard
import com.travelgo.app.core.designsystem.components.AppRetryCard
import com.travelgo.app.core.designsystem.components.AppSubHeader
import com.travelgo.app.core.designsystem.theme.Spacing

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
                AppRetryCard(
                    message = "Không tải được biểu giá từ bộ dữ liệu nền.",
                    onRetry = onRetry,
                    inCard = false
                )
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
                        GuideFilterRow(
                            activeFilter = activeFilter,
                            onSelectFilter = { activeFilter = it }
                        )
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
                            FareTiersSection(
                                summary = summary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.md)
                            )
                        }
                    }

                    if (activeFilter == GuideSectionFilter.ALL || activeFilter == GuideSectionFilter.RIDING) {
                        item(key = "riding-guide") {
                            RidingGuideSection(
                                rules = rules,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.md)
                                    .testTag("fare-guide-riding-section")
                            )
                        }
                    }

                    if (activeFilter == GuideSectionFilter.ALL || activeFilter == GuideSectionFilter.APP) {
                        item(key = "app-tips") {
                            AppTipsSection(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.md)
                                    .testTag("fare-guide-app-section")
                            )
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
private fun GuideFilterRow(
    activeFilter: GuideSectionFilter,
    onSelectFilter: (GuideSectionFilter) -> Unit
) {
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
                onClick = { onSelectFilter(filter) },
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
