package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape
import dev.davidhua.anishelf.ui.theme.GroupedItemInnerCorner
import dev.davidhua.anishelf.ui.theme.GroupedItemOuterCorner
import dev.davidhua.anishelf.ui.theme.GroupedItemSpacing

/**
 * Material 3 分组列表的形状：首项圆上两角、末项圆下两角、中间接近直角。
 * 当前 Material 3 版本使用自定义分组形状。
 */
fun groupedItemShape(index: Int, count: Int): Shape {
    val outer = GroupedItemOuterCorner
    val inner = GroupedItemInnerCorner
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
    gap: androidx.compose.ui.unit.Dp = GroupedItemSpacing,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}
