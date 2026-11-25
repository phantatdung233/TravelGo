package com.example.travelgo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * Màn hình giữ chỗ dùng chung cho 4 tab ở TASK-01 (bám sát bố cục `Home-Shell` trên Figma),
 * sẽ được thay dần bằng màn hình nghiệp vụ thật từ TASK-02 trở đi.
 */
@Composable
fun PlaceholderScreen(
    title: String,
    modifier: Modifier = Modifier
) {
    val notes = listOf(
        "360 × 720 dp",
        "Cuộn dọc hoặc bản đồ",
        "NavigationBar cố định bên dưới",
        "4 tab · mỗi tab 90 × 80 dp"
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("placeholder_list_$title"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "heading") {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("screen_heading")
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Vùng nội dung tab",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        itemsIndexed(notes, key = { index, _ -> "note_$index" }) { _, line ->
            Text(
                text = line,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(count = 20, key = { index -> "slot_$index" }) { index ->
            Text(
                text = "Mục giữ chỗ #${index + 1} · $title",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
