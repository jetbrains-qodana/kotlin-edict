open class KtElement(val parent: KtElement? = null)
class FileStructureElement(val element: KtElement)

class FileStructure {
    /**
     * @return [FileStructureElement] for the closest non-local element which contains this [element].
     */
    fun getStructureElementFor(
        element: KtElement,
        nonLocalContainer: KtElement? = findNonLocalContainer(element),
    ): FileStructureElement {
        val container = nonLocalContainer ?: element
        return FileStructureElement(container)
    }

    private fun findNonLocalContainer(element: KtElement): KtElement? = element.parent
}
