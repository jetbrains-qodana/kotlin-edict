package examples.hmpp

class HmppCliModule(val name: String, val sources: Set<String>)

class HmppCliModuleStructure(
    val modules: List<HmppCliModule>,
    val sourceDependencies: Map<HmppCliModule, List<HmppCliModule>>,
    val moduleDependencies: Map<HmppCliModule, List<String>>,
    val friendDependencies: Map<HmppCliModule, List<String>>
)

fun HmppCliModuleStructure.getModuleNameForSourceOSIndependent(source: String): String? {
    val sourceIndependent = source.replace('\\', '/')
    return modules.firstOrNull { module ->
        sourceIndependent in module.sources.map { it.replace('\\', '/') }
    }?.name
}
