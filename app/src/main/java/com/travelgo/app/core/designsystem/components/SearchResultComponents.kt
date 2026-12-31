package com.travelgo.app.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.AddressSearchState
import com.travelgo.app.core.model.toInlineHintMessage

@Composable
fun SearchSectionHeader(
    title: String,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = Spacing.md, end = Spacing.md, top = Spacing.sm, bottom = Spacing.xxs)
            .testTag("$tagPrefix-$title")
    )
}

@Composable
fun AddressSearchLoadingRow(
    testTag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Spacing.minTouchTarget)
            .padding(horizontal = Spacing.md, vertical = Spacing.xs)
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp
        )
        Text(
            text = "Đang tìm địa chỉ...",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun SearchEmptyWithAddressHint(
    emptyMessage: String,
    addressSearchState: AddressSearchState,
    modifier: Modifier = Modifier,
    messageStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    hintStyle: TextStyle = MaterialTheme.typography.bodyMedium
) {
    Column(
        modifier = modifier.padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
    ) {
        Text(
            text = emptyMessage,
            style = messageStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (addressSearchState is AddressSearchState.Error) {
            Text(
                text = addressSearchState.kind.toInlineHintMessage(),
                style = hintStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
