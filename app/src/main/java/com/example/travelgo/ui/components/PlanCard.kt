package com.example.travelgo.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.travelgo.domain.FormattedPlanFare
import com.example.travelgo.domain.Plan
import com.example.travelgo.domain.formatPlanDuration
import com.example.travelgo.domain.formatPlanFare
import com.example.travelgo.domain.formatPlanTransfers
import com.example.travelgo.domain.formatPlanWalk
import com.example.travelgo.domain.routeSummary
import com.example.travelgo.ui.theme.Spacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanCard(
    plan: Plan,
    routeNumbersById: Map<Int, String>,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onViewDetail: (() -> Unit)? = null,
    detailButtonTag: String? = null
) {
    val routeSummary = plan.routeSummary(routeNumbersById)
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val border = if (selected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    val formattedFare = formatPlanFare(plan.fare)

    Card(
        onClick = onClick,
        modifier = modifier.semantics { this.selected = selected },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        border = border
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = routeSummary,
                    style = MaterialTheme.typography.titleMedium,
                    color = contentColor,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Phương án đang chọn",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = Spacing.xs)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
            ) {
                Text(
                    text = formatPlanDuration(plan.totalSeconds),
                    style = MaterialTheme.typography.titleMedium,
                    color = contentColor
                )
                Text(
                    text = formatPlanTransfers(plan.transferCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selected) contentColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = formatPlanWalk(plan.walkMeters),
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) contentColor else MaterialTheme.colorScheme.onSurfaceVariant
            )

            PlanFareText(
                fare = formattedFare,
                contentColor = contentColor,
                mutedColor = if (selected) contentColor else MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (onViewDetail != null) {
                TextButton(
                    onClick = onViewDetail,
                    modifier = Modifier
                        .heightIn(min = Spacing.minTouchTarget)
                        .let { base ->
                            if (detailButtonTag != null) base.testTag(detailButtonTag) else base
                        }
                ) {
                    Text("Xem chi tiết")
                }
            }
        }
    }
}

@Composable
fun PlanFareText(
    fare: FormattedPlanFare,
    contentColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier
) {
    when (fare) {
        is FormattedPlanFare.Normal -> {
            Text(
                text = "Giá vé · ${fare.text}",
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor,
                modifier = modifier
            )
        }
        is FormattedPlanFare.Missing -> {
            Text(
                text = fare.text,
                style = MaterialTheme.typography.bodyMedium,
                color = mutedColor,
                modifier = modifier
            )
        }
        is FormattedPlanFare.Conflict -> {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = modifier
            ) {
                Text(
                    text = fare.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(
                        horizontal = Spacing.xs,
                        vertical = Spacing.xxs
                    )
                )
            }
        }
    }
}
