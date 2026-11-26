open class AbstractSet {
    open fun matches(startIndex: Int, testString: CharSequence, matchResult: MatchResultImpl): Int = startIndex
}
class FSet
class MatchResultImpl {
    fun setConsumed(groupIndex: Int, value: Int) = Unit
}

abstract class LookBehindSetBase(
    private val children: List<AbstractSet>,
    protected val fSet: FSet,
) : AbstractSet() {
    protected val groupIndex: Int = 0
    protected val next: AbstractSet = AbstractSet()

    protected inline fun forEachChildIndexed(action: (Int, AbstractSet) -> Unit) = children.forEachIndexed(action)
    protected fun matchPrefix(index: Int, child: AbstractSet, startIndex: Int, testString: CharSequence, matchResult: MatchResultImpl): Int =
        child.matches(startIndex - index, testString, matchResult)

    abstract fun tryToMatch(startIndex: Int, testString: CharSequence, matchResult: MatchResultImpl): Int
}

internal class PositiveLookBehindSet(children: List<AbstractSet>, fSet: FSet) : LookBehindSetBase(children, fSet) {
    /** Returns startIndex+shift, the next position to match */
    override fun tryToMatch(startIndex: Int, testString: CharSequence, matchResult: MatchResultImpl): Int {
        matchResult.setConsumed(groupIndex, startIndex)
        forEachChildIndexed { idx, child ->
            if (matchPrefix(idx, child, startIndex, testString, matchResult) >= 0) {
                matchResult.setConsumed(groupIndex, -1)
                return next.matches(startIndex, testString, matchResult)
            }
        }
        return -1
    }
}
