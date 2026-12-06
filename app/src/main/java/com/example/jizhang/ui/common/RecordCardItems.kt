package com.example.jizhang.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.jizhang.data.db.dao.RecordWithCategoryAndTags

internal fun LazyListScope.recordCardItems(
    records: List<RecordWithCategoryAndTags>,
    dividerIndent: Dp,
    row: @Composable (RecordWithCategoryAndTags) -> Unit
) {
    timelineCardItems(
        items = records,
        key = { it.id },
        contentType = "record",
        dividerIndent = dividerIndent,
        row = row
    )
}

internal fun <T> LazyListScope.timelineCardItems(
    items: List<T>,
    key: (T) -> Any,
    contentType: Any = "timeline_item",
    dividerIndent: Dp,
    row: @Composable (T) -> Unit
) {
    itemsIndexed(items, key = { _, item -> key(item) }, contentType = { _, _ -> contentType }) { index, item ->
        val first = index == 0
        val last = index == items.lastIndex
        val top = if (first) 20.dp else 0.dp
        val bottom = if (last) 20.dp else 0.dp
        val border = 0.75.dp
        val innerTop = if (first) top - border else 0.dp
        val innerBottom = if (last) bottom - border else 0.dp

        // Draw one continuous card outline across independently composed rows.
        Column(
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f),
                    RoundedCornerShape(top, top, bottom, bottom))
                .padding(start = border, end = border, top = if (first) border else 0.dp,
                    bottom = if (last) border else 0.dp)
                .clip(RoundedCornerShape(innerTop, innerTop, innerBottom, innerBottom))
                .background(MaterialTheme.colorScheme.surface)
        ) {
            row(item)
            if (!last) AppleListDivider(startIndent = dividerIndent)
        }
    }
}
