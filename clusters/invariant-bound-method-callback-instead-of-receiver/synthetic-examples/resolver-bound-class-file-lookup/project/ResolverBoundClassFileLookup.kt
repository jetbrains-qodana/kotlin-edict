class CliJavaModuleResolver(
    private val moduleGraph: JavaModuleGraph,
    private val userModules: List<JavaModule>,
    private val systemModules: List<JavaModule.Explicit>,
    private val findSourceOrBinaryClassFile: (ClassId) -> BinaryClassFileHandle?,
) : JavaModuleResolver {
    private val sourceModule: JavaModule? = userModules.firstOrNull(JavaModule::isSourceModule)

    override fun getAnnotationsForModuleOwnerOfClass(classId: ClassId): List<JavaAnnotation>? {
        val classFile = findSourceOrBinaryClassFile(classId) ?: return null
        val module = if (classFile.extension == "java") sourceModule else findJavaModule(classFile.rootId)
        return (module as? JavaModule.Explicit)?.moduleInfo?.annotations
    }

    private fun findJavaModule(rootId: JvmClasspathRootId): JavaModule? =
        systemModules.firstOrNull { module -> rootId in module } ?: userModules.firstOrNull { module -> rootId in module }

    private operator fun JavaModule.contains(rootId: JvmClasspathRootId): Boolean =
        moduleRoots.any { root -> root.isBinary && root.id == rootId }
}

fun resolverForCoreEnvironment(
    fileFinderFactory: CliVirtualFileFinderFactory,
    moduleGraph: JavaModuleGraph,
    javaModules: List<JavaModule>,
    systemModules: List<JavaModule.Explicit>,
): JavaModuleResolver = CliJavaModuleResolver(
    moduleGraph, javaModules, systemModules,
    fileFinderFactory.create(JvmClasspath.ProjectLibraries())::findSourceOrBinaryClassFile,
)

fun resolverForJvmFrontendPipeline(
    fileFinderFactory: CliVirtualFileFinderFactory,
    moduleGraph: JavaModuleGraph,
    javaModules: List<JavaModule>,
    systemModules: List<JavaModule.Explicit>,
): JavaModuleResolver = CliJavaModuleResolver(
    moduleGraph, javaModules, systemModules,
    fileFinderFactory.create(JvmClasspath.ProjectLibraries())::findSourceOrBinaryClassFile,
)

class CliVirtualFileFinderFactory {
    fun create(classpath: JvmClasspath): CliVirtualFileFinder = CliVirtualFileFinder(classpath)
}

abstract class VirtualFileFinder

class CliVirtualFileFinder(private val classpath: JvmClasspath) : VirtualFileFinder() {
    fun findSourceOrBinaryClassFile(classId: ClassId): BinaryClassFileHandle? = TODO()
}

interface JavaModuleAnnotationsProvider {
    fun getAnnotationsForModuleOwnerOfClass(classId: ClassId): List<JavaAnnotation>?
}

interface JavaModuleResolver : JavaModuleAnnotationsProvider

interface BinaryClassFileHandle {
    val extension: String
    val rootId: JvmClasspathRootId
}

interface JavaModule {
    val isSourceModule: Boolean
    val moduleRoots: List<Root>

    interface Explicit : JavaModule {
        val moduleInfo: JavaModuleInfo
    }

    class Root(val id: JvmClasspathRootId, val isBinary: Boolean)
}

class JavaModuleInfo(val annotations: List<JavaAnnotation>)
class JavaModuleGraph
class JvmClasspathRootId
class ClassId
interface JavaAnnotation

interface JvmClasspath {
    class ProjectLibraries : JvmClasspath
}
