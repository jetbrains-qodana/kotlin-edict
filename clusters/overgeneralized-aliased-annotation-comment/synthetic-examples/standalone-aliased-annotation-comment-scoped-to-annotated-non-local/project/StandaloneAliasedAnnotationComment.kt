interface ExampleIterator<out T> {
    operator fun hasNext(): Boolean
    operator fun next(): T
}

interface Sequence<out T> {
    operator fun iterator(): ExampleIterator<T>
}

fun <T> List<T>.any(predicate: (T) -> Boolean): Boolean {
    for (item in this) if (predicate(item)) return true
    return false
}

data class ClassId(val value: String)

open class KtDeclaration
class KtClass(private val annotationClass: Boolean) : KtDeclaration() {
    fun isAnnotation(): Boolean = annotationClass
}

interface DeclarationProvider {
    fun getAllClassesByClassId(classId: ClassId): List<KtDeclaration>
}

class AnnotationResolver(private val declarationProvider: DeclarationProvider) {
    fun resolve(classIds: Sequence<ClassId>, to: MutableSet<ClassId>) {
        for (classId in classIds) {
            // Type aliases are not expanded, as in the IDE implementation: the compiler doesn't match `annotated` predicates
            // on non-local declarations through a type alias (KT-69777)
            val classes = declarationProvider.getAllClassesByClassId(classId)
            if (classes.any { it is KtClass && it.isAnnotation() }) {
                to.add(classId)
            }
        }
    }
}
