package com.travelgo.app.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.theme.Spacing

@Composable
fun MapPreviewOpenButton(
    onClick: () -> Unit,
    buttonTag: String,
    modifier: Modifier = Modifier,
    containerAlpha: Float = 0.94f,
    verticalPadding: Dp = Spacing.xs,
    expandTouchTarget: Boolean = false
) {
    val containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = containerAlpha)
    if (expandTouchTarget) {
        Box(
            modifier = modifier
                .heightIn(min = Spacing.minTouchTarget)
                .clickable(onClick = onClick)
                .padding(top = Spacing.xs, end = Spacing.xs),
            contentAlignment = Alignment.TopEnd
        ) {
            Surface(
                shape = CircleShape,
                color = containerColor,
                contentColor = MaterialTheme.colorScheme.primary,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 2.dp,
                modifier = Modifier.testTag(buttonTag)
            ) {
                MapPreviewOpenButtonLabel(verticalPadding = verticalPadding)
            }
        }
    } else {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = containerColor,
            contentColor = MaterialTheme.colorScheme.primary,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 2.dp,
            modifier = modifier
                .padding(Spacing.xs)
                .testTag(buttonTag)
        ) {
            MapPreviewOpenButtonLabel(verticalPadding = verticalPadding)
        }
    }
}

@Composable
private fun MapPreviewOpenButtonLabel(verticalPadding: Dp) {
    Row(
        modifier = Modifier.padding(
            horizontal = Spacing.sm,
            vertical = verticalPadding
        ),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Mở bản đồ",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Icon(
            imageVector = Icons.Outlined.NorthEast,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(14.dp)
        )
    }
}
