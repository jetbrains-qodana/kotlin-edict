package review.booleanarguments

import kotlin.test.asserter

private fun <Element> assertContains(sequence: Sequence<Element>, element: Element) {
    asserter.assertTrue(
        { "Expected the sequence to contain $element" },
        sequence.contains(element),
    )
}
