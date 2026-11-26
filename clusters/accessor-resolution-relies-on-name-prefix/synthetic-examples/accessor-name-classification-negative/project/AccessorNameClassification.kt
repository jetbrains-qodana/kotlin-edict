private class Visitor
private class AccessorVisitors(
    val getterVisitor: Visitor,
    val setterVisitor: Visitor,
)

private fun visitorForAccessorName(name: String, visitors: AccessorVisitors): Visitor {
    return if (name.startsWith("get")) visitors.getterVisitor else visitors.setterVisitor
}