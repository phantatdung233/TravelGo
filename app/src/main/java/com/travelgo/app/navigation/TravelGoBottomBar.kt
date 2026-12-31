package com.travelgo.app.navigation

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.theme.Spacing
import kotlin.math.atan2
import kotlin.math.sqrt

internal val TravelGoBottomBarOverhang = 10.dp

private val CenterMapButtonSize = 52.dp
private val CenterMapCradleGap = 6.dp
private val CenterMapCradleRadius = (CenterMapButtonSize / 2) + CenterMapCradleGap
private val CenterMapCradleCenterY = (CenterMapButtonSize / 2) - TravelGoBottomBarOverhang
private val CenterMapFilletRadius = 8.dp
private val BarTopCornerRadius = 16.dp

@Composable
internal fun TravelGoBottomBar(
    selectedDestination: TopLevelDestination,
    onSelectDestination: (TopLevelDestination) -> Unit
) {
    val barColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val borderColor = MaterialTheme.colorScheme.outlineVariant

    Box(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = TravelGoBottomBarOverhang)
                .drawBehind {
                    val cornerPx = BarTopCornerRadius.toPx()
                    val cradleRadiusPx = CenterMapCradleRadius.toPx()
                    val cradleCenterYPx = CenterMapCradleCenterY.toPx()
                    val filletPx = CenterMapFilletRadius.toPx()
                    val strokePx = 1.dp.toPx()

                    val fillPath = buildNotchedBarPath(
                        width = size.width,
                        height = size.height,
                        topY = 0f,
                        cornerRadius = cornerPx,
                        cradleRadius = cradleRadiusPx,
                        cradleCenterY = cradleCenterYPx,
                        filletRadius = filletPx,
                        closeBottom = true
                    )
                    drawPath(path = fillPath, color = barColor)

                    val strokePath = buildNotchedBarPath(
                        width = size.width,
                        height = size.height,
                        topY = strokePx / 2f,
                        cornerRadius = cornerPx,
                        cradleRadius = cradleRadiusPx,
                        cradleCenterY = cradleCenterYPx + strokePx / 2f,
                        filletRadius = filletPx,
                        closeBottom = false
                    )
                    drawPath(
                        path = strokePath,
                        color = borderColor,
                        style = Stroke(width = strokePx)
                    )
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopLevelDestination.entries.forEach { destination ->
                    if (destination == TopLevelDestination.MAP) {
                        Spacer(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                        )
                    } else {
                        SideBottomBarItem(
                            destination = destination,
                            selected = destination == selectedDestination,
                            onClick = { onSelectDestination(destination) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        CenterMapBottomBarButton(
            destination = TopLevelDestination.MAP,
            selected = selectedDestination == TopLevelDestination.MAP,
            onClick = { onSelectDestination(TopLevelDestination.MAP) },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .testTag("bottom-bar-map-fab")
        )
    }
}

@Composable
private fun SideBottomBarItem(
    destination: TopLevelDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember(destination) { MutableInteractionSource() }
    val iconTint = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .heightIn(min = 56.dp)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(vertical = Spacing.xxs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
    ) {
        CompositionLocalProvider(LocalContentColor provides iconTint) {
            Box(
                modifier = Modifier
                    .width(48.dp)
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerLowest
                    )
                    .indication(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                    contentDescription = destination.label,
                    tint = iconTint,
                    modifier = Modifier.size(if (selected) 20.dp else 22.dp)
                )
            }
        }
        Text(
            text = destination.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CenterMapBottomBarButton(
    destination: TopLevelDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember(destination) { MutableInteractionSource() }
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val iconTint = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    CompositionLocalProvider(LocalContentColor provides iconTint) {
        Box(
            modifier = modifier
                .size(CenterMapButtonSize)
                .shadow(
                    elevation = if (selected) 6.dp else 2.dp,
                    shape = CircleShape,
                    clip = false
                )
                .clip(CircleShape)
                .background(containerColor)
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Tab,
                    onClick = onClick
                )
                .indication(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                contentDescription = destination.label,
                tint = iconTint,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

private fun buildNotchedBarPath(
    width: Float,
    height: Float,
    topY: Float,
    cornerRadius: Float,
    cradleRadius: Float,
    cradleCenterY: Float,
    filletRadius: Float,
    closeBottom: Boolean
): Path {
    val cx = width / 2f
    val rCorner = cornerRadius.coerceAtMost(width / 6f).coerceAtLeast(0f)
    val rCradle = cradleRadius.coerceAtMost((width / 2f) - rCorner - 1f).coerceAtLeast(1f)
    val rFillet = filletRadius.coerceAtLeast(0f)
    val sumR = rCradle + rFillet
    val dy = (cradleCenterY - (topY + rFillet)).coerceIn(-sumR + 1f, sumR - 1f)
    val dx = sqrt((sumR * sumR - dy * dy).coerceAtLeast(0f))
    val alphaDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()

    val leftFilletCx = (cx - dx).coerceAtLeast(rCorner + rFillet)
    val rightFilletCx = (cx + dx).coerceAtMost(width - rCorner - rFillet)
    val filletCy = topY + rFillet

    return Path().apply {
        moveTo(0f, topY + rCorner)
        // Góc bo trên bên trái
        arcTo(
            rect = Rect(0f, topY, rCorner * 2f, topY + rCorner * 2f),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        lineTo(leftFilletCx, topY)
        // Góc chuyển tiếp mượt vào rãnh tròn bên trái
        if (rFillet > 0f) {
            arcTo(
                rect = Rect(
                    leftFilletCx - rFillet,
                    filletCy - rFillet,
                    leftFilletCx + rFillet,
                    filletCy + rFillet
                ),
                startAngleDegrees = 270f,
                sweepAngleDegrees = 90f + alphaDeg,
                forceMoveTo = false
            )
        }
        // Rãnh khoét hình tròn đồng tâm ở giữa cho nút Bản đồ
        arcTo(
            rect = Rect(
                cx - rCradle,
                cradleCenterY - rCradle,
                cx + rCradle,
                cradleCenterY + rCradle
            ),
            startAngleDegrees = 180f + alphaDeg,
            sweepAngleDegrees = -(180f + 2f * alphaDeg),
            forceMoveTo = false
        )
        // Góc chuyển tiếp mượt ra khỏi rãnh tròn bên phải
        if (rFillet > 0f) {
            arcTo(
                rect = Rect(
                    rightFilletCx - rFillet,
                    filletCy - rFillet,
                    rightFilletCx + rFillet,
                    filletCy + rFillet
                ),
                startAngleDegrees = 180f - alphaDeg,
                sweepAngleDegrees = 90f + alphaDeg,
                forceMoveTo = false
            )
        }
        lineTo(width - rCorner, topY)
        // Góc bo trên bên phải
        arcTo(
            rect = Rect(width - rCorner * 2f, topY, width, topY + rCorner * 2f),
            startAngleDegrees = 270f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        if (closeBottom) {
            lineTo(width, height)
            lineTo(0f, height)
            close()
        }
    }
}
