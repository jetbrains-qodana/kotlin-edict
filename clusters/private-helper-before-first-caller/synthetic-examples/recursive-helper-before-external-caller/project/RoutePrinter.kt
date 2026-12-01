class RoutePrinter(private val parentRoutes: Map<String, String>) {
    private fun fullRoute(route: String): String {
        val parent = parentRoutes[route] ?: return route
        return "${fullRoute(parent)}/$route"
    }

    fun renderRoute(route: String): String = fullRoute(route)
}
