class ContextArgumentOwner(val contextArguments: List<String>)

class MemberAccessExpression {
    private val arguments = mutableListOf<String>()

    /**
     * @return the number of context arguments.
     */
    fun putContextArguments(statement: ContextArgumentOwner?): Int {
        if (statement == null) return 0
        val contextArgumentCount = statement.contextArguments.size
        for (argument in statement.contextArguments) {
            arguments += argument
        }
        return contextArgumentCount
    }
}
