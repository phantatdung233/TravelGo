package com.travelgo.app.feature.dataupdate.ui

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import com.travelgo.app.BuildConfig
import com.travelgo.app.R
import com.travelgo.app.core.designsystem.theme.Spacing
import com.travelgo.app.core.designsystem.theme.TravelGoLightColorScheme
import com.travelgo.app.core.model.DataUpdateFailureReason

@Composable
fun InitialSyncScreen(
    state: InitialSyncUiState,
    onRetry: () -> Unit,
    onUpdateServerUrl: (String) -> Unit = {},
    onResetServerUrl: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    LaunchedEffect(view) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        val controller = WindowInsetsControllerCompat(window, view)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
    }

    Box(modifier = modifier.fillMaxSize()) {
        SplashEmeraldBackdrop(modifier = Modifier.fillMaxSize())

        when (val status = state.status) {
            InitialSyncStatus.Checking,
            InitialSyncStatus.Syncing,
            InitialSyncStatus.Ready -> {
                SplashLoadingLayout(
                    status = status,
                    serverBaseUrl = state.serverBaseUrl,
                    isDebugBuild = state.isDebugBuild,
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.xl)
                )
            }

            is InitialSyncStatus.Failed -> {
                SplashErrorLayout(
                    status = status,
                    state = state,
                    onRetry = onRetry,
                    onUpdateServerUrl = onUpdateServerUrl,
                    onResetServerUrl = onResetServerUrl,
                    modifier = Modifier
                        .fillMaxSize()
                        .systemBarsPadding()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Spacing.lg, vertical = Spacing.xl)
                )
            }
        }
    }
}

@Composable
private fun SplashLoadingLayout(
    status: InitialSyncStatus,
    serverBaseUrl: String,
    isDebugBuild: Boolean,
    modifier: Modifier = Modifier
) {
    val statusText = if (status is InitialSyncStatus.Checking) {
        "Đang kiểm tra dữ liệu..."
    } else {
        "Đang tải bộ dữ liệu xe buýt..."
    }

    Box(
        modifier = modifier.testTag("initial-sync-loading")
    ) {
        SplashBrandHero(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 44.dp)
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            LinearProgressIndicator(
                color = Color.White,
                trackColor = TravelGoLightColorScheme.primaryContainer.copy(alpha = 0.65f),
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .widthIn(max = 280.dp)
                    .height(6.dp)
                    .clip(CircleShape)
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.92f),
                textAlign = TextAlign.Center
            )
            if (isDebugBuild && serverBaseUrl.isNotBlank()) {
                Text(
                    text = "Máy chủ: $serverBaseUrl",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.62f),
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                text = "Phiên bản v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("initial-sync-version")
            )
        }
    }
}

@Composable
private fun SplashErrorLayout(
    status: InitialSyncStatus.Failed,
    state: InitialSyncUiState,
    onRetry: () -> Unit,
    onUpdateServerUrl: (String) -> Unit,
    onResetServerUrl: () -> Unit,
    modifier: Modifier = Modifier
) {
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

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg, Alignment.CenterVertically)
    ) {
        SplashBrandHero()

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
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = TravelGoLightColorScheme.primary
            ),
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

@Composable
private fun SplashBrandHero(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Surface(
            modifier = Modifier
                .size(84.dp)
                .testTag("initial-sync-logo"),
            shape = RoundedCornerShape(24.dp),
            color = TravelGoLightColorScheme.onPrimaryContainer.copy(alpha = 0.45f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(R.drawable.ic_travelgo_splash_logo),
                    contentDescription = "TravelGo",
                    modifier = Modifier.size(46.dp)
                )
            }
        }
        Spacer(Modifier.height(Spacing.xxs))
        Text(
            text = "TravelGo",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 28.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Xe buýt thông minh TP.HCM",
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.88f),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SplashEmeraldBackdrop(modifier: Modifier = Modifier) {
    val gridColor = Color.White.copy(alpha = 0.055f)
    val ringColor = Color.White.copy(alpha = 0.13f)
    val mintCurveColor = TravelGoLightColorScheme.secondaryContainer.copy(alpha = 0.34f)
    val dashedCurveColor = TravelGoLightColorScheme.secondaryContainer.copy(alpha = 0.24f)
    val amberCurveColor = TravelGoLightColorScheme.tertiaryContainer.copy(alpha = 0.58f)
    val skylineColor = TravelGoLightColorScheme.onPrimaryContainer.copy(alpha = 0.52f)
    val nodeFillColor = TravelGoLightColorScheme.primary

    Box(modifier = modifier) {
        Image(
            painter = painterResource(R.drawable.bg_splash_emerald),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawMapGrid(gridColor)
            drawRadarRings(ringColor)
            drawTransitCurves(
                mintCurveColor = mintCurveColor,
                dashedCurveColor = dashedCurveColor,
                amberCurveColor = amberCurveColor,
                nodeFillColor = nodeFillColor
            )
            drawHcmcSkyline(skylineColor)
        }
    }
}

private fun DrawScope.drawMapGrid(gridColor: Color) {
    val step = 52.dp.toPx()
    val stroke = 1.dp.toPx()
    var x = step * 0.6f
    while (x < size.width) {
        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = stroke)
        x += step
    }
    var y = step * 0.7f
    while (y < size.height) {
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke)
        y += step
    }
}

private fun DrawScope.drawRadarRings(ringColor: Color) {
    val center = Offset(size.width * 0.5f, size.height * 0.44f)
    val dash = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx()), 0f)

    drawCircle(
        color = ringColor.copy(alpha = 0.17f),
        radius = size.width * 0.27f,
        center = center,
        style = Stroke(width = 1.2.dp.toPx(), pathEffect = dash)
    )
    drawCircle(
        color = ringColor.copy(alpha = 0.11f),
        radius = size.width * 0.42f,
        center = center,
        style = Stroke(width = 1.dp.toPx())
    )
    drawCircle(
        color = ringColor.copy(alpha = 0.07f),
        radius = size.width * 0.58f,
        center = center,
        style = Stroke(width = 1.dp.toPx(), pathEffect = dash)
    )
}

private fun DrawScope.drawTransitCurves(
    mintCurveColor: Color,
    dashedCurveColor: Color,
    amberCurveColor: Color,
    nodeFillColor: Color
) {
    val w = size.width
    val h = size.height
    val lineStroke = 2.4.dp.toPx()
    val nodeRadius = 5.5.dp.toPx()
    val nodeStroke = 2.dp.toPx()

    // Tuyến cong phía trên
    val topPath = Path().apply {
        moveTo(-w * 0.04f, h * 0.22f)
        cubicTo(w * 0.22f, h * 0.19f, w * 0.34f, h * 0.28f, w * 0.58f, h * 0.24f)
        cubicTo(w * 0.76f, h * 0.21f, w * 0.86f, h * 0.16f, w * 1.04f, h * 0.16f)
    }
    drawPath(topPath, color = mintCurveColor, style = Stroke(width = lineStroke, cap = StrokeCap.Round))
    drawStopNode(Offset(w * 0.15f, h * 0.215f), nodeRadius, nodeFillColor, mintCurveColor, nodeStroke)
    drawStopNode(Offset(w * 0.705f, h * 0.22f), nodeRadius, nodeFillColor, mintCurveColor, nodeStroke)

    // Tuyến nét đứt giữa màn hình
    val midPath = Path().apply {
        moveTo(-w * 0.03f, h * 0.61f)
        cubicTo(w * 0.20f, h * 0.59f, w * 0.34f, h * 0.67f, w * 0.62f, h * 0.61f)
        cubicTo(w * 0.78f, h * 0.57f, w * 0.88f, h * 0.53f, w * 1.04f, h * 0.53f)
    }
    drawPath(
        midPath,
        color = dashedCurveColor,
        style = Stroke(
            width = 2.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12.dp.toPx(), 10.dp.toPx()), 0f)
        )
    )
    drawStopNode(Offset(w * 0.24f, h * 0.624f), nodeRadius, nodeFillColor, dashedCurveColor, nodeStroke)
    drawStopNode(Offset(w * 0.83f, h * 0.568f), nodeRadius, nodeFillColor, dashedCurveColor, nodeStroke)

    // Tuyến hổ phách phía dưới (đi ngang đường chân trời TP.HCM)
    val bottomPath = Path().apply {
        moveTo(w * 0.05f, h * 0.775f)
        cubicTo(w * 0.26f, h * 0.72f, w * 0.44f, h * 0.78f, w * 0.68f, h * 0.72f)
        cubicTo(w * 0.82f, h * 0.685f, w * 0.92f, h * 0.675f, w * 1.04f, h * 0.67f)
    }
    drawPath(bottomPath, color = amberCurveColor, style = Stroke(width = lineStroke, cap = StrokeCap.Round))
    drawStopNode(Offset(w * 0.345f, h * 0.757f), nodeRadius, nodeFillColor, amberCurveColor, nodeStroke)
    drawStopNode(Offset(w * 0.695f, h * 0.718f), nodeRadius, nodeFillColor, amberCurveColor, nodeStroke)
}

private fun DrawScope.drawStopNode(
    center: Offset,
    radius: Float,
    fillColor: Color,
    strokeColor: Color,
    strokeWidth: Float
) {
    drawCircle(color = fillColor, radius = radius, center = center)
    drawCircle(color = strokeColor, radius = radius, center = center, style = Stroke(width = strokeWidth))
}

private fun DrawScope.drawHcmcSkyline(skylineColor: Color) {
    val w = size.width
    val h = size.height
    val base = h * 0.90f
    val skyline = Path().apply {
        moveTo(0f, h)
        lineTo(0f, base)
        lineTo(w * 0.06f, base)
        lineTo(w * 0.06f, h * 0.855f)
        lineTo(w * 0.13f, h * 0.855f)
        lineTo(w * 0.13f, h * 0.88f)
        lineTo(w * 0.17f, h * 0.88f)
        lineTo(w * 0.17f, h * 0.815f)
        lineTo(w * 0.255f, h * 0.815f)
        lineTo(w * 0.255f, h * 0.86f)
        lineTo(w * 0.295f, h * 0.86f)
        lineTo(w * 0.295f, h * 0.835f)
        lineTo(w * 0.35f, h * 0.835f)
        lineTo(w * 0.35f, h * 0.875f)
        // Tháp dạng Bitexco bên trái trung tâm
        lineTo(w * 0.385f, h * 0.875f)
        lineTo(w * 0.39f, h * 0.785f)
        lineTo(w * 0.415f, h * 0.77f)
        lineTo(w * 0.445f, h * 0.785f)
        lineTo(w * 0.45f, h * 0.87f)
        lineTo(w * 0.49f, h * 0.87f)
        lineTo(w * 0.49f, h * 0.84f)
        lineTo(w * 0.555f, h * 0.84f)
        lineTo(w * 0.555f, h * 0.865f)
        // Landmark 81 nổi bật phía phải trung tâm
        lineTo(w * 0.615f, h * 0.865f)
        lineTo(w * 0.615f, h * 0.79f)
        lineTo(w * 0.635f, h * 0.79f)
        lineTo(w * 0.635f, h * 0.735f)
        lineTo(w * 0.652f, h * 0.735f)
        lineTo(w * 0.665f, h * 0.655f)
        lineTo(w * 0.678f, h * 0.735f)
        lineTo(w * 0.695f, h * 0.735f)
        lineTo(w * 0.695f, h * 0.785f)
        lineTo(w * 0.715f, h * 0.785f)
        lineTo(w * 0.715f, h * 0.865f)
        // Các khối nhà phía phải
        lineTo(w * 0.76f, h * 0.865f)
        lineTo(w * 0.76f, h * 0.82f)
        lineTo(w * 0.825f, h * 0.82f)
        lineTo(w * 0.825f, h * 0.865f)
        lineTo(w * 0.875f, h * 0.865f)
        lineTo(w * 0.875f, h * 0.845f)
        lineTo(w * 0.945f, h * 0.845f)
        lineTo(w * 0.945f, base)
        lineTo(w, base)
        lineTo(w, h)
        close()
    }
    drawPath(skyline, color = skylineColor)
}
