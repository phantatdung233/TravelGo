package com.travelgo.app.feature.dataupdate.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.components.AppCard
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.model.DataUpdateFailureReason

@Composable
fun InitialSyncScreen(
    state: InitialSyncUiState,
    onRetry: () -> Unit,
    onUpdateServerUrl: (String) -> Unit = {},
    onResetServerUrl: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg, vertical = Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.lg, Alignment.CenterVertically)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Surface(
                    modifier = Modifier.size(72.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.DirectionsBus,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    text = "TravelGo",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Tra cứu và tìm đường xe buýt TP.HCM",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            when (val status = state.status) {
                InitialSyncStatus.Checking,
                InitialSyncStatus.Syncing,
                InitialSyncStatus.Ready -> {
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("initial-sync-loading")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (status is InitialSyncStatus.Checking) {
                                    "Đang kiểm tra dữ liệu..."
                                } else {
                                    "Đang tải bộ dữ liệu xe buýt..."
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Spacing.xxs)
                            )
                            Text(
                                text = "Lần đầu khởi động cần tải gói dữ liệu (~800 KB) để tra cứu ngoại tuyến.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            if (state.isDebugBuild && state.serverBaseUrl.isNotBlank()) {
                                Text(
                                    text = "Máy chủ: ${state.serverBaseUrl}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                is InitialSyncStatus.Failed -> {
                    val isNetworkIssue = status.reason == DataUpdateFailureReason.NETWORK_OR_TIMEOUT ||
                        status.reason == DataUpdateFailureReason.DOWNLOAD_FAILED
                    val errorIcon = if (isNetworkIssue) {
                        Icons.Outlined.CloudOff
                    } else {
                        Icons.Outlined.ErrorOutline
                    }
                    val errorHeadline = if (isNetworkIssue) {
                        "Không thể kết nối máy chủ"
                    } else {
                        "Không thể đồng bộ dữ liệu"
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("initial-sync-error"),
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
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = errorIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = errorHeadline,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = status.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Button(
                        onClick = onRetry,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = Spacing.minTouchTarget)
                            .testTag("initial-sync-retry")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.padding(end = Spacing.xs)
                        )
                        Text("Thử lại")
                    }

                    if (state.isDebugBuild) {
                        DebugServerEndpointCard(
                            currentBaseUrl = state.serverBaseUrl,
                            defaultBaseUrl = state.defaultServerBaseUrl,
                            errorMessage = state.serverUrlError,
                            saveLabel = "Lưu & Thử lại",
                            onSave = onUpdateServerUrl,
                            onReset = onResetServerUrl
                        )
                    }
                }
            }
        }
    }
}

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
    var urlDraft by remember(currentBaseUrl) { mutableStateOf(currentBaseUrl) }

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
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("debug-server-url-input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                OutlinedButton(
                    onClick = onReset,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Spacing.minTouchTarget)
                        .testTag("debug-server-url-reset")
                ) {
                    Text("Mặc định")
                }
                FilledTonalButton(
                    onClick = { onSave(urlDraft) },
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
