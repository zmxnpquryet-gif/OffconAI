package com.localllm.android.ui.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownDepthTest {
    @Test
    fun quotesPreserveDeepRemainderAsPlainText() {
        val input = ">".repeat(10_000) + "hello"
        var block = MarkdownParser.parse(input).blocks.single()
        var depth = 0
        while (block is MarkdownBlock.Blockquote) {
            block = block.blocks.single()
            depth++
        }
        assertTrue(depth in 1..8)
        assertEquals(input.drop(depth), (block as MarkdownBlock.Paragraph).content.single().text)
    }

    @Test
    fun quotedHorizontalRuleUsesBoundedStack() {
        val quote = MarkdownParser.parse("> " + "- ".repeat(10_000)).blocks.single() as MarkdownBlock.Blockquote
        assertEquals(MarkdownBlock.HorizontalRule, quote.blocks.single())
    }

    @Test
    fun listsShareTheQuotesNestingLimit() {
        val input = (0..40).joinToString("\n") { ">> " + " ".repeat(it) + "- item $it" }
        var block = MarkdownParser.parse(input).blocks.single()
        var depth = 0
        while (block !is MarkdownBlock.Paragraph) {
            block = when (block) {
                is MarkdownBlock.Blockquote -> block.blocks.single()
                is MarkdownBlock.ListBlock -> block.items.single().children.single()
                else -> error("Unexpected block")
            }
            depth++
        }
        assertTrue(depth in 3..8)
        assertTrue(block.content.single().text.endsWith("item 40"))
    }
}
