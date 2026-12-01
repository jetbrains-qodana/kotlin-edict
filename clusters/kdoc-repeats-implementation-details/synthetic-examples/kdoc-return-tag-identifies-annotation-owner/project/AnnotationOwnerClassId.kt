data class ClassId(val qualifiedName: String)

interface AnnotationsProvider {
    /**
     * Example:
     * ```
     * package one
     *
     * @Ann1 @Ann2
     * class Foo
     * ```
     * If this provider provides annotations from `Foo` class then the result of the function will be [ClassId] for `one.Foo`
     *
     * @return [ClassId] of an owner of annotations from this provider
     */
    fun ownerClassId(): ClassId?
}
