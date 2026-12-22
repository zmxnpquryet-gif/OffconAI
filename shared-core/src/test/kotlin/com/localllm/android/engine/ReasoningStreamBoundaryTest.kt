package com.localllm.android.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReasoningStreamBoundaryTest {
    private fun checkSplits(text: String, content: String, reasoning: String = "", stillThinking: Boolean = false) {
        fun verify(chunks: List<String>) {
            val parser = ReasoningStreamParser()
            for (chunk in chunks) {
                parser.processChunk(chunk)
                // A streaming caller cannot withdraw characters already sent to the user.
                assertTrue("Premature answer for $chunks", content.startsWith(parser.contentBuffer))
                assertTrue("Premature reasoning for $chunks", reasoning.startsWith(parser.reasoningBuffer))
            }
            parser.finish()
            assertEquals(chunks.toString(), content, parser.contentBuffer.toString())
            assertEquals(chunks.toString(), reasoning, parser.reasoningBuffer.toString())
            assertEquals(chunks.toString(), stillThinking, parser.isInReasoningMode)
        }

        for (cut in 0..text.length) verify(listOf(text.take(cut), text.drop(cut)))
        verify(text.map { it.toString() })
    }

    @Test fun leadingClosingTagsAreSuppressedRegardlessOfChunkBoundaries() {
        for (tag in listOf("</think>", "</thinking>", "</thought>", "<channel|>")) {
            checkSplits("${tag}정답", "정답")
            checkSplits(" \t\n$tag OK", " OK")
        }
    }

    @Test fun incompleteAndUnrelatedClosingTagsRemainOrdinaryText() {
        for (text in listOf("   ", "\n   </thi", "   </thing>", " <channel name>", "Here is </think> as text")) {
            checkSplits(text, text)
        }
    }

    @Test fun finalGemmaOpenerCannotHideAnEarlierReasoningBoundary() {
        val prefix = "<think>one</think>answer<|channel>thought"
        checkSplits(prefix + "\ntwo<channel|>!", "answer!", "onetwo")
        checkSplits(prefix + "two<channel|>!", "answer!", "onetwo")
        checkSplits(prefix, "answer", "one", stillThinking = true)
    }
}
