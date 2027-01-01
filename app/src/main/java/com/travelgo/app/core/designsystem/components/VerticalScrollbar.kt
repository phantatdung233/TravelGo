package com.travelgo.app.core.designsystem.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

fun Modifier.verticalScrollbar(
    listState: LazyListState,
    color: Color,
    width: Dp = 3.dp,
    insetY: Dp = 0.dp,
    endPadding: Dp = 0.dp,
    minThumbHeight: Dp = 24.dp
): Modifier = drawWithContent {
    drawContent()
    val layoutInfo = listState.layoutInfo
    val total = layoutInfo.totalItemsCount
    val visible = layoutInfo.visibleItemsInfo.size
    if (total > visible && visible > 0) {
        val thumbWidth = width.toPx()
        val insetPx = insetY.toPx()
        val endPaddingPx = endPadding.toPx()
        val trackHeight = (size.height - insetPx * 2f).coerceAtLeast(1f)
        val thumbHeight = (trackHeight * (visible.toFloat() / total))
            .coerceAtLeast(minThumbHeight.toPx())
            .coerceAtMost(trackHeight)
        val maxOffset = (total - visible).coerceAtLeast(1)
        val fraction = (listState.firstVisibleItemIndex.toFloat() / maxOffset).coerceIn(0f, 1f)
        val top = insetPx + (trackHeight - thumbHeight) * fraction
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width - thumbWidth - endPaddingPx, top),
            size = Size(thumbWidth, thumbHeight),
            cornerRadius = CornerRadius(thumbWidth, thumbWidth)
        )
    }
}
