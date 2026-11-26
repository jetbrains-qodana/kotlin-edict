private class AccessorName(val shortName: String)
private class Visitor
private class AccessorVisitors(
    val getterVisitor: Visitor,
    val setterVisitor: Visitor,
)

private fun visitorForAccessorName(accessorName: AccessorName, visitors: AccessorVisitors): Visitor {
    return when {
        accessorName.shortName.startsWith("get") -> visitors.getterVisitor
        else -> visitors.setterVisitor
    }
}
