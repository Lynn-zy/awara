package me.rerere.awara.util

import java.util.Locale

/**
 * 把点赞数、粉丝数这类计数缩写成简短的文本（满千显示 `K`，满百万显示 `M`，整数去掉 `.0` 尾缀）。
 *
 * @param count 原始非负计数
 * @return 格式化后的紧凑文本（如 `999`、`1.5K`、`2M`）
 */
fun formatCompactCount(count: Int): String =
    when {
        count >= 1_000_000 -> formatCompactUnit(count / 1_000_000.0, "M")
        count >= 1_000 -> formatCompactUnit(count / 1_000.0, "K")
        else -> count.toString()
    }

private fun formatCompactUnit(value: Double, suffix: String): String =
    String.format(Locale.US, "%.1f", value).removeSuffix(".0") + suffix
