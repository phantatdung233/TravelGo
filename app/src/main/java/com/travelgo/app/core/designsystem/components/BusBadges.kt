package com.travelgo.app.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.theme.Spacing

@Composable
fun RouteBadgePill(
    label: String,
    modifier: Modifier = Modifier,
    useTertiary: Boolean = false,
    useTertiaryContainer: Boolean = false,
    usePrimaryContainer: Boolean = false,
    useSecondary: Boolean = false,
    useSecondaryContainer: Boolean = false,
    showBusIcon: Boolean = true
) {
    val container = when {
        useTertiaryContainer -> MaterialTheme.colorScheme.tertiaryContainer
        useTertiary -> MaterialTheme.colorScheme.tertiary
        usePrimaryContainer -> MaterialTheme.colorScheme.primaryContainer
        useSecondary -> MaterialTheme.colorScheme.secondary
        useSecondaryContainer -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.primary
    }
    val content = when {
        useTertiaryContainer -> MaterialTheme.colorScheme.onTertiaryContainer
        useTertiary -> MaterialTheme.colorScheme.onTertiary
        usePrimaryContainer -> MaterialTheme.colorScheme.onPrimaryContainer
        useSecondary -> MaterialTheme.colorScheme.onSecondary
        useSecondaryContainer -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onPrimary
    }
    Surface(
        modifier = modifier,
        color = container,
        contentColor = content,
        shape = CircleShape
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxs, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showBusIcon) {
                Icon(
                    imageVector = Icons.Outlined.DirectionsBus,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun FarePill(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
