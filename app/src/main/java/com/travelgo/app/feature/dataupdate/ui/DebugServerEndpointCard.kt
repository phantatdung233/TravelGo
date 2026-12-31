package com.travelgo.app.feature.dataupdate.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.components.rememberKeyboardDismissController
import com.travelgo.app.core.designsystem.theme.Spacing

@Composable
internal fun DebugServerEndpointCard(
    currentBaseUrl: String,
    defaultBaseUrl: String,
    errorMessage: String?,
    saveLabel: String,
    onSave: (String) -> Unit,
    onReset: () -> Unit,
    savedMessage: String? = null,
    modifier: Modifier = Modifier
) {
    var urlDraft by rememberSaveable(currentBaseUrl) { mutableStateOf(currentBaseUrl) }
    val keyboardDismiss = rememberKeyboardDismissController()

    AppCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("debug-server-card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Dns,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Địa chỉ máy chủ (Debug)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            OutlinedTextField(
                value = urlDraft,
                onValueChange = { urlDraft = it },
                singleLine = true,
                isError = errorMessage != null,
                placeholder = {
                    Text(
                        text = defaultBaseUrl.ifBlank { "http://10.0.2.2:3001" },
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                supportingText = {
                    when {
                        errorMessage != null -> Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.error
                        )
                        savedMessage != null -> Text(
                            text = savedMessage,
                            color = MaterialTheme.colorScheme.primary
                        )
                        defaultBaseUrl.isNotBlank() -> Text(
                            text = "Mặc định: $defaultBaseUrl",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        keyboardDismiss.dismiss()
                        onSave(urlDraft)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("debug-server-url-input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                OutlinedButton(
                    onClick = {
                        keyboardDismiss.dismiss()
                        urlDraft = defaultBaseUrl
                        onReset()
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Spacing.minTouchTarget)
                        .testTag("debug-server-url-reset")
                ) {
                    Text("Mặc định")
                }
                FilledTonalButton(
                    onClick = {
                        keyboardDismiss.dismiss()
                        onSave(urlDraft)
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1.3f)
                        .heightIn(min = Spacing.minTouchTarget)
                        .testTag("debug-server-url-save")
                ) {
                    Text(saveLabel)
                }
            }
        }
    }
}
