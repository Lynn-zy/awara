package me.rerere.awara.ui.component.iwara.comment

import me.rerere.awara.ui.component.iwara.isSafeImageUrl
import me.rerere.awara.ui.component.iwara.parseCommonMarkTree
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.getTextInNode

/** 评论内容切分段落模型 */
sealed interface CommentBodySegment {
    /** 纯文本或 Markdown 富文本内容 */
    data class Text(val value: String) : CommentBodySegment

    /** Markdown 内嵌图片 */
    data class Image(val alt: String, val url: String) : CommentBodySegment
}

private data class ImageNodeRange(
    val startOffset: Int,
    val endOffset: Int,
    val alt: String,
    val url: String,
)

/**
 * 使用 IntelliJ Markdown AST 解析评论正文，提取安全的内嵌图片并保留原序正文
 * - 普通链接与代码块（含行内代码）中的语法不作为图片提取
 * - 拒绝非安全协议头的图片，保留原文本段中
 * - 严格保留图片前后的文本内容与先后顺序
 *
 * @param body 评论正文
 * @return 保持原始顺序的 Text 与 Image 段落列表
 */
fun splitCommentBody(body: String): List<CommentBodySegment> {
    if (body.isEmpty()) return emptyList()

    val root = parseCommonMarkTree(body)

    val imageNodes = mutableListOf<ImageNodeRange>()

    fun collectImages(node: ASTNode) {
        if (node.type.name == "IMAGE") {
            val linkNode = node.children.firstOrNull { it.type.name == "INLINE_LINK" }
            val textNode = linkNode?.children?.firstOrNull { it.type.name == "LINK_TEXT" }
            val destNode = linkNode?.children?.firstOrNull { it.type.name == "LINK_DESTINATION" }
            if (destNode != null) {
                val rawUrl =
                    destNode.getTextInNode(body).toString().trim().removeSurrounding("<", ">")
                val alt =
                    textNode
                        ?.getTextInNode(body)
                        ?.toString()
                        ?.removePrefix("[")
                        ?.removeSuffix("]")
                        .orEmpty()
                if (isSafeImageUrl(rawUrl)) {
                    imageNodes.add(
                        ImageNodeRange(
                            startOffset = node.startOffset,
                            endOffset = node.endOffset,
                            alt = alt,
                            url = rawUrl,
                        )
                    )
                    return // 已识别为有效图片，不再递归其内部子节点
                }
            }
        }
        for (child in node.children) {
            collectImages(child)
        }
    }

    collectImages(root)

    if (imageNodes.isEmpty()) {
        return listOf(CommentBodySegment.Text(body))
    }

    val segments = mutableListOf<CommentBodySegment>()
    var cursor = 0
    for (img in imageNodes) {
        if (img.startOffset > cursor) {
            val text = body.substring(cursor, img.startOffset)
            if (text.isNotEmpty()) {
                segments.add(CommentBodySegment.Text(text))
            }
        }
        segments.add(CommentBodySegment.Image(alt = img.alt, url = img.url))
        cursor = img.endOffset
    }
    if (cursor < body.length) {
        val text = body.substring(cursor, body.length)
        if (text.isNotEmpty()) {
            segments.add(CommentBodySegment.Text(text))
        }
    }

    return segments
}
