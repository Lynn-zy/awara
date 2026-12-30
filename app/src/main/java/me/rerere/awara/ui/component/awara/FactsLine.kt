package me.rerere.awara.ui.component.awara

/** 全角宽的空格，比「浏览 1.2K」中间的空格宽，看得出是分开的几项 */
private const val FACTS_GAP = "\u2003"

/**
 * 把并排的几项数据连成一行，例如「3 天前　浏览 1.2K　喜欢 10」。几项之间只空开，不用「·」。
 *
 * 前半句是名称、后半句是内容的不用它，例如「上次看到这里 · 今天 08:12」。
 *
 * @param facts 按顺序排的几项，空着的跳过
 */
fun joinFacts(vararg facts: String?): String =
    facts.filterNot { it.isNullOrBlank() }.joinToString(FACTS_GAP)
