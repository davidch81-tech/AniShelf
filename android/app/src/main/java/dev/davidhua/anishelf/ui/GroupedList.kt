package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Material 3 分组列表的形状：首项圆上两角、末项圆下两角、中间接近直角。
 * Compose Material3 1.3 还没有 SegmentedListItem，这里按官方分组列表的视觉规则手写。
 */
fun groupedItemShape(index: Int, count: Int): Shape {
    val outer = 20.dp
    val inner = 4.dp
    return when {
        count <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(
            topStart = outer, topEnd = outer,
            bottomStart = inner, bottomEnd = inner,
        )
        index == count - 1 -> RoundedCornerShape(
            topStart = inner, topEnd = inner,
            bottomStart = outer, bottomEnd = outer,
        )
        else -> RoundedCornerShape(inner)
    }
}

/** 一组连续的分组条目，2dp 细缝露出页面背景。 */
@Composable
fun GroupedColumn(
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    gap: androidx.compose.ui.unit.Dp = 2.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}
