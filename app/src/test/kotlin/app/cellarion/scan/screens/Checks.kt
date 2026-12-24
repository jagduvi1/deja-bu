package app.cellarion.scan.screens

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.text.TextLayoutResult
import kotlin.test.assertFalse

/** Large letters and long words need more lines, and never an end like "Add to my ce". */
fun ComposeTestRule.assertNoWordsAreCut() {
    val texts = SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)
    onAllNodes(texts, useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
        val layouts = mutableListOf<TextLayoutResult>()
        check(node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true)
        layouts.forEach { assertFalse(it.isCut(), "Cut: \"${node.words()}\"") }
    }
}

/** Compose's own hasVisualOverflow already says yes for a part of a pixel. */
private fun TextLayoutResult.isCut(): Boolean {
    val lines = 0 until lineCount
    return multiParagraph.didExceedMaxLines ||
        lines.any { isLineEllipsized(it) || getLineRight(it) - getLineLeft(it) > size.width + 1 } ||
        multiParagraph.height > size.height + 1
}

/**
 * Compose answers to a finger beside a small button too, as far as 48 dp. That fails where two buttons are so close
 * that these areas lie over each other: the finger then hits the wrong one.
 */
fun ComposeTestRule.assertFingersFit() {
    val targets = onAllNodes(hasClickAction()).fetchSemanticsNodes().filterNot { it.isScrolledAway() }
    for ((index, one) in targets.withIndex()) {
        for (other in targets.drop(index + 1)) {
            if (one.window() != other.window() || one.surrounds(other) || other.surrounds(one)) continue
            val both = one.touchBoundsInRoot.intersect(other.touchBoundsInRoot)
            val overlap = both.width > 1 && both.height > 1
            assertFalse(overlap, "Too close for a finger: \"${one.words()}\" and \"${other.words()}\"")
        }
    }
}

/** Partly under the edge of what scrolls. The member moves it into the open before pressing it. */
private fun SemanticsNode.isScrolledAway() = boundsInRoot.height < size.height

/** A button in a card that can be pressed too, or the ground behind a sheet. */
private fun SemanticsNode.surrounds(other: SemanticsNode): Boolean {
    val (outside, inside) = boundsInRoot to other.boundsInRoot
    return outside.contains(inside.topLeft) && outside.right >= inside.right && outside.bottom >= inside.bottom
}

/** A sheet is a window of its own, over the screen. */
private fun SemanticsNode.window() = generateSequence(this) { it.parent }.last().id

private fun SemanticsNode.words(): String {
    val words = config.getOrNull(SemanticsProperties.Text) ?: config.getOrNull(SemanticsProperties.ContentDescription)
    return words.orEmpty().joinToString()
}
